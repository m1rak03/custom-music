package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.lang.reflect.*;
import com.google.gson.*;

/** Personal local sessions, separate from the lifetime of a server container/desktop window. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class VideoSessions {
 public record Frame(float u0,float v0,float u1,float v1,double aspect){public boolean valid(){return u1>u0&&v1>v0&&aspect>0;}}
 public static final class Session {
  public final UUID id;public final BlockPos pos;public final String dimension;public final BrowserScreen browser;public final VideoPcm pcm=new VideoPcm();private final java.util.concurrent.atomic.AtomicBoolean closed=new java.util.concurrent.atomic.AtomicBoolean();
  public String storageAtOpen="";public volatile boolean videoPlaying;public boolean autoStarted;public volatile boolean musicReady;public String pendingMusicUrl="",pendingMusicName="";public boolean localAudio;public UUID outputId(){return localAudio?deviceId:id;}public boolean remoteBrowser;public UUID deviceId;public String remoteUrl="";public float viewerVolume=1;public boolean externalAudio;
  public final boolean television;public final boolean shared;public volatile double sharedTime,sharedDuration;public volatile boolean sharedPaused,sharedAudioFallback;public volatile int sharedReady,sharedError,sharedTrackCount;public volatile java.util.List<String> sharedTrackNames=java.util.List.of();public volatile String sharedMediaSession="";volatile MediaSyncIndicator.Sample syncSample;volatile MediaResumeTracker.DecoderSample resumeSample;public String channelConfig="";public volatile Frame frame;private Runnable closeWindow;private int ticks;private boolean external;private Boolean localQuiet;
  Session(DisplayEntity e){this(e,false);}
  Session(DisplayEntity e,boolean shared){this.shared=shared;television=true;id=e.id;pos=e.getBlockPos();dimension=e.getLevel().dimension().location().toString();channelConfig=e.channels;browser=new BrowserScreen(null,shared?LocalVideoPage.shared():LocalVideoPage.channels(e.channels),()->{if(closeWindow!=null)closeWindow.run();},true);}
  Session(ComputerEntity c,String url){shared=false;television=false;remoteBrowser=true;deviceId=c.id;id=RemoteBrowserClient.key(c.id);pos=c.getBlockPos();dimension=c.getLevel().dimension().location().toString();remoteUrl=url;frame=new Frame(0,0,1,1,16d/9);browser=new BrowserScreen(null,url,null,true);}
  Session(DisplayEntity d,UUID computerId,String url){shared=false;television=false;remoteBrowser=true;deviceId=computerId;id=RemoteBrowserClient.key(computerId);pos=d.getBlockPos();dimension=d.getLevel().dimension().location().toString();remoteUrl=url;frame=new Frame(0,0,1,1,16d/9);browser=new BrowserScreen(null,url,null,true);}
  Session(ComputerEntity c,boolean music){storageAtOpen=c.storageSource;shared=false;television=false;localAudio=music;deviceId=c.id;id=musicKey(c.id);pos=c.getBlockPos();dimension=c.getLevel().dimension().location().toString();frame=new Frame(0,0,1,1,16d/9);browser=new BrowserScreen(null,LocalMusicPage.url(),()->{if(closeWindow!=null)closeWindow.run();},true);}
  Session(ComputerEntity c){storageAtOpen=c.storageSource;shared=false;television=false;id=c.id;pos=c.getBlockPos();dimension=c.getLevel().dimension().location().toString();browser=new BrowserScreen(null,LocalVideoPage.url(),()->{if(closeWindow!=null)closeWindow.run();},true);}
 }
 public static Session openRemote(DisplayEntity d,UUID computerId,String url){
  requireCurrent(d.getLevel());
  if(!SESSIONS.containsKey(RemoteBrowserClient.key(computerId))&&SESSIONS.size()>=MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))throw new IllegalStateException("Video limit");
  var s=new Session(d,computerId,url);var existing=SESSIONS.get(s.id);if(existing!=null)close(existing);SESSIONS.put(s.id,s);
  s.browser.init(Minecraft.getInstance(),640,360);return s;
 }
 public static Session openRemote(ComputerEntity c,String url){requireCurrent(c.getLevel());if(!SESSIONS.containsKey(RemoteBrowserClient.key(c.id))&&SESSIONS.size()>=MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))throw new IllegalStateException("Video limit");var s=new Session(c,url);var existing=SESSIONS.get(s.id);if(existing!=null)close(existing);SESSIONS.put(s.id,s);s.browser.init(Minecraft.getInstance(),640,360);return s;}
 private static final Map<UUID,Session> SESSIONS=new HashMap<>();private static final SurfaceRegistry<Object,Session> SURFACES=new SurfaceRegistry<>();private static final Set<Object> CLIENTS=Collections.newSetFromMap(new WeakHashMap<>());
 private static ru.custommusic.media.PrivateLocalAudio localFiles;
 private static final ClientSessionScope SCOPE=new ClientSessionScope();
 private static boolean ready(Minecraft mc){return SCOPE.enter(mc.player==null?null:mc.level,mc.getConnection(),VideoSessions::clearSessions);}
 private static void requireCurrent(net.minecraft.world.level.Level level){var mc=Minecraft.getInstance();if(!ready(mc)||level!=mc.level)throw new IllegalStateException("Media session belongs to a different client level");}
 public static void playMusicFile(ComputerEntity c,java.nio.file.Path file)throws java.io.IOException{var mc=Minecraft.getInstance();if(!ready(mc)||c.getLevel()!=mc.level)throw new java.io.IOException("Music player not open");var session=SESSIONS.get(musicKey(c.id));if(session==null)throw new java.io.IOException("Music player not open");if(localFiles==null)localFiles=new ru.custommusic.media.PrivateLocalAudio();session.pendingMusicUrl=localFiles.grant(session.id,file);session.pendingMusicName=file.getFileName().toString();}
 public static UUID musicKey(UUID id){return UUID.nameUUIDFromBytes(("custommusic:music:"+id).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
 public static Session openMusic(ComputerEntity c,Runnable close,int w,int h){requireCurrent(c.getLevel());if(!c.powered||!c.canView(Minecraft.getInstance().player))throw new IllegalStateException("Computer unavailable");var id=musicKey(c.id);if(!SESSIONS.containsKey(id)&&SESSIONS.size()>=MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))throw new IllegalStateException("Media limit");var s=SESSIONS.computeIfAbsent(id,k->new Session(c,true));s.closeWindow=close;s.browser.init(Minecraft.getInstance(),w,h);return s;}
 public static Session open(ComputerEntity c,Runnable close,int w,int h){requireCurrent(c.getLevel());if(!c.powered)throw new IllegalStateException("Computer is off");if(!c.canView(Minecraft.getInstance().player))throw new IllegalStateException("No viewing permission");if(!SESSIONS.containsKey(c.id)&&SESSIONS.size()>=MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))throw new IllegalStateException("Video decoder limit reached");var s=SESSIONS.computeIfAbsent(c.id,k->new Session(c));s.closeWindow=close;s.browser.init(Minecraft.getInstance(),w,h);return s;}
 public static Session openShared(DisplayEntity e,int w,int h){requireCurrent(e.getLevel());var previous=SESSIONS.get(e.id);if(previous!=null&&(!previous.shared||!previous.pos.equals(e.getBlockPos())))close(previous);if(!SESSIONS.containsKey(e.id)&&SESSIONS.size()>=MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))throw new IllegalStateException("Video decoder limit reached");var s=SESSIONS.computeIfAbsent(e.id,k->new Session(e,true));s.browser.init(Minecraft.getInstance(),w,h);return s;}
 public static boolean managed(BrowserScreen browser){return SESSIONS.values().stream().anyMatch(s->s.browser==browser);}
 public static void detach(BrowserScreen browser){browser.relinquishInputFocus();for(var s:SESSIONS.values())if(s.browser==browser)s.closeWindow=null;}
 public static Session openChannels(DisplayEntity e,Runnable close,int w,int h){requireCurrent(e.getLevel());if(!e.canView(Minecraft.getInstance().player))throw new IllegalStateException("No viewing permission");if(!SESSIONS.containsKey(e.id)&&SESSIONS.size()>=MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))throw new IllegalStateException("Video decoder limit reached");var s=SESSIONS.computeIfAbsent(e.id,k->new Session(e));s.closeWindow=close;s.browser.init(Minecraft.getInstance(),w,h);return s;}
 public static boolean mayControl(BrowserScreen b){var mc=Minecraft.getInstance();for(var s:SESSIONS.values())if(s.browser==b){if(s.remoteBrowser)return RemoteBrowserClient.control(s.deviceId);if(s.shared)return false;if(mc.level==null)return false;var e=mc.level.getBlockEntity(s.pos);return e instanceof ComputerEntity c?c.allowed(mc.player):e instanceof DisplayEntity d&&d.allowed(mc.player);}return true;}
 public static void browserMode(UUID id){if(!ready(Minecraft.getInstance()))return;var s=SESSIONS.get(id);if(s!=null){s.autoStarted=false;s.videoPlaying=false;s.browser.castScript("window.__cmCastEnabled=false");}}
 public static boolean autoVideo(UUID id){if(!ready(Minecraft.getInstance()))return false;var s=SESSIONS.get(id);return s!=null&&s.autoStarted;}
 public static int count(){return ready(Minecraft.getInstance())?SESSIONS.size():0;}
 public static Session session(UUID id){return ready(Minecraft.getInstance())?SESSIONS.get(id):null;}
 public static Session forDisplay(DisplayEntity e){var mc=Minecraft.getInstance();if(!ready(mc)||e.getLevel()!=mc.level||e.isRemoved())return null;
  // Presentation of a non-video app hides the legacy video output, but the VIDEO app itself is a video source.
  if(DesktopRelayClient.textureFor(e)>0)return null;
  if(DesktopPresentation.suppressComputerVideo(e.hasSharedVideo(),e.presentedApp))return null;if(e.hasSharedVideo()){if(!e.enabled||!e.canView(mc.player))return null;SharedVideoClient.observe(e);return SharedVideoClient.sourceAvailable(e)?SharedVideoClient.forDisplay(e):null;}if(DisplayType.of(e.getBlockState())==DisplayType.CHANNELS&&e.canView(mc.player)&&e.enabled&&SESSIONS.containsKey(e.id))return SESSIONS.get(e.id);if(mc.level==null||!e.enabled||!e.canView(mc.player)||e.computerId==null||e.computer==null||!e.route.equals("connected"))return null;
  // Remote-browser lease also works when only the display's chunk is loaded by the client.
  if(!mc.level.hasChunkAt(e.computer)||!(mc.level.getBlockEntity(e.computer) instanceof ComputerEntity c)){
   RemoteBrowserClient.observeDisplay(e);return RemoteBrowserClient.session(e.computerId);
  }
  if(!c.id.equals(e.computerId)||!c.powered)return null;
  // The computer's VIDEO application takes precedence over its shared browser.
  // Previously, selecting VIDEO returned null at the beginning of this method,
  // leaving connected projectors black even though the local player was playing a film.
  // This is a local preview only: remote viewers must use an authorized shared
  // video session instead of reading the owner's private player.
  if(DesktopPresentation.preferVideoPlayer(e.presentedApp)){
   var local=SESSIONS.get(c.id);
   return local!=null&&!local.remoteBrowser&&c.canView(mc.player)?local:null;
  }
  // A shared browser visible on an authorized public display does not require
  // permission to open the owner's separate personal computer interface.
  if(c.sharedBrowser){RemoteBrowserClient.observe(c,e);return RemoteBrowserClient.session(c.id);}
  if(!c.canView(mc.player))return null;
  return SESSIONS.get(c.id);}
 public static void surfaceCreated(Object surface,BrowserScreen browser){for(var s:SESSIONS.values())if(s.browser==browser){SURFACES.bind(surface,s);break;}}
 /** A closed Chromium tab must no longer pin its native handle or video session. */
 public static void surfaceClosed(Object surface){if(surface!=null)SURFACES.unbind(surface);}
 public static boolean providesPcm(BrowserScreen b){return SESSIONS.values().stream().anyMatch(s->s.browser==b&&!s.remoteBrowser);}
 public static int trackedSurfaces(){return SURFACES.size();}
 private static boolean valid(Session s,Minecraft mc){return mc.level!=null&&mc.player!=null&&!s.closed.get()&&s.dimension.equals(mc.level.dimension().location().toString())&&mc.level.hasChunkAt(s.pos)&&(s.television?(mc.level.getBlockEntity(s.pos) instanceof DisplayEntity d&&d.enabled&&d.canView(mc.player)&&d.id.equals(s.id)):((mc.level.getBlockEntity(s.pos) instanceof ComputerEntity c&&c.powered&&c.canView(mc.player)&&c.id.equals(s.remoteBrowser||s.localAudio?s.deviceId:s.id)&&(!s.remoteBrowser||c.sharedBrowser))
  ||(s.remoteBrowser&&mc.level.getBlockEntity(s.pos) instanceof DisplayEntity d&&d.enabled&&d.canView(mc.player)&&!d.hasSharedVideo()&&s.deviceId.equals(d.computerId)&&d.route.equals("connected"))));}
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){var mc=Minecraft.getInstance();if(!ready(mc))return;for(var s:List.copyOf(SESSIONS.values())){
  if(!valid(s,mc)||s.shared&&!SharedVideoClient.leaseUsable(s.id)){close(s);continue;}if(!s.television&&!s.remoteBrowser&&mc.level.getBlockEntity(s.pos) instanceof ComputerEntity active&&!active.storageSource.isEmpty()&&!active.storageSource.equals(s.storageAtOpen)){close(s);continue;}if(!s.television&&!s.remoteBrowser&&!s.localAudio&&s.videoPlaying&&mc.level.getBlockEntity(s.pos) instanceof ComputerEntity c){if(!s.autoStarted&&mc.player.containerMenu instanceof ComputerMenu m&&m.pos.equals(s.pos)){mc.gameMode.handleInventoryButtonClick(m.containerId,28+DesktopPresentation.VIDEO);if(!c.presenting)mc.gameMode.handleInventoryButtonClick(m.containerId,27);s.autoStarted=true;DesktopLocalCapture.startMovie(c,s.browser);}if(s.autoStarted&&c.presenting){if(!DesktopRelayClient.isPublishing(c.id))DesktopLocalCapture.toggleBroadcast(c);DesktopLocalCapture.source(c,s.browser);}}if(s.television&&!s.shared&&mc.level.getBlockEntity(s.pos) instanceof DisplayEntity d&&!d.channels.equals(s.channelConfig)){close(s);continue;}s.browser.tick();if(s.localAudio&&s.musicReady&&!s.pendingMusicUrl.isEmpty()){s.browser.runLocalVideoScript("window.__cmOpenTrack?.("+new Gson().toJson(s.pendingMusicUrl)+","+new Gson().toJson(s.pendingMusicName)+")");s.pendingMusicUrl="";s.pendingMusicName="";}if(s.remoteBrowser)continue;
  if(!s.shared){
   boolean quiet=LocalPlaybackGain.roomGain(false)==0;
   if(s.localQuiet==null||s.localQuiet!=quiet||s.ticks%10==0){
    s.localQuiet=quiet;s.browser.runLocalVideoScript("window.__cmQuiet="+quiet+";window.__cmApplyListenerRoom?.()");
   }
  }
  if(s.shared){if(++s.ticks%5==0){s.externalAudio=VideoAudio.update(s);SharedVideoClient.update(s);}continue;}if(++s.ticks%10==0){boolean speakers=VideoAudio.update(s);if(s.external!=speakers){s.external=speakers;s.pcm.reset();}s.browser.runLocalVideoScript("window.__speakerRoute="+speakers+";window.__videoGeometry?.()");}
 }}
 public static void close(Session s){
  if(s==null||!s.closed.compareAndSet(false,true))return;
  // A late callback must not stop its successor's audio or revoke its same-ID local-file lease.
  if(SESSIONS.remove(s.id,s)){VideoAudio.close(s);if(s.localAudio&&localFiles!=null)localFiles.revoke(s.id);}
  SURFACES.unbindOwner(s);s.browser.removed();s.pcm.reset();
 }
 private static void clearSessions(){for(var s:List.copyOf(SESSIONS.values()))close(s);if(localFiles!=null){localFiles.close();localFiles=null;}}
 @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){if(e.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel)SCOPE.unload(e.getLevel(),VideoSessions::clearSessions);}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){SCOPE.logout(VideoSessions::clearSessions);}
 public static synchronized void installRouter(Object mcefClient)throws ReflectiveOperationException{
  Object client=mcefClient.getClass().getMethod("getHandle").invoke(mcefClient);if(CLIENTS.contains(client))return;
  Class<?> handler=Class.forName("org.cef.handler.CefMessageRouterHandler"),config=Class.forName("org.cef.browser.CefMessageRouter$CefMessageRouterConfig"),router=Class.forName("org.cef.browser.CefMessageRouter");Map<String,Long> refs=new ConcurrentHashMap<>();
  Object proxy=Proxy.newProxyInstance(handler.getClassLoader(),new Class<?>[]{handler},(p,m,a)->{
   switch(m.getName()){
    case "setNativeRef"->{refs.put((String)a[0],(Long)a[1]);return null;}case "getNativeRef"->{return refs.getOrDefault((String)a[0],0L);}case "hashCode"->{return System.identityHashCode(p);}case "equals"->{return p==a[0];}case "toString"->{return "CustomMusic local video bridge";}
    case "onQuery"->{Session s=SURFACES.owner(a[0]);if(s==null||s.closed.get()||s.remoteBrowser)return false;String request=(String)a[3];if(request.length()>32768)return false;
     try{if(request.equals("videoPlaying")&&!s.localAudio&&!s.shared){s.videoPlaying=true;}else if(request.equals("musicReady")&&s.localAudio){s.musicReady=true;}else if(request.startsWith("frame:")){var j=JsonParser.parseString(request.substring(6)).getAsJsonObject();float x=j.get("x").getAsFloat(),y=j.get("y").getAsFloat(),w=j.get("w").getAsFloat(),h=j.get("h").getAsFloat();double ratio=j.get("ratio").getAsDouble();if(Float.isFinite(x)&&Float.isFinite(y)&&Float.isFinite(w)&&Float.isFinite(h)&&Double.isFinite(ratio)&&ratio>0&&x>=0&&y>=0&&x+w<=1.001&&y+h<=1.001)s.frame=new Frame(x,y,x+w,y+h,ratio);}
      else if(request.startsWith("shared:")&&s.shared){var j=JsonParser.parseString(request.substring(7)).getAsJsonObject();s.sharedTime=j.get("time").getAsDouble();s.sharedDuration=j.get("duration").getAsDouble();s.sharedPaused=j.get("paused").getAsBoolean();s.sharedReady=j.get("ready").getAsInt();s.sharedError=j.get("error").getAsInt();if(j.has("tracks")){var names=new java.util.ArrayList<String>();for(var entry:j.getAsJsonArray("tracks")){if(names.size()==32)break;String value=entry.getAsString();names.add(value.substring(0,Math.min(128,value.length())));}s.sharedTrackNames=java.util.List.copyOf(names);s.sharedTrackCount=names.size();}s.sharedAudioFallback=j.has("audioFallback")&&j.get("audioFallback").getAsBoolean();s.sharedMediaSession=j.has("generation")?j.get("generation").getAsString():"";s.resumeSample=new MediaResumeTracker.DecoderSample(
       j.has("generation")?j.get("generation").getAsString():"",j.has("seekRevision")?j.get("seekRevision").getAsLong():-1,
       j.get("time").getAsDouble(),j.get("duration").getAsDouble(),j.get("paused").getAsBoolean(),
       j.has("ended")&&j.get("ended").getAsBoolean(),!j.has("seeking")||j.get("seeking").getAsBoolean(),
       j.get("ready").getAsInt(),j.get("error").getAsInt(),SharedPlayback.now());
       var target=j.get("syncTarget");s.syncSample=new MediaSyncIndicator.Sample(s.resumeSample,
       target!=null&&target.isJsonPrimitive()&&target.getAsJsonPrimitive().isNumber()?target.getAsDouble():Double.NaN);}
      else if(request.startsWith("pcm2:")){String[] parts=request.split(":",4);byte[] pcm=Base64.getDecoder().decode(parts[3]);int rate=Integer.parseInt(parts[1]);s.pcm.appendStereo(rate,Long.parseLong(parts[2]),pcm);if(DesktopLocalCapture.owns(s.browser))DesktopRelayClient.audio(rate,pcm);}
      else if(request.startsWith("pcm:")){String[] parts=request.split(":",3);s.pcm.append(Integer.parseInt(parts[1]),Base64.getDecoder().decode(parts[2]));}else if(request.equals("reset")){s.pcm.reset();Minecraft.getInstance().execute(()->{if(!s.closed.get()&&SESSIONS.get(s.id)==s)VideoAudio.close(s);});}else return false;
      Class.forName("org.cef.callback.CefQueryCallback").getMethod("success",String.class).invoke(a[5],"");
     }catch(Exception ignored){Class.forName("org.cef.callback.CefQueryCallback").getMethod("failure",int.class,String.class).invoke(a[5],400,"Invalid local media packet");}return true;
    }default->{return null;}
   }
  });
  Object cfg=config.getConstructor(String.class,String.class).newInstance("customMusicVideoQuery","customMusicVideoCancel");Object instance=router.getMethod("create",config,handler).invoke(null,cfg,proxy);client.getClass().getMethod("addMessageRouter",router).invoke(client,instance);CLIENTS.add(client); // Register only after successful setup.
 }
}
