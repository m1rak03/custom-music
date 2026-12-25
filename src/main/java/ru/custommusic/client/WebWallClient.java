package ru.custommusic.client;
import ru.custommusic.*;import ru.custommusic.desktop.*;import net.minecraft.client.Minecraft;import net.minecraft.client.renderer.texture.DynamicTexture;import net.minecraft.core.BlockPos;import net.neoforged.api.distmarker.Dist;import net.neoforged.bus.api.SubscribeEvent;import net.neoforged.fml.common.EventBusSubscriber;import net.neoforged.neoforge.client.event.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;import java.nio.ByteBuffer;
/** One guest CEF per hosted wall, one texture per viewed wall. All viewers see the host's pixels. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class WebWallClient {
 private static final Map<UUID,Wall> WALLS=new ConcurrentHashMap<>();private static final java.util.Set<WebDisplayEntity> LOADED=java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());public static void loaded(WebDisplayEntity e){LOADED.add(e);}public static java.util.List<WebDisplayEntity> loadedWalls(){var mc=Minecraft.getInstance();if(!ready(mc))return List.of();return LOADED.stream().filter(e->e.getLevel()==mc.level&&!e.isRemoved()&&e.controller()).sorted(java.util.Comparator.comparingLong(e->e.anchor.asLong())).toList();}private static final ExecutorService IO=Executors.newFixedThreadPool(4,r->{var t=new Thread(r,"CustomMusic web wall codec");t.setDaemon(true);return t;});
 private static final ClientSessionScope SCOPE=new ClientSessionScope();
 private static boolean ready(Minecraft mc){return SCOPE.enter(mc.player==null?null:mc.level,mc.getConnection(),WebWallClient::clearLocal);}
 private static long now(){return System.currentTimeMillis();}private static io.netty.channel.Channel channel(){var c=Minecraft.getInstance().getConnection();return c==null?null:c.getConnection().channel();}
 private static final class Wall{final UUID id;final BlockPos pos;long seen,controlSeen,requested,reportAt,leaseAt;boolean control;String error="";volatile BrowserScreen browser;volatile Stream stream;StreamTexture texture;int width,height,receivedWidth,receivedHeight,browserLimitWidth,browserLimitHeight;long framesUploaded;final Set<Integer> keys=new HashSet<>(),buttons=new HashSet<>();final VideoPcm pcm=new VideoPcm();Wall(UUID id,BlockPos pos){this.id=id;this.pos=pos.immutable();}void release(){if(browser!=null){for(int key:keys)browser.wallInput(5,0,0,key,0,0,"");for(int b:buttons)browser.wallInput(2,0,0,b,0,0,"");keys.clear();buttons.clear();browser.relinquishInputFocus();}}void clearTexture(){if(texture!=null)texture.close();texture=null;receivedWidth=receivedHeight=0;}void close(){release();if(browser!=null)browser.removed();if(stream!=null)stream.close();clearTexture();DesktopAudio.close(id);pcm.reset();}}
 private record Raw(DesktopFrameCodec.Frame frame,long time,long capturedAt,WebWallQualityController.Decision decision){}
 private record Image(DesktopFrameCodec.Frame frame,long due){}
 private record Audio(RelayPacket packet,long due){}
 private static final class Stream {
  final UUID id,token;final boolean hosting;final io.netty.channel.Channel channel;
  final AtomicBoolean closed=new AtomicBoolean(),working=new AtomicBoolean();
  final AtomicReference<Raw> outgoing=new AtomicReference<>();final AtomicReference<RelayPacket> incoming=new AtomicReference<>();
  final ArrayBlockingQueue<RelayPacket> audio=new ArrayBlockingQueue<>(16);final ArrayBlockingQueue<Audio> receivedAudio=new ArrayBlockingQueue<>(24);final ArrayBlockingQueue<Image> images=new ArrayBlockingQueue<>(10);
  final WebWallQualityController quality=new WebWallQualityController();
  private DesktopFrameCodec.Encoder encoder;private int encodedWidth,encodedHeight;private long baseRemote,baseLocal;private boolean hasBase;
  Stream(UUID id,UUID token,boolean host){this.id=id;this.token=token;hosting=host;channel=WebWallClient.channel();RawMediaTransport.bind(channel,id,token,!host,p->{if(closed.get())return;if(p.kind()==RelayPacket.IMAGE){incoming.set(p);schedule();}else{var sound=new Audio(p,due(p.time()));if(!receivedAudio.offer(sound)){receivedAudio.poll();receivedAudio.offer(sound);}}});}
  synchronized long due(long remote){long local=now();if(!hasBase||Math.abs(local-(baseLocal+remote-baseRemote))>1500){baseRemote=remote;baseLocal=local+140;hasBase=true;}return baseLocal+remote-baseRemote;}
  void schedule(){if(!closed.get()&&working.compareAndSet(false,true))IO.execute(()->{
   try{if(closed.get())return;if(hosting){for(int i=0;i<8;i++){var sound=audio.poll();if(sound==null)break;RawMediaTransport.send(channel,token,sound);}var raw=outgoing.getAndSet(null);if(raw!=null&&!closed.get()&&quality.current(raw.decision()))encode(raw);}
    else{var packet=incoming.getAndSet(null);if(packet!=null){var frame=new Image(DesktopFrameCodec.decodeFrame(packet.data()),due(packet.time()));if(!closed.get()&&!images.offer(frame)){images.poll();images.offer(frame);}}}
   }catch(Exception e){com.mojang.logging.LogUtils.getLogger().debug("Wall codec retry",e);}
   finally{
    // Encoder lifetime remains exclusive to the codec worker or an idle closer.
    try{if(closed.get())closeEncoder();}finally{working.set(false);}
    if(closed.get())disposeIdleEncoder();else if(outgoing.get()!=null||incoming.get()!=null||!audio.isEmpty())schedule();
   }
  });}
  /** Existing local Netty outbound buffer state, not measured network speed. */
  boolean locallyWritable(){return channel!=null&&channel.isActive()&&channel.isWritable();}
  private void encode(Raw raw){
   long began=System.nanoTime();
   try{
    var frame=raw.frame();
    if(encoder==null||encodedWidth!=frame.width()||encodedHeight!=frame.height()){closeEncoder();encoder=new DesktopFrameCodec.Encoder(frame.width(),frame.height());encodedWidth=frame.width();encodedHeight=frame.height();}
    var bytes=encoder.encode(frame.rgb(),raw.decision().profile().quality()/100f);long finished=System.nanoTime();
    boolean posted=quality.post(raw.decision(),this::locallyWritable,()->!closed.get()&&RawMediaTransport.send(channel,token,new RelayPacket(RelayPacket.IMAGE,raw.time(),bytes)));
    quality.completed(raw.decision(),raw.capturedAt(),finished,finished-began,bytes.length,posted);
   }catch(Exception e){long finished=System.nanoTime();quality.encodeFailed(raw.decision(),raw.capturedAt(),finished,finished-began);com.mojang.logging.LogUtils.getLogger().debug("Wall codec retry",e);}
  }
  private void closeEncoder(){var old=encoder;encoder=null;if(old!=null)old.close();}
  private void disposeIdleEncoder(){if(working.compareAndSet(false,true)){try{closeEncoder();}finally{working.set(false);}}}
  void close(){if(closed.compareAndSet(false,true)){quality.close();RawMediaTransport.revoke(channel,token);outgoing.set(null);incoming.set(null);audio.clear();receivedAudio.clear();images.clear();disposeIdleEncoder();}}
 }
 private static boolean currentWall(Minecraft mc,Wall wall){return mc.level.hasChunkAt(wall.pos)&&mc.level.getBlockEntity(wall.pos) instanceof WebDisplayEntity e&&!e.isRemoved()&&e.controller()&&e.surface.equals(wall.id);}
 public static void observe(WebDisplayEntity e,boolean control){
  var mc=Minecraft.getInstance();if(!ready(mc)||e.getLevel()!=mc.level||e.isRemoved()||!mc.player.isAlive()||ru.custommusic.network.WebDisplayNetworks.distance(e,mc.player.position())>128*128||!e.valid||!mc.level.hasChunkAt(e.anchor)||!(mc.level.getBlockEntity(e.anchor) instanceof WebDisplayEntity anchor)||!anchor.controller()||!anchor.surface.equals(e.surface))return;
  var wall=WALLS.get(e.surface);
  // Server-side anchor changes invalidate the old peer token. Do not keep its texture, browser or input state.
  if(wall!=null&&!wall.pos.equals(e.anchor)){if(WALLS.remove(e.surface,wall))wall.close();wall=null;}
  if(wall==null){if(WALLS.size()>=4)return;wall=new Wall(e.surface,e.anchor);WALLS.put(e.surface,wall);}
  wall.seen=now();if(control){if(now()-wall.controlSeen>500)wall.requested=0;wall.controlSeen=now();}
 }
 public static BrowserScreen browser(UUID id){if(!ready(Minecraft.getInstance()))return null;var w=WALLS.get(id);return w==null?null:w.browser;}public static boolean controls(UUID id){if(!ready(Minecraft.getInstance()))return false;var w=WALLS.get(id);return w!=null&&w.control;}public static String error(UUID id){if(!ready(Minecraft.getInstance()))return "connecting";var w=WALLS.get(id);return w==null?"connecting":w.error;}
 public static int texture(UUID id){var mc=Minecraft.getInstance();if(!ready(mc))return 0;var w=WALLS.get(id);if(w==null||!currentWall(mc,w)||w.stream==null||w.stream.closed.get()||w.leaseAt==0||now()-w.leaseAt>7000)return 0;return w.browser!=null?w.browser.browserTextureId():w.texture==null?0:w.texture.getId();}
 private static Stream qualityHost(UUID id){
  var mc=Minecraft.getInstance();if(id==null||!ready(mc))return null;
  var w=WALLS.get(id);if(w==null||!currentWall(mc,w)||w.browser==null||w.leaseAt==0||now()-w.leaseAt>7000)return null;
  var stream=w.stream;return stream!=null&&stream.hosting&&!stream.closed.get()&&RawMediaTransport.available(stream.channel)?stream:null;
 }
 /** Only the actual local hosting lease exposes quality settings, never a receiver. */
 public static boolean canAdjustQuality(UUID id){return qualityHost(id)!=null;}
 public static HostTrafficMeter.Window localTraffic(UUID id){var stream=qualityHost(id);return stream==null?null:stream.quality.localTraffic(System.nanoTime());}
 public static AdaptiveQualityPolicy.Profile effectiveQuality(UUID id){var stream=qualityHost(id);return stream==null?null:stream.quality.effective();}
 public static boolean owns(BrowserScreen b){return WALLS.values().stream().anyMatch(w->w.browser==b&&w.stream!=null&&w.stream.hosting);}
 public static void audio(BrowserScreen b,int rate,byte[] pcm){var mc=Minecraft.getInstance();mc.execute(()->{if(!ready(mc))return;for(var w:WALLS.values())if(w.browser==b&&w.stream!=null&&w.stream.hosting&&pcm.length<=16384&&rate>=8000&&rate<=96000){w.pcm.appendStereo(rate,-1,pcm);byte[] data=new byte[pcm.length+4];ByteBuffer.wrap(data).putInt(rate).put(pcm);var packet=new RelayPacket(RelayPacket.AUDIO,now(),data);if(!w.stream.audio.offer(packet)){w.stream.audio.poll();w.stream.audio.offer(packet);}w.stream.schedule();}});}
 public static void lease(WebWallNetwork.Lease lease){var mc=Minecraft.getInstance();if(!ready(mc))return;var w=WALLS.get(lease.surface());if(w==null||!SCOPE.accepts(mc.level,mc.getConnection(),w.pos,lease.pos(),w.requested!=0)||!currentWall(mc,w))return;w.leaseAt=now();w.control=lease.control();w.error=lease.error();if(lease.token().equals(WebWallNetwork.ZERO)){w.release();if(w.stream!=null)w.stream.close();w.stream=null;if(w.browser!=null)w.browser.removed();w.browser=null;w.clearTexture();w.pcm.reset();DesktopAudio.close(w.id);return;}if(w.stream!=null&&w.stream.token.equals(lease.token()))return;w.release();w.pcm.reset();DesktopAudio.close(w.id);if(w.stream!=null)w.stream.close();w.clearTexture();if(!lease.hosting()&&w.browser!=null){w.browser.removed();w.browser=null;}w.stream=new Stream(w.id,lease.token(),lease.hosting());}
 public static void input(WebWallNetwork.Input input){var mc=Minecraft.getInstance();if(!ready(mc))return;var w=WALLS.get(input.surface());if(w==null||!currentWall(mc,w)||w.browser==null||w.stream==null||!w.stream.hosting)return;if(input.action()==WebWallNetwork.RELEASE){w.release();return;}if(input.action()==WebWallNetwork.INPUT){if(input.kind()==4)w.keys.add(input.key());if(input.kind()==5)w.keys.remove(input.key());if(input.kind()==1)w.buttons.add(input.key());if(input.kind()==2)w.buttons.remove(input.key());w.browser.wallInput(input.kind(),input.x(),input.y(),input.key(),input.scan(),input.mods(),input.text());}else w.browser.wallNavigation(input.action(),input.action()==WebWallNetwork.HOME?WebDisplayEntity.HOME:input.text());}
 public static void command(WebDisplayEntity e,int action,int kind,double x,double y,int key,int scan,int mods,String text){var mc=Minecraft.getInstance();if(!ready(mc)||e.getLevel()!=mc.level||e.isRemoved())return;WebWallNetwork.send(new WebWallNetwork.Request(e.anchor,e.surface,action,kind,x,y,key,scan,mods,text));}
 public static void release(WebDisplayEntity e){var mc=Minecraft.getInstance();if(!ready(mc)||e.getLevel()!=mc.level||e.isRemoved())return;var w=WALLS.get(e.surface);if(w!=null){w.controlSeen=0;w.control=false;}if(Minecraft.getInstance().getConnection()!=null)command(e,WebWallNetwork.RELEASE,0,0,0,0,0,0,"");}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){var mc=Minecraft.getInstance();if(!ready(mc))return;for(var speaker:MediaClientIndex.speakers())if(speaker.enabled&&speaker.mediaComputerId!=null&&speaker.mediaComputer!=null&&mc.player.distanceToSqr(speaker.getBlockPos().getCenter())<=speaker.soundRange*(double)speaker.soundRange&&mc.level.hasChunkAt(speaker.mediaComputer)&&mc.level.getBlockEntity(speaker.mediaComputer) instanceof WebDisplayEntity wall)observe(wall,false);for(var id:List.copyOf(WALLS.keySet())){var w=WALLS.get(id);if(w==null)continue;if(now()-w.seen>5000||!mc.level.hasChunkAt(w.pos)||!(mc.level.getBlockEntity(w.pos) instanceof WebDisplayEntity e)||!e.controller()||!e.surface.equals(id)||ru.custommusic.network.WebDisplayNetworks.distance(e,mc.player.position())>128*128||w.leaseAt>0&&now()-w.leaseAt>7000){if(WALLS.remove(id,w))w.close();continue;}if(now()-w.requested>1800){w.requested=now();command(e,now()-w.controlSeen<500?WebWallNetwork.TAKE_CONTROL:WebWallNetwork.WATCH,w.browser==null&&BrowserScreen.surfaceCount()>=MediaLimitsConfig.value(MediaLimitsConfig.BROWSERS)?1:0,0,0,0,0,0,"");}var stream=w.stream;if(stream==null)continue;if(stream.hosting){if(w.browser==null){if(BrowserScreen.surfaceCount()>=MediaLimitsConfig.value(MediaLimitsConfig.BROWSERS)){w.error="limit";continue;}String initial=e.url;if(Boolean.getBoolean("custommusic.oneJarSmoke")&&System.getProperty("custommusic.wallFixture")!=null)initial=System.getProperty("custommusic.wallFixture");w.browser=new BrowserScreen(null,initial,null,true).guest();w.width=e.width;w.height=e.height;w.browserLimitWidth=MediaLimitsConfig.value(MediaLimitsConfig.WIDTH);w.browserLimitHeight=MediaLimitsConfig.value(MediaLimitsConfig.HEIGHT);w.browser.init(mc,e.width*256,e.height*256);w.browser.castScript("window.__cmWallSpatial=true");}int browserWidth=MediaLimitsConfig.value(MediaLimitsConfig.WIDTH),browserHeight=MediaLimitsConfig.value(MediaLimitsConfig.HEIGHT);if(w.width!=e.width||w.height!=e.height||w.browserLimitWidth!=browserWidth||w.browserLimitHeight!=browserHeight){w.width=e.width;w.height=e.height;w.browserLimitWidth=browserWidth;w.browserLimitHeight=browserHeight;w.browser.init(mc,e.width*256,e.height*256);}w.browser.tick();if(!w.browser.failureText().isBlank())w.error="browser";if(now()-w.reportAt>1500){w.reportAt=now();w.browser.captureSharedAudio();String url=w.browser.browserUrl();if(!w.browser.isBrowserLoading()&&WebWallNetwork.validUrl(url)&&!url.equals(e.url))command(e,WebWallNetwork.REPORT_URL,0,0,0,0,0,0,url);}}
 else{Audio sound;while((sound=stream.receivedAudio.peek())!=null&&sound.due()<=now()){stream.receivedAudio.poll();if(now()-sound.due()<400&&sound.packet().data().length>=8)w.pcm.appendStereo(ByteBuffer.wrap(sound.packet().data()).getInt(),-1,Arrays.copyOfRange(sound.packet().data(),4,sound.packet().data().length));}}DesktopAudio.wall(w.id,e.anchor,w.pcm);}}
 public static int audioPeak(UUID id){var w=WALLS.get(id);return w==null?0:w.pcm.peak();}
 public static int receivedWidth(UUID id){var w=WALLS.get(id);return w==null?0:w.receivedWidth;}public static int receivedHeight(UUID id){var w=WALLS.get(id);return w==null?0:w.receivedHeight;}
 public static long uploadedFrames(UUID id){var w=WALLS.get(id);return w==null?0:w.framesUploaded;}
 public static long audioPackets(UUID id){var w=WALLS.get(id);return w==null?0:w.pcm.packets;}
 @SubscribeEvent public static void render(RenderFrameEvent.Post event){
  if(!ready(Minecraft.getInstance()))return;
  int activeWalls=(int)WALLS.values().stream().filter(w->{var stream=w.stream;return stream!=null&&stream.hosting&&!stream.closed.get();}).count();
  long sharedBudget=WebWallQualityController.videoBudget(MediaTransportConfig.bandwidth(),activeWalls);
  for(var w:WALLS.values()){var stream=w.stream;if(stream==null||stream.closed.get())continue;
   if(stream.hosting){
    if(w.browser==null||!w.browser.hasBrowser())continue;
    var ceiling=MediaTransportConfig.profile();boolean automatic=MediaTransportConfig.autoQuality();
    // Auto output may not exceed the existing client texture ceilings; manual
    // output remains exactly the explicitly configured legacy profile.
    if(automatic)ceiling=new AdaptiveQualityPolicy.Profile(Math.min(ceiling.width(),MediaLimitsConfig.value(MediaLimitsConfig.WIDTH)),Math.min(ceiling.height(),MediaLimitsConfig.value(MediaLimitsConfig.HEIGHT)),ceiling.fps(),ceiling.quality());
    long capturedAt=System.nanoTime();
    var ticket=stream.quality.capture(ceiling,automatic,capturedAt,sharedBudget,stream.outgoing.get()!=null,!automatic||stream.locallyWritable());if(ticket==null)continue;
    try{
     var profile=ticket.profile();var frame=BrowserSurfaceCapture.capture(w.browser,profile.width(),profile.height());
     if(frame!=null&&!stream.closed.get()&&stream.quality.captured(ticket)){
      var raw=new Raw(frame,now(),capturedAt,ticket);stream.outgoing.set(raw);if(stream.closed.get())stream.outgoing.compareAndSet(raw,null);else stream.schedule();
     }
    }catch(RuntimeException ex){stream.quality.captureFailed(ticket);w.error="capture";}
   }
   else{Image image=null,next;long now=now();while((next=stream.images.peek())!=null&&next.due()<=now){stream.images.poll();image=next;}if(image!=null){var frame=image.frame();w.receivedWidth=frame.width();w.receivedHeight=frame.height();if(w.texture==null)w.texture=new StreamTexture();w.texture.upload(frame);w.framesUploaded++;}}
  }
 }
 private static void clearLocal(){var old=List.copyOf(WALLS.values());WALLS.clear();old.forEach(Wall::close);}
 @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){if(!(e.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel))return;SCOPE.unload(e.getLevel(),WebWallClient::clearLocal);LOADED.removeIf(w->w.getLevel()==e.getLevel());}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){SCOPE.logout(WebWallClient::clearLocal);LOADED.clear();}
}
