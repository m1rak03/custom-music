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

/** One mirror/texture per computer, shared by all its displays on this client. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class RemoteBrowserClient {
 private static final class Watch {RemoteBrowserNetwork.Watch request;RemoteBrowserNetwork.State state;long seen,sent,received;Watch(RemoteBrowserNetwork.Watch w){request=w;}}
 private static final Map<UUID,Watch> WATCHES=new HashMap<>();
 public static UUID key(UUID computer){return UUID.nameUUIDFromBytes(("custommusic:guest-browser:"+computer).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
 public static void observe(ComputerEntity c,DisplayEntity d){if(!c.powered||!c.sharedBrowser)return;var mc=Minecraft.getInstance();if(mc.player==null||!c.canView(mc.player))return;boolean menu=mc.player.containerMenu instanceof ComputerMenu m&&m.computer()==c&&m.stillValid(mc.player);var request=new RemoteBrowserNetwork.Watch(c.getBlockPos(),c.id,menu?BlockPos.ZERO:d==null?BlockPos.ZERO:d.getBlockPos(),menu||d==null?RemoteBrowserNetwork.ZERO:d.id,false);if(!WATCHES.containsKey(c.id)&&WATCHES.size()>=Math.min(4,MediaLimitsConfig.value(MediaLimitsConfig.VIDEO)))return;var w=WATCHES.computeIfAbsent(c.id,k->new Watch(request));w.request=request;w.seen=SharedPlayback.now();}
 /** A display chunk can be visible to a viewer even if its computer chunk is not. */
 public static void observeDisplay(DisplayEntity d){
  var mc=Minecraft.getInstance();
  if(mc.player==null||!d.enabled||!d.canView(mc.player)||d.hasSharedVideo()
     ||d.computer==null||d.computerId==null||!d.route.equals("connected"))return;
  var request=new RemoteBrowserNetwork.Watch(d.computer,d.computerId,d.getBlockPos(),d.id,false);
  if(!WATCHES.containsKey(d.computerId)&&WATCHES.size()>=Math.min(4,MediaLimitsConfig.value(MediaLimitsConfig.VIDEO)))return;
  var w=WATCHES.computeIfAbsent(d.computerId,k->new Watch(request));
  w.request=request;w.seen=SharedPlayback.now();
 }
 public static VideoSessions.Session session(UUID computer){return VideoSessions.session(key(computer));}
 public static String error(UUID computer){var w=WATCHES.get(computer);return w==null||w.state==null?"connecting":w.state.error();}
 public static boolean control(UUID computer){var mc=Minecraft.getInstance();var w=WATCHES.get(computer);return w!=null&&w.state!=null&&w.state.control()&&SharedPlayback.now()-w.received<4000&&mc.player!=null&&mc.player.containerMenu instanceof ComputerMenu m&&m.stillValid(mc.player)&&m.computer()!=null&&m.computer().id.equals(computer)&&m.computer().allowed(mc.player);}
 public static void receive(RemoteBrowserNetwork.State state){var mc=Minecraft.getInstance();var w=WATCHES.get(state.id());if(w==null||mc.level==null||!state.dimension().equals(mc.level.dimension().location().toString())||!w.request.computer().equals(state.pos()))return;w.state=state;w.received=SharedPlayback.now();var s=session(state.id());if(s!=null&&(!state.url().equals(s.remoteUrl)||!state.error().isEmpty()))VideoSessions.close(s);}
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null)return;long now=SharedPlayback.now();for(var id:List.copyOf(WATCHES.keySet())){var w=WATCHES.get(id);var p=w.request.computer();ComputerEntity c=mc.level.hasChunkAt(p)&&mc.level.getBlockEntity(p) instanceof ComputerEntity v&&v.id.equals(id)?v:null;
  var req=w.request;
  DisplayEntity display=!req.displayId().equals(RemoteBrowserNetwork.ZERO)&&mc.level.hasChunkAt(req.display())
      &&mc.level.getBlockEntity(req.display()) instanceof DisplayEntity d&&d.id.equals(req.displayId())?d:null;
  boolean visible=c!=null&&c.powered&&c.sharedBrowser&&c.canView(mc.player)
      ||display!=null&&display.enabled&&display.canView(mc.player)&&!display.hasSharedVideo()
        &&id.equals(display.computerId)&&p.equals(display.computer)&&display.route.equals("connected");
  if(!visible||now-w.seen>6000){leave(id,w);continue;}if(now-w.sent>1500){w.sent=now;PacketDistributor.sendToServer(w.request);}var s=session(id);if(now-w.received>4000){if(s!=null)VideoSessions.close(s);continue;}if(s==null&&w.state!=null&&!w.state.url().isEmpty()&&w.state.error().isEmpty()&&VideoSessions.count()<MediaLimitsConfig.value(MediaLimitsConfig.VIDEO))try{if(c!=null)VideoSessions.openRemote(c,w.state.url());else if(display!=null)VideoSessions.openRemote(display,id,w.state.url());}catch(IllegalStateException ignored){}}}
 private static void leave(UUID id,Watch w){WATCHES.remove(id);var s=session(id);if(s!=null)VideoSessions.close(s);var r=w.request;PacketDistributor.sendToServer(new RemoteBrowserNetwork.Watch(r.computer(),id,r.display(),r.displayId(),true));}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){WATCHES.clear();}
}
