package ru.custommusic.client;

import ru.custommusic.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Leased watches and clock correction, isolated by client world, connection and device. No frames are sent to the server. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class SharedVideoClient {
 public static final int MAX_SESSIONS=8;
 private static final class Watch {
  final BlockPos pos;final long created;
  long seen,request,received,rtt,unavailable,lastNonce;
  UUID reportedSession;float volume=.8f;SharedVideoNetwork.State state;
  Watch(BlockPos p,long now){pos=p.immutable();created=now;}
 }
 private static final Map<UUID,Watch> WATCHES=new HashMap<>();
 private static final ClientSessionScope SCOPE=new ClientSessionScope();
 private static final MediaResumeTracker RESUME=new MediaResumeTracker();
 private static boolean ready(Minecraft mc){return SCOPE.enter(mc.player==null?null:mc.level,mc.getConnection(),SharedVideoClient::clearLocal);}
 private static void closeShared(UUID id){var s=VideoSessions.session(id);if(s!=null&&s.shared)VideoSessions.close(s);}
 private static void clearLocal(){MediaCollectionProfile.flushKnown(RESUME.close());var ids=List.copyOf(WATCHES.keySet());WATCHES.clear();ids.forEach(SharedVideoClient::closeShared);}
 private static boolean observeCurrent(DisplayEntity e){
  var mc=Minecraft.getInstance();if(!ready(mc)||e.getLevel()!=mc.level||e.isRemoved()||!e.enabled||!e.canView(mc.player))return false;
  long now=SharedPlayback.now();var w=WATCHES.get(e.id);
  if(w!=null&&!w.pos.equals(e.getBlockPos())){leave(e.id,w);w=null;}
  if(w==null){if(WATCHES.size()>=MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))return false;w=new Watch(e.getBlockPos(),now);WATCHES.put(e.id,w);}
  w.seen=now;return true;
 }
 public static void observe(DisplayEntity e){observeCurrent(e);}
 public static boolean sourceAvailable(DisplayEntity e){
  // The server checks computer power, route and ACL before returning a video lease.
  // A different player's client does not necessarily have the computer chunk loaded.
  return e.enabled&&(DisplayType.of(e.getBlockState())==DisplayType.CHANNELS&&e.hasSharedVideo()||e.computerId!=null&&e.computer!=null&&e.route.equals("connected"));
 }
 private static boolean usable(Watch w,long now){
  if(w==null||w.state==null)return false;
  var s=w.state;return SharedVideoLeasePolicy.usable(s.url(),s.mode()==SharedPlayback.PLAYING||s.mode()==SharedPlayback.PAUSED,w.received,now);
 }
 static boolean leaseUsable(UUID id){return ready(Minecraft.getInstance())&&usable(WATCHES.get(id),SharedPlayback.now());}
 public static VideoSessions.Session forDisplay(DisplayEntity e){if(!observeCurrent(e)||!leaseUsable(e.id))return null;var s=VideoSessions.session(e.id);return s!=null&&s.shared?s:null;}
 public static SharedVideoNetwork.State state(UUID id){if(!ready(Minecraft.getInstance()))return null;var w=WATCHES.get(id);return w==null?null:w.state;}
 public static boolean stale(UUID id){if(!ready(Minecraft.getInstance()))return true;var w=WATCHES.get(id);return w==null||w.state==null||SharedVideoLeasePolicy.stale(w.state.url(),w.state.error(),w.received,SharedPlayback.now());}
 public static long position(UUID id){if(!ready(Minecraft.getInstance()))return 0;var w=WATCHES.get(id);if(w==null||w.state==null)return 0;long elapsed=Math.min(SharedVideoLeasePolicy.TTL_MS,Math.max(0,SharedPlayback.now()-w.received));return w.state.position()+(w.state.mode()==SharedPlayback.PLAYING?elapsed+w.rtt/2:0);}
 /** Display-only observation, never renews or requests a watch. */
 static MediaSyncIndicator.Reading syncReading(DisplayEntity display){
  var mc=Minecraft.getInstance();
  if(!ready(mc)||display==null||display.getLevel()!=mc.level||display.isRemoved()||!display.enabled||!display.canView(mc.player)||
      !mc.level.hasChunkAt(display.getBlockPos())||mc.level.getBlockEntity(display.getBlockPos())!=display||!display.hasSharedVideo()||!sourceAvailable(display))return null;
  var w=WATCHES.get(display.id);long now=SharedPlayback.now();
  if(!usable(w,now)||!w.pos.equals(display.getBlockPos()))return null;
  var local=VideoSessions.session(display.id);if(local==null||!local.shared||!local.pos.equals(w.pos))return null;
  var state=w.state;
  return MediaSyncIndicator.measure(state.session(),state.revision(),state.mode(),w.received,now,
      TvCountryGuide.isKnownStream(state.source()),local.syncSample);
 }
 public static void volume(UUID id,float value){if(!ready(Minecraft.getInstance()))return;var w=WATCHES.get(id);if(w!=null)w.volume=Math.clamp(value,0,1);}
 public static float volume(UUID id){if(!ready(Minecraft.getInstance()))return .8f;var w=WATCHES.get(id);return w==null?.8f:w.volume;}
 public static void receive(SharedVideoNetwork.State s){
  var mc=Minecraft.getInstance();if(!ready(mc)||!s.dimension().equals(mc.level.dimension().location().toString()))return;
  var w=WATCHES.get(s.device());if(w==null||!SCOPE.accepts(mc.level,mc.getConnection(),w.pos,s.pos(),w.request!=0)||!mc.level.hasChunkAt(s.pos())||!(mc.level.getBlockEntity(s.pos()) instanceof DisplayEntity d)||!d.id.equals(s.device())||!d.enabled||!d.canView(mc.player))return;
  var previous=w.state;
  if(!SharedVideoLeasePolicy.accepts(previous!=null,previous==null?0:previous.revision(),w.created,w.lastNonce,s.nonce(),s.revision()))return;
  long now=SharedPlayback.now();if(s.nonce()!=0){w.lastNonce=s.nonce();long rtt=now-s.nonce();if(rtt>=0&&rtt<=4000)w.rtt=w.rtt==0?rtt:(w.rtt*3+rtt)/4;}w.state=s;w.received=now;
  var media=VideoSessions.session(s.device());if(media==null||!media.shared)return;
  // A rejected menu command can still carry an admitted playable URL. Do not churn that decoder.
  if(!usable(w,now)||previous!=null&&!previous.session().equals(s.session())){VideoSessions.close(media);return;}
  if(s.muted()||d.isCinemaMirror()){media.browser.runLocalVideoScript("(()=>{const v=document.querySelector('video');if(v){v.muted=true;v.volume=0}})()");media.pcm.reset();VideoAudio.close(media);}
  if(s.mode()!=SharedPlayback.PLAYING){media.browser.runLocalVideoScript("document.querySelector('video')?.pause()");media.pcm.reset();VideoAudio.close(media);}
 }
 /** A fresh state with no configured media is still eligible for source selection. */
 public static boolean canCommand(DisplayEntity e){
  if(!observeCurrent(e))return false;var w=WATCHES.get(e.id);
  return w!=null&&w.state!=null&&SharedVideoLeasePolicy.fresh(w.received,SharedPlayback.now());
 }
 public static boolean command(DisplayEntity e,int action,String url,long position){
  if(!canCommand(e))return false;var s=WATCHES.get(e.id).state;
  SharedVideoNetwork.send(new SharedVideoNetwork.Request(e.getBlockPos(),e.id,s.session(),s.revision(),action,url,position,SharedPlayback.now()));return true;
 }
 public static void update(VideoSessions.Session session){
  var mc=Minecraft.getInstance();if(!ready(mc))return;var w=WATCHES.get(session.id);if(!usable(w,SharedPlayback.now())||!w.pos.equals(session.pos)){VideoSessions.close(session);return;}
  double distance=mc.player.position().distanceTo(session.pos.getCenter());double gain=Math.max(0,1-distance/48);gain=gain*gain*w.volume*LocalPlaybackGain.roomGain(false);
  var s=w.state;boolean mirror=mc.level.getBlockEntity(session.pos) instanceof DisplayEntity display&&display.isCinemaMirror();boolean silent=mirror||s.muted();
  if(!mirror&&session.sharedReady>=2&&session.sharedDuration>0&&!TvCountryGuide.isKnownStream(s.source())&&session.sharedMediaSession.equals(s.session().toString())&&!s.session().equals(w.reportedSession)&&mc.level.getBlockEntity(session.pos) instanceof DisplayEntity d&&d.allowed(mc.player)){
   w.reportedSession=s.session();SharedVideoNetwork.send(new SharedVideoNetwork.Request(w.pos,session.id,s.session(),s.revision(),SharedVideoNetwork.DURATION,Integer.toString(session.sharedTrackCount),Math.min(SharedPlayback.MAX_POSITION,(long)(session.sharedDuration*1000)),SharedPlayback.now()));
  }
  var j=new com.google.gson.JsonObject();j.addProperty("session",s.session().toString());j.addProperty("url",StorageClient.url(s.url(),session.pos));j.add("fallbacks",new com.google.gson.Gson().toJsonTree(TvCountryGuide.fallbackStreams(s.url())));j.addProperty("mode",s.mode());j.addProperty("track",s.track());j.addProperty("position",position(session.id));j.addProperty("seekRevision",s.revision());session.viewerVolume=silent?0:w.volume;j.addProperty("volume",silent?0:gain);j.addProperty("external",!silent&&session.externalAudio);j.addProperty("loop",s.loop());j.addProperty("muted",silent);j.addProperty("stale",stale(session.id)||!(mc.level.getBlockEntity(session.pos) instanceof DisplayEntity d)||!sourceAvailable(d));session.browser.runLocalVideoScript("window.__applyShared?.("+j+")");
 }
 /** A real wired speaker is also an observer of its already-configured projector.
  * This uses the same leased WATCH as a visible screen; never selects, starts,
  * seeks or fetches a source directly. One watch per exact projector, not per speaker. */
 private static void observeAudibleProjectors(Minecraft mc){
  if(!mc.player.isAlive())return;
  var eligible=new HashMap<UUID,ProjectorEntity>();
  var ambiguous=new HashSet<UUID>();
  for(var s:MediaClientIndex.speakers()){
   var binding=DesktopAudio.route(s);
   if(binding==null||!s.equipment().emits()||!mc.level.hasChunkAt(s.getBlockPos())||mc.level.getBlockEntity(s.getBlockPos())!=s||
      s.getBlockPos().distToCenterSqr(mc.player.position())>=s.soundRange*(double)s.soundRange)continue;
   var legacy=s.sourceEntity();
   if(!SpeakerMediaClaims.mediaWins(s.prefersMediaRoute(),legacy!=null&&legacy.playing,true))continue;
   if(!mc.level.hasChunkAt(s.mediaComputer)||!(mc.level.getBlockEntity(s.mediaComputer) instanceof ProjectorEntity p)||
      p.isRemoved()||p.getLevel()!=mc.level||p.getBlockPos().asLong()!=binding.position()||!p.id.equals(binding.device())||
      !p.enabled||!p.hasSharedVideo()||p.isCinemaMirror()||!p.canView(mc.player)||!sourceAvailable(p)||
      mc.player.distanceToSqr(p.getBlockPos().getCenter())>128*128)continue;
   var previous=eligible.putIfAbsent(p.id,p);
   if(previous!=null&&previous!=p)ambiguous.add(p.id);
  }
  eligible.values().stream().filter(p->!ambiguous.contains(p.id))
    .sorted(Comparator.comparingDouble(p->mc.player.distanceToSqr(p.getBlockPos().getCenter())))
    .forEach(p->observeCurrent(p));
 }
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){
  var mc=Minecraft.getInstance();if(!ready(mc))return;long now=SharedPlayback.now();
  if(mc.player.tickCount%10==0)observeAudibleProjectors(mc);
  MediaResumeTracker.Candidate nearest=null;
  for(var id:List.copyOf(WATCHES.keySet())){
   var w=WATCHES.get(id);if(w==null)continue;
   DisplayEntity d=mc.level.hasChunkAt(w.pos)&&mc.level.getBlockEntity(w.pos) instanceof DisplayEntity v&&v.id.equals(id)?v:null;
   if(d==null||!d.enabled||!d.canView(mc.player)||now-w.seen>10_000){leave(id,w);continue;}
   if(DesktopRelayClient.textureFor(d)>0){closeShared(id);continue;}
   if(w.request==0||now-w.request>=2000){w.request=now;var s=w.state;SharedVideoNetwork.send(new SharedVideoNetwork.Request(w.pos,id,s==null?new UUID(0,0):s.session(),s==null?0:s.revision(),SharedVideoNetwork.WATCH,"",0,now));}
   if(!usable(w,now)||!d.hasSharedVideo()){w.unavailable=0;closeShared(id);continue;}
   if(!sourceAvailable(d)){if(w.unavailable==0)w.unavailable=now;if(now-w.unavailable>6000)closeShared(id);continue;}
   w.unavailable=0;
   var current=VideoSessions.session(id);
   if(VideoSessions.count()<MediaLimitsConfig.value(MediaLimitsConfig.VIDEO)&&(current==null||!current.shared))VideoSessions.openShared(d,640,360);
   if(current!=null&&current.shared&&current.pos.equals(w.pos)){
    var state=w.state;
    // Only the logical, authorized library asset; never the resolved/leased transport URL.
    var asset=ru.custommusic.media.MediaCatalog.asset(state.source());
    var candidate=MediaResumeTracker.eligible(id,asset,state.session(),state.revision(),
        state.mode()==SharedPlayback.PLAYING,state.mode()==SharedPlayback.PAUSED,state.loop(),
        position(id),w.seen,now,mc.player.distanceToSqr(w.pos.getCenter()),current.resumeSample);
    nearest=MediaResumeTracker.nearer(nearest,candidate);
   }
  }
  // Only the nearest recently observed valid decoder contributes, not arbitrary map iteration order.
  var previous=RESUME.observe(nearest==null?null:MediaCollectionProfile.current(),nearest,now);
  MediaCollectionProfile.observationEnded(previous);
 }
 private static void leave(UUID id,Watch w){
  if(!WATCHES.remove(id,w))return;closeShared(id);
  // This is only invoked for a watch in the current, live level. World teardown sends nothing to the new level.
  if(ready(Minecraft.getInstance()))SharedVideoNetwork.send(new SharedVideoNetwork.Request(w.pos,id,new UUID(0,0),0,SharedVideoNetwork.LEAVE,"",0,0));
 }
 @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){if(!(e.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel))return;SCOPE.unload(e.getLevel(),SharedVideoClient::clearLocal);}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){SCOPE.logout(SharedVideoClient::clearLocal);}
}
