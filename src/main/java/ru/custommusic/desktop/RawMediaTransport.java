package ru.custommusic.desktop;

import io.netty.buffer.ByteBuf;
import io.netty.channel.*;
import io.netty.util.AttributeKey;
import java.util.*;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * A negotiated media subchannel below the Minecraft packet codecs. Bytes retain
 * Minecraft framing/encryption, but never become CustomPacketPayload or game packets.
 * Every mutable collection is confined to the channel's Netty event loop.
 */
public final class RawMediaTransport {
    public static final int FRAGMENT_BYTES = 8192;
    private static final int MARKER = 0xffffff7f, MAGIC = 0x434d5201;
    private static final int HEADER = 67, MAX_POSTED_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ASSEMBLY_BYTES = 3 * 1024 * 1024;
    private static final String IN = "custommusic_media_in", OUT = "custommusic_media_out";
    private static final AttributeKey<State> KEY = AttributeKey.valueOf("custommusic:media_state");

    private RawMediaTransport() {}

    public static void install(ChannelPipeline pipeline) {
        if (pipeline.get(IN) != null || pipeline.get("splitter") == null || pipeline.get("prepender") == null) return;
        State state = new State(pipeline.channel());
        if (pipeline.channel().attr(KEY).setIfAbsent(state) != null) return;
        attach(pipeline,state);
    }

    /** Minecraft inserts compression handlers after login. Keep media outside those codecs. */
    public static void refresh(ChannelPipeline pipeline) {
        State state=pipeline.channel().attr(KEY).get();
        if(state==null){install(pipeline);return;}
        if(pipeline.get(IN)!=null)pipeline.remove(IN);
        if(pipeline.get(OUT)!=null)pipeline.remove(OUT);
        attach(pipeline,state);
    }

    private static void attach(ChannelPipeline pipeline, State state) {
        pipeline.addAfter("splitter", IN, new ChannelInboundHandlerAdapter() {
            @Override public void channelRead(ChannelHandlerContext ctx, Object message) {
                if (!(message instanceof ByteBuf bytes) || bytes.readableBytes() < 4
                        || bytes.getInt(bytes.readerIndex()) != MARKER) {
                    ctx.fireChannelRead(message);
                    return;
                }
                try { state.receive(bytes); } finally { bytes.release(); }
            }
            @Override public void channelInactive(ChannelHandlerContext ctx) throws Exception {
                state.clear();
                super.channelInactive(ctx);
            }
        });
        // Calling this handler's context writes backwards through prepender/encrypt,
        // bypassing the ordinary packet encoder and compression handler.
        pipeline.addAfter("prepender", OUT, new ChannelOutboundHandlerAdapter());
    }

    public static boolean available(Channel channel) {
        return channel != null && channel.isActive() && channel.attr(KEY).get() != null;
    }

    /** receive=true accepts data; receive=false allows sending under this ticket. */
    public static void bind(Channel channel, UUID computer, UUID token, boolean receive, Consumer<RelayPacket> sink) {
        if (!available(channel)) return;
        run(channel, () -> channel.attr(KEY).get().bind(computer, token, receive, sink));
    }

    public static void revoke(Channel channel, UUID token) {
        if (channel == null || channel.attr(KEY).get() == null) return;
        run(channel, () -> channel.attr(KEY).get().revoke(token));
    }

    /** Immutable packet bytes may be shared by recipients. True means accepted for bounded
     * event-loop processing, not proof of authorization, socket write or delivery. */
    public static boolean send(Channel channel, UUID token, RelayPacket packet) {
        if (!available(channel)) return false;
        State state = channel.attr(KEY).get();
        int size = packet.data().length;
        if (state.posted.addAndGet(size) > MAX_POSTED_BYTES) {
            state.posted.addAndGet(-size);
            return false;
        }
        boolean scheduled = run(channel, () -> {
            try { state.enqueue(token, packet); } finally { state.posted.addAndGet(-size); }
        });
        if (!scheduled) state.posted.addAndGet(-size);
        return scheduled;
    }

    private static boolean run(Channel channel, Runnable action) {
        if (channel.eventLoop().inEventLoop()) { action.run(); return true; }
        try { channel.eventLoop().execute(action); return true; }
        catch (RejectedExecutionException ignored) { return false; }
    }

    private record Permit(UUID computer, UUID token, boolean receiving, Consumer<RelayPacket> sink) {}
    private record AssemblyKey(UUID ticket, long sequence) {}
    private static final class Assembly {
        final Permit permit; final int kind; final long time, born = System.nanoTime();
        final byte[] bytes; final BitSet received = new BitSet(); int count;
        Assembly(Permit p, int kind, long time, int total) { permit=p;this.kind=kind;this.time=time;bytes=new byte[total]; }
    }
    private static final class Frame {
        final RelayPacket packet; final long sequence; int offset;
        Frame(RelayPacket packet, long sequence) { this.packet=packet;this.sequence=sequence; }
    }
    private static final class Output {
        final Permit permit; final ArrayDeque<Frame> audio = new ArrayDeque<>();
        Frame audioNow, imageNow, imageNext;
        Output(Permit permit) { this.permit=permit; }
        boolean pending() { return audioNow!=null || !audio.isEmpty() || imageNow!=null || imageNext!=null; }
        Frame audio() { if(audioNow==null)audioNow=audio.pollFirst();return audioNow; }
        Frame image() { if(imageNow==null){imageNow=imageNext;imageNext=null;}return imageNow; }
    }
    private static final class State {
        final Channel channel;
        final AtomicInteger posted = new AtomicInteger();
        final Map<UUID, Permit> permits = new HashMap<>();
        final LinkedHashMap<UUID, Output> outputs = new LinkedHashMap<>();
        final LinkedHashMap<AssemblyKey, Assembly> assemblies = new LinkedHashMap<>();
        double tokens=256*1024;long refill=System.nanoTime();
        int assemblyBytes, cursor, rawBytes; long sequence, nextPump = System.nanoTime(), window = System.nanoTime(); boolean pumping;
        State(Channel channel) { this.channel=channel; }

        void bind(UUID computer, UUID token, boolean receive, Consumer<RelayPacket> sink) {
            Permit old=permits.get(token);
            if(old!=null&&old.computer.equals(computer)&&old.receiving==receive)return;
            if(permits.size()>=8&&!permits.containsKey(token))return;
            revoke(token);
            permits.put(token,new Permit(computer,token,receive,Objects.requireNonNull(sink)));
        }
        void revoke(UUID token) {
            permits.remove(token);outputs.remove(token);
            var it=assemblies.entrySet().iterator();
            while(it.hasNext()){var e=it.next();if(e.getKey().ticket.equals(token)){assemblyBytes-=e.getValue().bytes.length;it.remove();}}
        }
        void clear() { permits.clear();outputs.clear();assemblies.clear();assemblyBytes=0;pumping=false; }

        void receive(ByteBuf input) {
            long now=System.nanoTime();
            if(now-window>1_000_000_000L){window=now;rawBytes=0;}
            rawBytes+=input.readableBytes();
            if(rawBytes>64*1024*1024){channel.close();return;}
            if(input.readableBytes()<HEADER||input.readableBytes()>HEADER+FRAGMENT_BYTES)return;
            input.skipBytes(4);
            if(input.readInt()!=MAGIC)return;
            UUID computer=new UUID(input.readLong(),input.readLong()),ticket=new UUID(input.readLong(),input.readLong());
            Permit permit=permits.get(ticket);
            // Reject revoked/wrong-direction tickets before allocating a media buffer.
            if(permit==null||!permit.receiving||!permit.computer.equals(computer))return;
            long seq=input.readLong();int kind=input.readUnsignedByte();long time=input.readLong();
            int total=input.readInt(),offset=input.readInt(),length=input.readUnsignedShort();
            int maximum=kind==RelayPacket.IMAGE?512*1024:kind==RelayPacket.AUDIO?16388:0;
            if(total<1||total>maximum||offset<0||offset%FRAGMENT_BYTES!=0||length<1||length>FRAGMENT_BYTES
                    ||offset>total-length||length!=Math.min(FRAGMENT_BYTES,total-offset)||input.readableBytes()!=length)return;
            if(kind==RelayPacket.AUDIO && (total<8 || total%4!=0))return;
            var it=assemblies.entrySet().iterator();
            while(it.hasNext()){
                var row=it.next();var a=row.getValue();
                if(now-a.born>2_000_000_000L || kind==RelayPacket.IMAGE&&offset==0&&a.kind==RelayPacket.IMAGE
                        &&row.getKey().ticket.equals(ticket)&&row.getKey().sequence!=seq){assemblyBytes-=a.bytes.length;it.remove();}
            }
            AssemblyKey key=new AssemblyKey(ticket,seq);Assembly a=assemblies.get(key);
            if(a==null){
                while(!assemblies.isEmpty()&&(assemblies.size()>=16||assemblyBytes+total>MAX_ASSEMBLY_BYTES)){
                    var first=assemblies.entrySet().iterator();var old=first.next();assemblyBytes-=old.getValue().bytes.length;first.remove();
                }
                if(assemblyBytes+total>MAX_ASSEMBLY_BYTES)return;
                a=new Assembly(permit,kind,time,total);assemblies.put(key,a);assemblyBytes+=total;
            }
            if(a.kind!=kind||a.time!=time||a.bytes.length!=total||a.permit!=permit)return;
            int fragment=offset/FRAGMENT_BYTES;if(a.received.get(fragment))return;
            input.readBytes(a.bytes,offset,length);a.received.set(fragment);a.count+=length;
            if(a.count!=total)return;
            assemblies.remove(key);assemblyBytes-=total;
            if(kind==RelayPacket.IMAGE&&(total<4||(a.bytes[0]&255)!=255||(a.bytes[1]&255)!=216))return;
            if(kind==RelayPacket.AUDIO){int rate=java.nio.ByteBuffer.wrap(a.bytes).getInt();if(rate<8000||rate>96000)return;}
            try { permit.sink.accept(new RelayPacket(kind,time,a.bytes)); }
            catch (RuntimeException ignored) { /* Bad media must never crash the game connection. */ }
        }

        void enqueue(UUID token, RelayPacket packet) {
            Permit permit=permits.get(token);if(permit==null||permit.receiving||!channel.isActive())return;
            Output output=outputs.computeIfAbsent(token,id->new Output(permit));Frame frame=new Frame(packet,++sequence);
            if(packet.kind()==RelayPacket.IMAGE)output.imageNext=frame;
            else{if(output.audio.size()>=12)output.audio.removeFirst();output.audio.addLast(frame);}
            if(!pumping){pumping=true;long wait=nextPump-System.nanoTime();if(wait<=0)pump();else try{channel.eventLoop().schedule(this::pump,wait,TimeUnit.NANOSECONDS);}catch(RejectedExecutionException ignored){clear();}}
        }
        void pump() {
            if(!channel.isActive()){clear();return;}
            long now=System.nanoTime();tokens=Math.min(256*1024,tokens+(now-refill)/1_000_000_000d*ru.custommusic.MediaTransportConfig.bandwidth());refill=now;nextPump=now+4_000_000L;
            if(channel.isWritable()){
                var list=new ArrayList<>(outputs.values());
                for(int n=0;n<32&&!list.isEmpty()&&tokens>=HEADER+FRAGMENT_BYTES&&channel.isWritable();n++){
                    Output chosen=null;Frame frame=null;
                    for(int i=0;i<list.size();i++){var o=list.get(Math.floorMod(cursor+i,list.size()));var f=o.audio();if(f!=null){chosen=o;frame=f;cursor=Math.floorMod(cursor+i+1,list.size());break;}}
                    if(frame==null)for(int i=0;i<list.size();i++){var o=list.get(Math.floorMod(cursor+i,list.size()));var f=o.image();if(f!=null){chosen=o;frame=f;cursor=Math.floorMod(cursor+i+1,list.size());break;}}
                    if(frame==null)break;
                    tokens-=HEADER+Math.min(FRAGMENT_BYTES,frame.packet.data().length-frame.offset);write(chosen,frame);
                    if(frame.offset==frame.packet.data().length){if(frame.packet.kind()==RelayPacket.AUDIO)chosen.audioNow=null;else chosen.imageNow=null;}
                }
                channel.flush();
            }
            outputs.entrySet().removeIf(e->!e.getValue().pending());
            if(outputs.isEmpty()){pumping=false;return;}
            try { channel.eventLoop().schedule(this::pump,4,TimeUnit.MILLISECONDS); }
            catch(RejectedExecutionException ignored){clear();}
        }
        void write(Output output, Frame frame) {
            var context=channel.pipeline().context(OUT);if(context==null){clear();return;}
            int length=Math.min(FRAGMENT_BYTES,frame.packet.data().length-frame.offset);
            ByteBuf bytes=channel.alloc().buffer(HEADER+length,HEADER+length);
            bytes.writeInt(MARKER).writeInt(MAGIC);
            bytes.writeLong(output.permit.computer.getMostSignificantBits()).writeLong(output.permit.computer.getLeastSignificantBits());
            bytes.writeLong(output.permit.token.getMostSignificantBits()).writeLong(output.permit.token.getLeastSignificantBits());
            bytes.writeLong(frame.sequence).writeByte(frame.packet.kind()).writeLong(frame.packet.time());
            bytes.writeInt(frame.packet.data().length).writeInt(frame.offset).writeShort(length);
            bytes.writeBytes(frame.packet.data(),frame.offset,length);frame.offset+=length;
            context.write(bytes).addListener(f->{if(!f.isSuccess())channel.close();});
        }
    }
}
