package ru.custommusic.client;

import ru.custommusic.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

/** Leased watches and clock correction, isolated by device UUID. No frames are sent to the server. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class SharedVideoClient {
 public static final int MAX_SESSIONS=8;
 private static final class Watch {final BlockPos pos;long seen,request,received,rtt,unavailable;UUID reportedSession;float volume=.8f;SharedVideoNetwork.State state;Watch(BlockPos p){pos=p.immutable();}}
 private static final Map<UUID,Watch> WATCHES=new HashMap<>();
 public static void observe(DisplayEntity e){var mc=Minecraft.getInstance();if(mc.player==null||!e.enabled||!e.canView(mc.player))return;var w=WATCHES.get(e.id);if(w==null){if(WATCHES.size()>=MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))return;w=new Watch(e.getBlockPos());WATCHES.put(e.id,w);}w.seen=SharedPlayback.now();}
 public static boolean sourceAvailable(DisplayEntity e){
  // The server checks computer power, route and ACL before returning a video lease.
  // A different player's client does not necessarily have the computer chunk loaded.
  return e.enabled&&(DisplayType.of(e.getBlockState())==DisplayType.CHANNELS&&e.hasSharedVideo()||e.computerId!=null&&e.computer!=null&&e.route.equals("connected"));
 }
 public static VideoSessions.Session forDisplay(DisplayEntity e){observe(e);var s=VideoSessions.session(e.id);return s!=null&&s.shared?s:null;}
 public static SharedVideoNetwork.State state(UUID id){var w=WATCHES.get(id);return w==null?null:w.state;}
 public static boolean stale(UUID id){var w=WATCHES.get(id);return w==null||SharedPlayback.now()-w.received>6000||w.state==null||(w.state.error().equals("signal")||w.state.error().equals("library"));}
 public static long position(UUID id){var w=WATCHES.get(id);if(w==null||w.state==null)return 0;return w.state.position()+(w.state.mode()==SharedPlayback.PLAYING?Math.max(0,SharedPlayback.now()-w.received)+w.rtt/2:0);}
 public static void volume(UUID id,float value){var w=WATCHES.get(id);if(w!=null)w.volume=Math.clamp(value,0,1);}
 public static float volume(UUID id){var w=WATCHES.get(id);return w==null?.8f:w.volume;}
 public static void receive(SharedVideoNetwork.State s){var mc=Minecraft.getInstance();if(mc.level==null||!s.dimension().equals(mc.level.dimension().location().toString()))return;var w=WATCHES.get(s.device());if(w==null||!w.pos.equals(s.pos())||!mc.level.hasChunkAt(s.pos())||!(mc.level.getBlockEntity(s.pos()) instanceof DisplayEntity d)||!d.id.equals(s.device())||!d.canView(mc.player))return;if(w.state!=null&&s.revision()<w.state.revision())return;long now=SharedPlayback.now();if(s.nonce()>0){long rtt=now-s.nonce();if(rtt>=0&&rtt<=4000)w.rtt=w.rtt==0?rtt:(w.rtt*3+rtt)/4;}var previous=w.state;w.state=s;w.received=now;
  var media=VideoSessions.session(s.device());if(media!=null&&media.shared){if(previous!=null&&!previous.session().equals(s.session()))VideoSessions.close(media);else if(s.mode()!=SharedPlayback.PLAYING){media.browser.runLocalVideoScript("document.querySelector('video')?.pause()");media.pcm.reset();VideoAudio.close(media);}}
  if(!s.error().isEmpty()||s.url().isEmpty()||s.mode()==SharedPlayback.STOPPED){
   var old=VideoSessions.session(s.device());if(old!=null&&old.shared)VideoSessions.close(old);
  }}
 public static void command(DisplayEntity e,int action,String url,long position){observe(e);var w=WATCHES.get(e.id);if(w==null||w.state==null)return;var s=w.state;SharedVideoNetwork.send(new SharedVideoNetwork.Request(e.getBlockPos(),e.id,s.session(),s.revision(),action,url,position,SharedPlayback.now()));}
 public static void update(VideoSessions.Session session){var w=WATCHES.get(session.id);if(w==null||w.state==null)return;var mc=Minecraft.getInstance();double distance=mc.player.position().distanceTo(session.pos.getCenter());double gain=Math.max(0,1-distance/48);gain=gain*gain*w.volume;var s=w.state;if(session.sharedReady>=2&&session.sharedDuration>0&&!TvCountryGuide.isKnownStream(s.source())&&session.sharedMediaSession.equals(s.session().toString())&&!s.session().equals(w.reportedSession)&&mc.level.getBlockEntity(session.pos) instanceof DisplayEntity d&&d.allowed(mc.player)){w.reportedSession=s.session();SharedVideoNetwork.send(new SharedVideoNetwork.Request(w.pos,session.id,s.session(),s.revision(),SharedVideoNetwork.DURATION,Integer.toString(session.sharedTrackCount),Math.min(SharedPlayback.MAX_POSITION,(long)(session.sharedDuration*1000)),SharedPlayback.now()));}var j=new com.google.gson.JsonObject();j.addProperty("session",s.session().toString());j.addProperty("url",StorageClient.url(s.url(),session.pos));j.add("fallbacks",new com.google.gson.Gson().toJsonTree(TvCountryGuide.fallbackStreams(s.url())));j.addProperty("mode",s.mode());j.addProperty("track",s.track());j.addProperty("position",position(session.id));j.addProperty("seekRevision",s.revision());session.viewerVolume=w.volume;j.addProperty("volume",gain);j.addProperty("external",session.externalAudio);j.addProperty("loop",s.loop());j.addProperty("muted",s.muted());j.addProperty("stale",stale(session.id));session.browser.runLocalVideoScript("window.__applyShared?.("+j+")");}
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null)return;long now=SharedPlayback.now();for(var id:List.copyOf(WATCHES.keySet())){var w=WATCHES.get(id);DisplayEntity d=mc.level.hasChunkAt(w.pos)&&mc.level.getBlockEntity(w.pos) instanceof DisplayEntity v&&v.id.equals(id)?v:null;if(d==null||!d.enabled||!d.canView(mc.player)||now-w.seen>10_000){leave(id,w);continue;}if(DesktopRelayClient.textureFor(d)>0){var current=VideoSessions.session(id);if(current!=null&&current.shared)VideoSessions.close(current);continue;}if(now-w.request>=2000){w.request=now;var s=w.state;SharedVideoNetwork.send(new SharedVideoNetwork.Request(w.pos,id,s==null?new UUID(0,0):s.session(),s==null?0:s.revision(),SharedVideoNetwork.WATCH,"",0,now));}if(!sourceAvailable(d)){if(w.unavailable==0)w.unavailable=now;var current=VideoSessions.session(id);if(now-w.unavailable>6000&&current!=null&&current.shared)VideoSessions.close(current);}else w.unavailable=0;if(VideoSessions.count()<MediaLimitsConfig.value(MediaLimitsConfig.VIDEO)&&sourceAvailable(d)&&d.hasSharedVideo()&&w.state!=null&&w.state.mode()!=SharedPlayback.STOPPED&&!w.state.url().isEmpty()&&!w.state.error().equals("signal")&&(VideoSessions.session(id)==null||!VideoSessions.session(id).shared)){VideoSessions.openShared(d,640,360);}if((!d.hasSharedVideo()||w.state!=null&&(w.state.url().isEmpty()||w.state.mode()==SharedPlayback.STOPPED))&&VideoSessions.session(id)!=null&&VideoSessions.session(id).shared)VideoSessions.close(VideoSessions.session(id));}}
 private static void leave(UUID id,Watch w){WATCHES.remove(id);var s=VideoSessions.session(id);if(s!=null&&s.shared)VideoSessions.close(s);SharedVideoNetwork.send(new SharedVideoNetwork.Request(w.pos,id,new UUID(0,0),0,SharedVideoNetwork.LEAVE,"",0,0));}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){WATCHES.clear();}
}
