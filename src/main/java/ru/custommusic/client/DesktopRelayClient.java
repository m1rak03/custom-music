package ru.custommusic.client;

import com.mojang.blaze3d.platform.NativeImage;
import io.netty.channel.Channel;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import ru.custommusic.*;
import ru.custommusic.desktop.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** One authenticated raw media subchannel per computer on the existing game connection. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class DesktopRelayClient {
    private static final ExecutorService IO=Executors.newFixedThreadPool(4,r->{var t=new Thread(r,"CustomMusic media codec");t.setDaemon(true);return t;});
    private static final UUID ZERO=new UUID(0,0);
    private static final Map<UUID,Viewer> viewers=new HashMap<>();
    private static volatile UUID publishing;
    private static BlockPos publisherPos;
    private static volatile Stream publisher;private static volatile VideoPcm publisherPcm=new VideoPcm();
    private static long publishRequest,awaitingPresentationUntil;
    static boolean starting(){return publishing!=null && clock()<awaitingPresentationUntil;}
    private static volatile String broadcastStatus="off",problem="";
    private static String world;
    private static String endpoint(){return Component.translatable("relay.custommusic.game_connection").getString();}
    public static long clock(){return System.nanoTime()/1_000_000;}
    public static String status(){return broadcastStatus;}
    public static Component details(){return Component.translatable("relay.custommusic."+(problem.isEmpty()?broadcastStatus:problem),endpoint());}
    public static Component receiverDetails(UUID id){var v=viewers.get(id);return Component.translatable("relay.custommusic."+(v==null?"connecting":v.error),endpoint());}
    public static boolean isPublishing(UUID id){return id!=null&&id.equals(publishing);}
    private static Channel channel(){var mc=Minecraft.getInstance();return mc.getConnection()==null?null:mc.getConnection().getConnection().channel();}

    public static void start(ComputerEntity computer){
        if(computer==null||!computer.powered)return;
        stop();publishing=computer.id;publisherPos=computer.getBlockPos();world=computer.getLevel().dimension().location().toString();
        awaitingPresentationUntil=computer.presenting?0:clock()+5000;
        var prior=viewers.remove(computer.id);
        if(prior!=null)prior.close();
        problem="";broadcastStatus="connecting";requestPublisher();
    }
    public static void stop(){
        if(publishing!=null&&Minecraft.getInstance().getConnection()!=null)
            DesktopRelayNetwork.send(new DesktopRelayNetwork.Request(publishing,publisherPos,ZERO,BlockPos.ZERO,true,true));
        if(publishing!=null)DesktopAudio.close(publishing);publishing=null;
        var retiredPcm=publisherPcm;publisherPcm=new VideoPcm();retiredPcm.reset();
        publisherPos=null;publishRequest=0;awaitingPresentationUntil=0;broadcastStatus="off";problem="";
        var old=publisher;publisher=null;if(old!=null)old.close();
    }
    private static void requestPublisher(){
        publishRequest=clock();
        DesktopRelayNetwork.send(new DesktopRelayNetwork.Request(publishing,publisherPos,ZERO,BlockPos.ZERO,true,false));
    }
    public static void observe(DisplayEntity display){
        var mc=Minecraft.getInstance();
        if(isPublishing(display.computerId)||display.hasSharedVideo())return;
        if(mc.level==null||mc.player==null||!display.enabled||!display.canView(mc.player)||display.presentedApp<0
                ||!"connected".equals(display.route)||display.computerId==null||display.computer==null
                ||mc.player.distanceToSqr(display.getBlockPos().getCenter())>128*128)return;
        world=mc.level.dimension().location().toString();
        if(viewers.size()>=Math.min(4,MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))&&!viewers.containsKey(display.computerId))return;
        var viewer=viewers.computeIfAbsent(display.computerId,Viewer::new);
        if(viewer.displayPos==null||mc.player.distanceToSqr(display.getBlockPos().getCenter())<mc.player.distanceToSqr(viewer.displayPos.getCenter())||clock()-viewer.request>1500){
            viewer.computerPos=display.computer;viewer.displayPos=display.getBlockPos();viewer.displayId=display.id;
        }
        if(clock()-viewer.request>2000)requestViewer(viewer);
    }
    private static void requestViewer(Viewer viewer){
        viewer.request=clock();
        DesktopRelayNetwork.send(new DesktopRelayNetwork.Request(viewer.id,viewer.computerPos,viewer.displayId,viewer.displayPos,false,false));
    }
    public static void lease(DesktopRelayNetwork.Lease lease){
        if(!lease.error().isEmpty()||lease.token().equals(ZERO)){
            if(lease.publishing()&&isPublishing(lease.computer())){
                broadcastStatus="unavailable";problem=lease.error().isEmpty()?"server_error":lease.error();
                if(publisher!=null){publisher.close();publisher=null;}
            }else{var viewer=viewers.get(lease.computer());if(viewer!=null){viewer.error=lease.error().isEmpty()?"server_error":lease.error();if(viewer.stream!=null){viewer.stream.close();viewer.stream=null;}DesktopAudio.close(viewer.id);viewer.pcm.reset();}}
            return;
        }
        Channel channel=channel();
        if(!RawMediaTransport.available(channel)){
            if(lease.publishing()&&isPublishing(lease.computer())){problem="server_error";broadcastStatus="unavailable";}
            return;
        }
        if(lease.publishing()){
            if(!isPublishing(lease.computer())||!DesktopLocalCapture.enabledFor(publishing))return;
            if(publisher!=null&&!publisher.closed.get()&&publisher.token.equals(lease.token()))return;
            if(publisher!=null)publisher.close();
            publisher=new Stream(lease.computer(),lease.token(),channel,true);
            broadcastStatus="connected";problem="";
        }else{
            var viewer=viewers.get(lease.computer());if(viewer==null)return;
            if(viewer.stream!=null&&!viewer.stream.closed.get()&&viewer.stream.token.equals(lease.token()))return;
            if(viewer.stream!=null)viewer.stream.close();if(viewer.texture!=null){viewer.texture.close();viewer.texture=null;}viewer.pcm.reset();
            viewer.stream=new Stream(viewer.id,lease.token(),channel,false);viewer.error="connected";viewer.connectedAt=clock();
        }
    }
    public static void submit(NativeImage image){
        var stream=publisher;if(stream==null||stream.closed.get())return;
        int[] rgb=new int[DesktopFrameCodec.WIDTH*DesktopFrameCodec.HEIGHT];
        for(int y=0;y<DesktopFrameCodec.HEIGHT;y++)for(int x=0;x<DesktopFrameCodec.WIDTH;x++){
            int c=image.getPixelRGBA(x,y);rgb[y*DesktopFrameCodec.WIDTH+x]=((c&255)<<16)|(c&0xff00)|((c>>>16)&255);
        }
        stream.raw.set(new Raw(new DesktopFrameCodec.Frame(DesktopFrameCodec.WIDTH,DesktopFrameCodec.HEIGHT,rgb),clock()));stream.schedule();
    }
    public static void submit(DesktopFrameCodec.Frame frame){var stream=publisher;if(stream==null||stream.closed.get())return;stream.raw.set(new Raw(frame,clock()));stream.schedule();}
    public static void audio(int rate,byte[] pcm){
        // A selected local source feeds its own physically routed speakers even while
        // the server relay is negotiating, disabled or unavailable. Transmission
        // remains separately gated by the current authenticated stream.
        var local=publisherPcm;var device=publishing;var stream=publisher;
        if(device==null||pcm==null||pcm.length<4||pcm.length>16384||pcm.length%4!=0||rate<8000||rate>96000)return;
        local.appendStereo(rate,-1,pcm);
        if(stream==null||stream.closed.get()||stream!=publisher||local!=publisherPcm||!device.equals(stream.id))return;
        byte[] data=new byte[pcm.length+4];ByteBuffer.wrap(data).putInt(rate).put(pcm);
        var packet=new RelayPacket(RelayPacket.AUDIO,clock(),data);
        if(!stream.audio.offer(packet)){stream.audio.poll();stream.audio.offer(packet);}stream.schedule();
    }
    public static int textureFor(DisplayEntity display){
        var viewer=display.computerId==null?null:viewers.get(display.computerId);
        return !display.hasSharedVideo()&&display.enabled&&display.presentedApp>=0&&viewer!=null&&viewer.stream!=null&&!viewer.stream.closed.get()&&viewer.texture!=null&&clock()-viewer.updated<3000?viewer.texture.getId():0;
    }

    /** Ratio of the exact frame that was already uploaded, not today's configured dimensions. */
    static double textureAspect(DisplayEntity display,int id){
        var viewer=display.computerId==null?null:viewers.get(display.computerId);
        return id>0&&viewer!=null&&viewer.texture!=null&&viewer.texture.getId()==id?viewer.texture.aspect():16d/9;
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||world!=null&&!world.equals(mc.level.dimension().location().toString())){clear();return;}
        long now=clock();
        if(publishing!=null){
            if(publisherPos==null||!mc.level.hasChunkAt(publisherPos)||!(mc.level.getBlockEntity(publisherPos) instanceof ComputerEntity computer)
                    ||!computer.id.equals(publishing)||!computer.powered||(!computer.presenting&&!starting())||!computer.allowed(mc.player)||!DesktopLocalCapture.enabledFor(publishing))stop();
            else {
                if(computer.presenting)awaitingPresentationUntil=0;
                if(now-publishRequest>2000)requestPublisher();
            }
        }
        // Do not rely on the screen renderer to keep projector sound alive.
        if(mc.player.tickCount%10==0){
            var nearest=new HashMap<UUID,DisplayEntity>();
            for(var d:MediaClientIndex.displays()){
                if(!(d instanceof ProjectorEntity p)||p.screen==null||d.isRemoved()||!d.enabled
                        ||d.computerId==null||d.presentedApp<0||d.hasSharedVideo()
                        ||!"connected".equals(d.route)||!d.canView(mc.player))continue;
                nearest.merge(d.computerId,d,(a,b)->mc.player.distanceToSqr(a.getBlockPos().getCenter())
                    <=mc.player.distanceToSqr(b.getBlockPos().getCenter())?a:b);
            }
            nearest.values().forEach(DesktopRelayClient::observe);
        }
        if(publishing!=null&&publisherPos!=null)DesktopAudio.update(publishing,publisherPos,null,null,publisherPcm);
        for(var viewer:List.copyOf(viewers.values())){
            var display=viewer.displayPos!=null&&mc.level.hasChunkAt(viewer.displayPos)&&mc.level.getBlockEntity(viewer.displayPos) instanceof DisplayEntity d?d:null;
            if(display==null||!display.id.equals(viewer.displayId)||!display.enabled||display.hasSharedVideo()||display.presentedApp<0||!viewer.id.equals(display.computerId)
                    ||!"connected".equals(display.route)||!display.canView(mc.player)||mc.player.distanceToSqr(viewer.displayPos.getCenter())>128*128){
                viewer.close();viewers.remove(viewer.id);continue;
            }
            if(now-viewer.request>2000)requestViewer(viewer);
            var stream=viewer.stream;
            if(stream!=null){
                if(!stream.channel.isActive()){stream.close();viewer.error="disconnected";viewer.pcm.reset();}
                Audio sound;
                while((sound=stream.received.peek())!=null&&sound.due<=now){
                    stream.received.poll();
                    if(now-sound.due<400)viewer.pcm.appendStereo(ByteBuffer.wrap(sound.data).getInt(),sound.time,Arrays.copyOfRange(sound.data,4,sound.data.length));
                }

            }
            DesktopAudio.update(viewer.id,viewer.computerPos,viewer.displayPos,viewer.displayId,viewer.pcm);
            if(viewer.texture!=null&&now-viewer.updated>3000){
                viewer.texture.close();viewer.texture=null;viewer.error="waiting";
            }
            if(stream!=null&&!stream.closed.get()&&viewer.texture==null&&now-viewer.connectedAt>6000)
                viewer.error="timeout";
        }
    }
    @SubscribeEvent public static void render(RenderFrameEvent.Post event){long now=clock();for(var viewer:viewers.values()){var stream=viewer.stream;if(stream==null)continue;Image image=null,next;while((next=stream.images.peek())!=null&&next.due<=now){stream.images.poll();image=next;}if(image!=null){if(viewer.texture==null)viewer.texture=new StreamTexture();viewer.texture.upload(image.frame);viewer.updated=now;viewer.error="live";}}}
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){clear();}
    @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload event){if(event.getLevel()==Minecraft.getInstance().level)clear();}
    public static void clear(){stop();for(var viewer:viewers.values())viewer.close();viewers.clear();world=null;}

    private record Raw(DesktopFrameCodec.Frame frame,long time){}
    private record Image(DesktopFrameCodec.Frame frame,long due){}
    private record Audio(byte[] data,long time,long due){}
    private static final class Viewer {
        final UUID id;final VideoPcm pcm=new VideoPcm();BlockPos computerPos,displayPos;UUID displayId;
        long request,updated,connectedAt;String error="connecting";Stream stream;StreamTexture texture;
        Viewer(UUID id){this.id=id;}
        void close(){if(stream!=null)stream.close();if(texture!=null)texture.close();pcm.reset();DesktopAudio.close(id);}
    }
    private static final class Stream implements AutoCloseable {
        final UUID id,token;final Channel channel;final boolean publishing;
        final AtomicBoolean closed=new AtomicBoolean(),working=new AtomicBoolean();
        final AtomicReference<Raw> raw=new AtomicReference<>();
        final AtomicReference<RelayPacket> incomingImage=new AtomicReference<>();
        final ArrayBlockingQueue<RelayPacket> audio=new ArrayBlockingQueue<>(16),incomingAudio=new ArrayBlockingQueue<>(24);
        final ArrayBlockingQueue<Audio> received=new ArrayBlockingQueue<>(24);
        final ArrayBlockingQueue<Image> images=new ArrayBlockingQueue<>(8);
        DesktopFrameCodec.Encoder encoder;int encodedWidth,encodedHeight;boolean hasBase;long baseRemote,baseLocal;
        Stream(UUID id,UUID token,Channel channel,boolean publishing){
            this.id=id;this.token=token;this.channel=channel;this.publishing=publishing;
            RawMediaTransport.bind(channel,id,token,!publishing,this::receive);
        }
        void receive(RelayPacket packet){
            if(closed.get()||publishing)return;
            if(packet.kind()==RelayPacket.IMAGE)incomingImage.set(packet);
            else if(!incomingAudio.offer(packet)){incomingAudio.poll();incomingAudio.offer(packet);}
            schedule();
        }
        void schedule(){if(!closed.get()&&working.compareAndSet(false,true))IO.execute(this::drain);}
        void drain(){
            try{
                while(!closed.get()){
                    if(publishing){
                        var sound=audio.poll();if(sound!=null){RawMediaTransport.send(channel,token,sound);continue;}
                        var frame=raw.getAndSet(null);if(frame==null)break;
                        if(encoder==null||encodedWidth!=frame.frame.width()||encodedHeight!=frame.frame.height()){if(encoder!=null)encoder.close();encodedWidth=frame.frame.width();encodedHeight=frame.frame.height();encoder=new DesktopFrameCodec.Encoder(encodedWidth,encodedHeight);}
                        var packet=new RelayPacket(RelayPacket.IMAGE,frame.time,encoder.encode(frame.frame.rgb(),MediaTransportConfig.value(MediaTransportConfig.QUALITY)/100f));
                        if(!closed.get()&&RawMediaTransport.send(channel,token,packet)&&publisher==this){broadcastStatus="live";problem="";}
                    }else{
                        var packet=incomingAudio.poll();if(packet==null)packet=incomingImage.getAndSet(null);if(packet==null)break;
                        if(!hasBase||Math.abs(clock()-localTime(packet.time()))>1500){images.clear();received.clear();hasBase=true;baseRemote=packet.time();baseLocal=clock()+160;}
                        long due=localTime(packet.time());
                        if(packet.kind()==RelayPacket.IMAGE){var image=new Image(DesktopFrameCodec.decodeFrame(packet.data()),due);if(!closed.get()&&!images.offer(image)){images.poll();images.offer(image);}}
                        else{var sound=new Audio(packet.data(),packet.time(),due);if(!closed.get()&&!received.offer(sound)){received.poll();received.offer(sound);}}
                    }
                }
            }catch(Exception error){
                if(publishing&&publisher==this){broadcastStatus="disconnected";problem="disconnected";}
                com.mojang.logging.LogUtils.getLogger().warn("CustomMusic media codec failed ({})",error.getClass().getSimpleName());
            }finally{
                if(closed.get()&&encoder!=null){encoder.close();encoder=null;}working.set(false);
                if(!closed.get()&&(publishing?raw.get()!=null||!audio.isEmpty():incomingImage.get()!=null||!incomingAudio.isEmpty()))schedule();
            }
        }
        long localTime(long time){return baseLocal+time-baseRemote;}
        public void close(){
            if(closed.compareAndSet(false,true)){RawMediaTransport.revoke(channel,token);raw.set(null);incomingImage.set(null);audio.clear();incomingAudio.clear();images.clear();received.clear();if(working.compareAndSet(false,true)){if(encoder!=null){encoder.close();encoder=null;}working.set(false);}}
        }
    }
}
