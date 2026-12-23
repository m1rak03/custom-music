package ru.custommusic;

import io.netty.buffer.*;
import io.netty.channel.*;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.*;
import io.netty.util.ReferenceCountUtil;
import java.util.*;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import ru.custommusic.desktop.RawMediaTransport;
import ru.custommusic.desktop.RelayPacket;
import static org.junit.jupiter.api.Assertions.*;

/** Real framed byte transport; media must never reach ordinary compression/packet codecs. */
final class RawMediaTransportTest {
    @Test void secondViewerJoinsAPlayingProjector() throws Exception {
        try(var host=link();var first=link();var late=link()){
            UUID id=UUID.randomUUID(),up=UUID.randomUUID(),one=UUID.randomUUID(),two=UUID.randomUUID();
            List<RelayPacket> a=new ArrayList<>(), b=new ArrayList<>();
            RawMediaTransport.bind(host.source,id,up,false,p->{});
            RawMediaTransport.bind(first.source,id,one,false,p->{});
            RawMediaTransport.bind(first.receiver,id,one,true,a::add);
            RawMediaTransport.bind(host.receiver,id,up,true,p->{
                RawMediaTransport.send(first.source,one,p);
                RawMediaTransport.send(late.source,two,p);
            });
            int[] rgb=new int[DesktopFrameCodec.WIDTH*DesktopFrameCodec.HEIGHT];
            Arrays.fill(rgb,0x235599);
            byte[] jpeg=DesktopFrameCodec.encode(rgb,DesktopFrameCodec.WIDTH,DesktopFrameCodec.HEIGHT);
            RawMediaTransport.send(host.source,up,new RelayPacket(RelayPacket.IMAGE,100,jpeg));
            await(host,()->{tick(first);tick(late);return a.size()==1;});
            RawMediaTransport.bind(late.source,id,two,false,p->{});
            RawMediaTransport.bind(late.receiver,id,two,true,b::add);
            byte[] pcm=new byte[8196];
            java.nio.ByteBuffer.wrap(pcm).putInt(48000);
            Arrays.fill(pcm,4,pcm.length,(byte)32);
            RawMediaTransport.send(host.source,up,new RelayPacket(RelayPacket.IMAGE,200,jpeg));
            RawMediaTransport.send(host.source,up,new RelayPacket(RelayPacket.AUDIO,200,pcm));
            await(host,()->{tick(first);tick(late);return a.size()==3&&b.size()==2;});
            for(var packets:List.of(a,b)){
                var image=packets.stream().filter(p->p.kind()==RelayPacket.IMAGE&&p.time()==200).findFirst().orElseThrow();
                assertArrayEquals(jpeg,image.data());
                int pixel=DesktopFrameCodec.decode(image.data())[0];
                assertTrue(Math.abs(((pixel>>>16)&255)-0x23)<5);
                assertTrue(Math.abs((pixel&255)-0x99)<5);
                assertArrayEquals(pcm,packets.stream().filter(p->p.kind()==RelayPacket.AUDIO).findFirst().orElseThrow().data());
            }
        }
    }

    @Test void twoViewersReceiveBothScreenAudioFeedsAlongsideVideo()throws Exception{
        try(var publisher=link();var first=link();var second=link()){
            var devices=List.of(UUID.randomUUID(),UUID.randomUUID());var heardFirst=new ArrayList<RelayPacket>();var heardSecond=new ArrayList<RelayPacket>();
            for(int i=0;i<2;i++){
                UUID device=devices.get(i),upload=UUID.randomUUID(),one=UUID.randomUUID(),two=UUID.randomUUID();
                RawMediaTransport.bind(publisher.source,device,upload,false,p->{});
                RawMediaTransport.bind(first.source,device,one,false,p->{});RawMediaTransport.bind(second.source,device,two,false,p->{});
                RawMediaTransport.bind(first.receiver,device,one,true,heardFirst::add);RawMediaTransport.bind(second.receiver,device,two,true,heardSecond::add);
                RawMediaTransport.bind(publisher.receiver,device,upload,true,p->{RawMediaTransport.send(first.source,one,p);RawMediaTransport.send(second.source,two,p);});
                RawMediaTransport.send(publisher.source,upload,image(200*1024,10+i));
                for(int n=0;n<8;n++){byte[] pcm=new byte[4100];java.nio.ByteBuffer.wrap(pcm).putInt(48000);Arrays.fill(pcm,4,pcm.length,(byte)(30+i));RawMediaTransport.send(publisher.source,upload,new RelayPacket(RelayPacket.AUDIO,i*100L+n,pcm));}
            }
            await(publisher,()->{tick(first);tick(second);return heardFirst.stream().filter(p->p.kind()==RelayPacket.AUDIO).count()==16&&heardSecond.stream().filter(p->p.kind()==RelayPacket.AUDIO).count()==16&&heardFirst.stream().filter(p->p.kind()==RelayPacket.IMAGE).count()==2&&heardSecond.stream().filter(p->p.kind()==RelayPacket.IMAGE).count()==2;});
            for(int source=0;source<2;source++)for(int sample=0;sample<8;sample++){long pts=source*100L+sample;var a=heardFirst.stream().filter(p->p.kind()==RelayPacket.AUDIO&&p.time()==pts).findFirst().orElseThrow();var b=heardSecond.stream().filter(p->p.kind()==RelayPacket.AUDIO&&p.time()==pts).findFirst().orElseThrow();assertArrayEquals(a.data(),b.data());assertEquals(30+source,a.data()[4]);}
            assertEquals(0,first.input.decoded);assertEquals(0,second.input.decoded);
        }
    }
    private static final int COMPRESSED_MARKER=0x51;
    private static final class Counts { int encoded,compressed,decompressed,decoded,wireFrames; }
    private record Link(EmbeddedChannel source,EmbeddedChannel receiver,Counts output,Counts input) implements AutoCloseable {
        public void close(){source.finishAndReleaseAll();receiver.finishAndReleaseAll();}
    }
    private static ChannelHandler decompressor(Counts counts){return new MessageToMessageDecoder<ByteBuf>(){
            protected void decode(ChannelHandlerContext c,ByteBuf bytes,List<Object> out){
                counts.decompressed++;
                if(!bytes.isReadable()||bytes.getUnsignedByte(bytes.readerIndex())!=COMPRESSED_MARKER)
                    throw new IllegalStateException("Raw media reached Minecraft decompression");
                out.add(bytes.retainedSlice(bytes.readerIndex()+1,bytes.readableBytes()-1));
            }
        };}
    private static ChannelHandler compressor(Counts counts){return new MessageToMessageEncoder<ByteBuf>(){
            protected void encode(ChannelHandlerContext c,ByteBuf bytes,List<Object> out){
                counts.compressed++;out.add(c.alloc().buffer(bytes.readableBytes()+1).writeByte(COMPRESSED_MARKER).writeBytes(bytes,bytes.readerIndex(),bytes.readableBytes()));
            }
        };}
    private static void compression(EmbeddedChannel channel,Counts counts){
        channel.pipeline().addAfter("splitter","decompress",decompressor(counts));
        channel.pipeline().addAfter("prepender","compress",compressor(counts));
    }
    private static EmbeddedChannel endpoint(Counts counts){return endpoint(counts,true);}
    private static EmbeddedChannel endpoint(Counts counts,boolean compressed){
        var channel=new EmbeddedChannel();
        channel.pipeline().addLast("splitter",new Splitter());
        channel.pipeline().addLast("prepender",new Prepender());
        channel.pipeline().addLast("decoder",new MessageToMessageDecoder<ByteBuf>(){
            protected void decode(ChannelHandlerContext c,ByteBuf bytes,List<Object> out){counts.decoded++;out.add(bytes.retain());}
        });
        channel.pipeline().addLast("encoder",new MessageToMessageEncoder<ByteBuf>(){
            protected void encode(ChannelHandlerContext c,ByteBuf bytes,List<Object> out){counts.encoded++;out.add(bytes.retain());}
        });
        channel.pipeline().addLast("packet_handler",new ChannelDuplexHandler());
        if(compressed)compression(channel,counts);RawMediaTransport.install(channel.pipeline());return channel;
    }
    private static Link link(){var output=new Counts();var input=new Counts();return new Link(endpoint(output),endpoint(input),output,input);}
    private static void drain(Link link){
        Object raw;
        while((raw=link.source.readOutbound())!=null){
            try{assertInstanceOf(ByteBuf.class,raw);link.output.wireFrames++;Object owned=raw;raw=null;link.receiver.writeInbound(owned);}
            finally{ReferenceCountUtil.release(raw);}
        }
    }
    private static void tick(Link link){link.source.runPendingTasks();link.source.runScheduledPendingTasks();drain(link);link.receiver.runPendingTasks();link.receiver.runScheduledPendingTasks();link.source.checkException();link.receiver.checkException();}
    private static void await(Link link,BooleanSupplier condition)throws Exception{
        long until=System.nanoTime()+3_000_000_000L;
        do{tick(link);if(condition.getAsBoolean())return;Thread.sleep(2);}while(System.nanoTime()<until);
        fail("Bounded media pump did not deliver before timeout");
    }
    private static RelayPacket image(int size,int salt){var bytes=new byte[size];new Random(salt).nextBytes(bytes);bytes[0]=(byte)255;bytes[1]=(byte)216;return new RelayPacket(RelayPacket.IMAGE,123456+salt,bytes);}
    private static byte[] inbound(EmbeddedChannel channel){ByteBuf value=channel.readInbound();assertNotNull(value);try{byte[] result=new byte[value.readableBytes()];value.readBytes(result);return result;}finally{value.release();}}

    @Test void ordinaryPacketsStillPassThroughTheExistingCodecsUnchanged()throws Exception{
        try(var link=link()){
            byte[] payload={0x13,0x06,0x02,0x70,(byte)0xff};
            link.source.writeOutbound(Unpooled.wrappedBuffer(payload));tick(link);
            assertArrayEquals(payload,inbound(link.receiver));
            assertEquals(1,link.output.encoded);assertEquals(1,link.output.compressed);
            assertEquals(1,link.input.decompressed);assertEquals(1,link.input.decoded);
            assertTrue(link.source.isOpen());assertTrue(link.receiver.isOpen());
        }
    }
    @Test void fragmentsAndReassemblesMediaWithoutMinecraftCompressionOrPacketCodecs()throws Exception{
        try(var link=link()){
            UUID device=UUID.randomUUID(),token=UUID.randomUUID();var received=new ArrayList<RelayPacket>();
            RawMediaTransport.bind(link.source,device,token,false,p->fail("Outbound binding accepted inbound data"));
            RawMediaTransport.bind(link.receiver,device,token,true,received::add);
            var sent=image(128*1024,19);assertTrue(RawMediaTransport.send(link.source,token,sent));
            await(link,()->!received.isEmpty());
            assertEquals(1,received.size());assertArrayEquals(sent.data(),received.getFirst().data());assertEquals(sent.time(),received.getFirst().time());
            assertTrue(link.output.wireFrames>1,"Large image was not fragmented");
            assertEquals(0,link.output.encoded);assertEquals(0,link.output.compressed);
            assertEquals(0,link.input.decompressed);assertEquals(0,link.input.decoded);assertNull(link.receiver.readInbound());
        }
    }
    @Test void missingOrRevokedLeasesDropMediaButDoNotBreakGamePackets()throws Exception{
        try(var link=link()){
            UUID device=UUID.randomUUID(),token=UUID.randomUUID();var received=new ArrayList<RelayPacket>();
            RawMediaTransport.send(link.source,token,image(32,1));tick(link);assertEquals(0,link.output.wireFrames,"Unbound sender wrote raw bytes");
            RawMediaTransport.bind(link.source,device,token,false,p->{});
            assertTrue(RawMediaTransport.send(link.source,token,image(32,2)));
            await(link,()->link.output.wireFrames>0);assertTrue(received.isEmpty());assertNull(link.receiver.readInbound());
            assertEquals(0,link.input.decompressed);assertEquals(0,link.input.decoded);
            RawMediaTransport.bind(link.receiver,device,token,true,received::add);
            assertTrue(RawMediaTransport.send(link.source,token,image(32,3)));await(link,()->received.size()==1);
            RawMediaTransport.revoke(link.receiver,token);link.receiver.runPendingTasks();int before=link.output.wireFrames;
            assertTrue(RawMediaTransport.send(link.source,token,image(32,4)));await(link,()->link.output.wireFrames>before);assertEquals(1,received.size());
            RawMediaTransport.revoke(link.source,token);link.source.runPendingTasks();int revokedCount=link.output.wireFrames;RawMediaTransport.send(link.source,token,image(32,5));tick(link);assertEquals(revokedCount,link.output.wireFrames,"Revoked sender wrote bytes");
            byte[] payload={0x22,0x01,0x7f};link.source.writeOutbound(Unpooled.wrappedBuffer(payload));tick(link);assertArrayEquals(payload,inbound(link.receiver));
        }
    }
    @Test void bindingsAreScopedToTheConnectionEvenWhenTwoDevicesUseTheSameToken()throws Exception{
        try(var first=link();var second=link()){
            UUID a=UUID.randomUUID(),b=UUID.randomUUID(),token=UUID.randomUUID();
            var ra=new ArrayList<RelayPacket>();var rb=new ArrayList<RelayPacket>();
            RawMediaTransport.bind(first.source,a,token,false,p->{});RawMediaTransport.bind(first.receiver,a,token,true,ra::add);
            RawMediaTransport.bind(second.source,b,token,false,p->{});RawMediaTransport.bind(second.receiver,b,token,true,rb::add);
            var pa=image(25*1024,41);var pb=image(35*1024,42);
            assertTrue(RawMediaTransport.send(first.source,token,pa));assertTrue(RawMediaTransport.send(second.source,token,pb));
            await(first,()->{tick(second);return !ra.isEmpty()&&!rb.isEmpty();});
            assertEquals(1,ra.size());assertEquals(1,rb.size());assertArrayEquals(pa.data(),ra.getFirst().data());assertArrayEquals(pb.data(),rb.getFirst().data());
            assertEquals(0,first.input.decompressed);assertEquals(0,second.input.decompressed);
        }
    }

    @Test void mediaStillBypassesCompressionInsertedAfterTransportInstallation()throws Exception{
        var output=new Counts();var input=new Counts();
        try(var link=new Link(endpoint(output,false),endpoint(input,false),output,input)){
            // This is the order used when Minecraft enables login compression.
            compression(link.source,output);compression(link.receiver,input);
            RawMediaTransport.refresh(link.source.pipeline());RawMediaTransport.refresh(link.receiver.pipeline());
            UUID device=UUID.randomUUID(),token=UUID.randomUUID();var got=new ArrayList<RelayPacket>();
            RawMediaTransport.bind(link.source,device,token,false,p->{});RawMediaTransport.bind(link.receiver,device,token,true,got::add);
            var media=image(24*1024,67);assertTrue(RawMediaTransport.send(link.source,token,media));await(link,()->!got.isEmpty());assertArrayEquals(media.data(),got.getFirst().data());
            assertEquals(0,output.compressed);assertEquals(0,input.decompressed);
            byte[] ordinary={0x04,0x03,0x02,0x01};link.source.writeOutbound(Unpooled.wrappedBuffer(ordinary));tick(link);assertArrayEquals(ordinary,inbound(link.receiver));
            assertEquals(1,output.encoded);assertEquals(1,output.compressed);assertEquals(1,input.decompressed);assertEquals(1,input.decoded);
        }
    }

    private static EmbeddedChannel localEndpoint(Counts counts){
        var channel=new EmbeddedChannel();
        channel.pipeline().addLast("splitter",new ChannelInboundHandlerAdapter());
        channel.pipeline().addLast("prepender",new ChannelOutboundHandlerAdapter());
        channel.pipeline().addLast("decoder",new ChannelInboundHandlerAdapter(){
            public void channelRead(ChannelHandlerContext ctx,Object value){counts.decoded++;ctx.fireChannelRead(value);}
        });
        channel.pipeline().addLast("encoder",new ChannelOutboundHandlerAdapter(){
            public void write(ChannelHandlerContext ctx,Object value,ChannelPromise promise){counts.encoded++;ctx.write(value,promise);}
        });
        channel.pipeline().addLast("packet_handler",new ChannelDuplexHandler());
        RawMediaTransport.install(channel.pipeline());return channel;
    }
    @Test void integratedLocalConnectionNeedsNeitherByteFramingNorCompression()throws Exception{
        var output=new Counts();var input=new Counts();
        try(var link=new Link(localEndpoint(output),localEndpoint(input),output,input)){
            UUID device=UUID.randomUUID(),token=UUID.randomUUID();var got=new ArrayList<RelayPacket>();
            RawMediaTransport.bind(link.source,device,token,false,p->{});RawMediaTransport.bind(link.receiver,device,token,true,got::add);
            var media=image(36*1024,80);assertTrue(RawMediaTransport.send(link.source,token,media));await(link,()->!got.isEmpty());assertArrayEquals(media.data(),got.getFirst().data());
            assertEquals(0,output.encoded);assertEquals(0,input.decoded);assertTrue(output.wireFrames>1);
            Object ordinary=new Object();link.source.writeOutbound(ordinary);Object delivered=link.source.readOutbound();assertSame(ordinary,delivered);link.receiver.writeInbound(delivered);assertSame(ordinary,link.receiver.readInbound());
            assertEquals(1,output.encoded);assertEquals(1,input.decoded);assertTrue(link.source.isOpen());assertTrue(link.receiver.isOpen());
        }
    }

    /** Minecraft's outer framing, without triggering its bootstrap from a unit test. */
    private static final class Splitter extends ByteToMessageDecoder {
        protected void decode(ChannelHandlerContext ctx,ByteBuf in,List<Object> out){
            in.markReaderIndex();int size=0;
            for(int shift=0;shift<21;shift+=7){if(!in.isReadable()){in.resetReaderIndex();return;}int part=in.readUnsignedByte();size|=(part&127)<<shift;if((part&128)==0){if(in.readableBytes()<size){in.resetReaderIndex();return;}out.add(in.readRetainedSlice(size));return;}}
            throw new CorruptedFrameException("Frame VarInt exceeds 21 bits");
        }
    }
    private static final class Prepender extends MessageToByteEncoder<ByteBuf> {
        protected void encode(ChannelHandlerContext ctx,ByteBuf data,ByteBuf out){
            int length=data.readableBytes();do{int part=length&127;length>>>=7;out.writeByte(length==0?part:part|128);}while(length!=0);out.writeBytes(data,data.readerIndex(),data.readableBytes());
        }
    }
}
