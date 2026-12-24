package ru.custommusic.client;

import ru.custommusic.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;

/** One mirror/texture per computer, scoped to the current client level and connection. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class RemoteBrowserClient {
 private static final class Watch {RemoteBrowserNetwork.Watch request;RemoteBrowserNetwork.State state;long seen,sent,received;Watch(RemoteBrowserNetwork.Watch w){request=w;}}
 private static final Map<UUID,Watch> WATCHES=new HashMap<>();
 private static final ClientSessionScope SCOPE=new ClientSessionScope();
 private static boolean ready(Minecraft mc){return SCOPE.enter(mc.player==null?null:mc.level,mc.getConnection(),RemoteBrowserClient::clearLocal);}
 public static UUID key(UUID computer){return UUID.nameUUIDFromBytes(("custommusic:guest-browser:"+computer).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
 private static VideoSessions.Session localSession(UUID computer){return VideoSessions.session(key(computer));}
 private static void closeRemote(UUID id){var s=localSession(id);if(s!=null&&s.remoteBrowser)VideoSessions.close(s);}
 private static void clearLocal(){var ids=List.copyOf(WATCHES.keySet());WATCHES.clear();ids.forEach(RemoteBrowserClient::closeRemote);}
 private static void observeRequest(RemoteBrowserNetwork.Watch request){
  var id=request.id();var w=WATCHES.get(id);
  if(w!=null&&!w.request.computer().equals(request.computer())){leave(id,w);w=null;}
  if(w==null){if(WATCHES.size()>=Math.min(4,MediaLimitsConfig.value(MediaLimitsConfig.VIDEO)))return;w=new Watch(request);WATCHES.put(id,w);}
  // Several displays of one computer can change the observing route without duplicating its mirror.
  w.request=request;w.seen=SharedPlayback.now();
 }
 public static void observe(ComputerEntity c,DisplayEntity d){
  var mc=Minecraft.getInstance();if(!ready(mc)||c.getLevel()!=mc.level||c.isRemoved()||!c.powered||!c.sharedBrowser)return;
  boolean menu=mc.player.containerMenu instanceof ComputerMenu m&&m.computer()==c&&m.stillValid(mc.player)&&c.canView(mc.player);
  if(!menu&&(d==null||d.getLevel()!=mc.level||d.isRemoved()||!d.enabled||!d.canView(mc.player)||d.hasSharedVideo()||!c.id.equals(d.computerId)||!c.getBlockPos().equals(d.computer)||!d.route.equals("connected")))return;
  observeRequest(new RemoteBrowserNetwork.Watch(c.getBlockPos(),c.id,menu?BlockPos.ZERO:d.getBlockPos(),menu?RemoteBrowserNetwork.ZERO:d.id,false));
 }
 /** A display chunk can be visible to a viewer even if its computer chunk is not. */
 public static void observeDisplay(DisplayEntity d){
  var mc=Minecraft.getInstance();
  if(!ready(mc)||d.getLevel()!=mc.level||d.isRemoved()||!d.enabled||!d.canView(mc.player)||d.hasSharedVideo()
     ||d.computer==null||d.computerId==null||!d.route.equals("connected"))return;
  observeRequest(new RemoteBrowserNetwork.Watch(d.computer,d.computerId,d.getBlockPos(),d.id,false));
 }
 private static boolean fresh(Watch w,long now){return w!=null&&w.state!=null&&now-w.received>=0&&now-w.received<=4000&&!w.state.url().isEmpty()&&w.state.error().isEmpty();}
 public static VideoSessions.Session session(UUID computer){return ready(Minecraft.getInstance())&&fresh(WATCHES.get(computer),SharedPlayback.now())?localSession(computer):null;}
 public static String error(UUID computer){if(!ready(Minecraft.getInstance()))return "connecting";var w=WATCHES.get(computer);return w==null||w.state==null||SharedPlayback.now()-w.received>4000?"connecting":w.state.error();}
 public static boolean control(UUID computer){
  var mc=Minecraft.getInstance();if(!ready(mc))return false;var w=WATCHES.get(computer);
  return fresh(w,SharedPlayback.now())&&w.state.control()&&mc.player.containerMenu instanceof ComputerMenu m&&m.stillValid(mc.player)&&m.computer()!=null&&m.computer().id.equals(computer)&&m.computer().getBlockPos().equals(w.request.computer())&&m.computer().powered&&m.computer().sharedBrowser&&m.computer().allowed(mc.player);
 }
 public static void receive(RemoteBrowserNetwork.State state){
  var mc=Minecraft.getInstance();if(!ready(mc)||!state.dimension().equals(mc.level.dimension().location().toString()))return;
  var w=WATCHES.get(state.id());if(w==null||!SCOPE.accepts(mc.level,mc.getConnection(),w.request.computer(),state.pos(),w.sent!=0))return;
  w.state=state;w.received=SharedPlayback.now();var s=localSession(state.id());
  if(s!=null&&(!state.url().equals(s.remoteUrl)||!state.error().isEmpty()))VideoSessions.close(s);
 }
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){
  var mc=Minecraft.getInstance();if(!ready(mc))return;long now=SharedPlayback.now();
  for(var id:List.copyOf(WATCHES.keySet())){
   var w=WATCHES.get(id);if(w==null)continue;var p=w.request.computer();boolean computerLoaded=mc.level.hasChunkAt(p);
   ComputerEntity c=computerLoaded&&mc.level.getBlockEntity(p) instanceof ComputerEntity v&&v.id.equals(id)?v:null;
   var req=w.request;boolean direct=req.displayId().equals(RemoteBrowserNetwork.ZERO);
   DisplayEntity display=!direct&&mc.level.hasChunkAt(req.display())&&mc.level.getBlockEntity(req.display()) instanceof DisplayEntity d&&d.id.equals(req.displayId())?d:null;
   // A loaded computer is not sufficient to preserve a watch from an invalid display route or a closed menu.
   boolean visible=direct
       ? c!=null&&c.powered&&c.sharedBrowser&&c.canView(mc.player)&&mc.player.containerMenu instanceof ComputerMenu menu&&menu.computer()==c&&menu.stillValid(mc.player)
       : (!computerLoaded||c!=null&&c.powered&&c.sharedBrowser)&&display!=null&&display.enabled&&display.canView(mc.player)&&!display.hasSharedVideo()
        &&mc.player.distanceToSqr(req.display().getCenter())<=128*128&&id.equals(display.computerId)&&p.equals(display.computer)&&display.route.equals("connected");
   if(!visible||now-w.seen>6000){leave(id,w);continue;}
   if(w.sent==0||now-w.sent>1500){w.sent=now;PacketDistributor.sendToServer(w.request);}
   var s=localSession(id);if(!fresh(w,now)){if(s!=null)VideoSessions.close(s);continue;}
   if(s==null&&VideoSessions.count()<MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))try{if(c!=null)VideoSessions.openRemote(c,w.state.url());else if(display!=null)VideoSessions.openRemote(display,id,w.state.url());}catch(IllegalStateException ignored){}
  }
 }
 private static void leave(UUID id,Watch w){
  if(!WATCHES.remove(id,w))return;closeRemote(id);
  if(ready(Minecraft.getInstance())){var r=w.request;PacketDistributor.sendToServer(new RemoteBrowserNetwork.Watch(r.computer(),id,r.display(),r.displayId(),true));}
 }
 @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){if(!(e.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel))return;SCOPE.unload(e.getLevel(),RemoteBrowserClient::clearLocal);}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){SCOPE.logout(RemoteBrowserClient::clearLocal);}
}
