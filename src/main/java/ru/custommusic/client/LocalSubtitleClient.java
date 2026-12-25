package ru.custommusic.client;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import ru.custommusic.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** One viewer's local captions for one admitted playback session. Neither text nor path leaves this client. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
final class LocalSubtitleClient {
 record Ticket(Object world,Object connection,DisplayEntity placement,LocalSubtitleTrack.Key key){}
 private static final class Bound {
  final Ticket ticket;final LocalSubtitleTrack track;
  boolean enabled=true,top;int size=1;
  Bound(Ticket t,LocalSubtitleTrack track){ticket=t;this.track=track;}
 }
 private static Bound active;
 private LocalSubtitleClient(){}
 private static boolean authorized(DisplayEntity d,SharedVideoNetwork.State s){
  var mc=Minecraft.getInstance();
  return d!=null&&s!=null&&mc.player!=null&&mc.level!=null&&mc.getConnection()!=null&&d.getLevel()==mc.level&&!d.isRemoved()&&d.enabled&&d.canView(mc.player)
    &&mc.level.hasChunkAt(d.getBlockPos())&&mc.level.getBlockEntity(d.getBlockPos())==d&&d.id.equals(s.device())&&d.getBlockPos().equals(s.pos())
    &&mc.level.dimension().location().toString().equals(s.dimension())&&!s.url().isEmpty()&&!s.source().isEmpty()&&!SharedVideoClient.stale(d.id);
 }
 static Ticket capture(DisplayEntity d){
  var mc=Minecraft.getInstance();var s=SharedVideoClient.state(d.id);if(!authorized(d,s))return null;
  return new Ticket(mc.level,mc.getConnection(),d,new LocalSubtitleTrack.Key(s.dimension(),d.id,d.getBlockPos().asLong(),s.session(),s.source()));
 }
 static boolean stillValid(Ticket t,DisplayEntity d){
  if(t==null||d==null||t.placement()!=d)return false;var mc=Minecraft.getInstance();if(mc.level!=t.world()||mc.getConnection()!=t.connection())return false;
  var s=SharedVideoClient.state(d.id);return authorized(d,s)&&t.key().matches(s.dimension(),d.id,d.getBlockPos().asLong(),s.session(),s.source(),true);
 }
 static boolean install(Ticket t,DisplayEntity d,LocalSubtitleTrack track){
  if(track==null||!stillValid(t,d))return false;active=new Bound(t,track);return true;
 }
 private static Bound binding(DisplayEntity d){
  var a=active;if(a==null||d==null||!a.ticket.key().device().equals(d.id)||a.ticket.key().pos()!=d.getBlockPos().asLong())return null;
  if(!stillValid(a.ticket,d)){active=null;return null;}return a;
 }
 static boolean loaded(DisplayEntity d){return binding(d)!=null;}
 static int count(DisplayEntity d){var a=binding(d);return a==null?0:a.track.count();}
 static boolean enabled(DisplayEntity d){var a=binding(d);return a!=null&&a.enabled;}
 static void toggle(DisplayEntity d){var a=binding(d);if(a!=null)a.enabled=!a.enabled;}
 static boolean top(DisplayEntity d){var a=binding(d);return a!=null&&a.top;}
 static void flipPosition(DisplayEntity d){var a=binding(d);if(a!=null)a.top=!a.top;}
 static int size(DisplayEntity d){var a=binding(d);return a==null?1:a.size;}
 static int percent(DisplayEntity d){return switch(size(d)){case 0->80;case 2->125;default->100;};}
 static void changeSize(DisplayEntity d){var a=binding(d);if(a!=null)a.size=(a.size+1)%3;}
 static void unload(DisplayEntity d){if(binding(d)!=null)active=null;}
 static List<String> lines(DisplayEntity d){
  var a=binding(d);if(a==null||!a.enabled)return List.of();var s=SharedVideoClient.state(d.id);
  if(s==null||s.mode()!=SharedPlayback.PLAYING&&s.mode()!=SharedPlayback.PAUSED)return List.of();
  return a.track.linesAt(SharedVideoClient.position(d.id));
 }
 @SubscribeEvent public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event){active=null;}
 @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload event){var a=active;if(a!=null&&a.ticket.world()==event.getLevel())active=null;}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){
  var a=active;if(a==null)return;var mc=Minecraft.getInstance();
  var pos=BlockPos.of(a.ticket.key().pos());
  if(mc.level!=a.ticket.world()||mc.getConnection()!=a.ticket.connection()||mc.level==null||!mc.level.hasChunkAt(pos)
    ||!(mc.level.getBlockEntity(pos) instanceof DisplayEntity d)||!stillValid(a.ticket,d))active=null;
 }
}
