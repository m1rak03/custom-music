package ru.custommusic.client;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import ru.custommusic.*;
/** Only the local listener's existing positional CustomMusic voices sample this multiplier. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class AnnouncementDuckingClient {
 private AnnouncementDuckingClient(){}
 private static final ClientSessionScope SCOPE=new ClientSessionScope();
 private static final class Active{
  final Player player;final ComputerMenu menu;final ComputerEntity anchor;final UUID device,lease,source;
  final Map<SpeakerEntity,UUID> members;final long since,until;final DuckingEnvelope env=new DuckingEnvelope();long released=Long.MIN_VALUE;
  Active(Player player,ComputerMenu menu,ComputerEntity anchor,AnnouncementDuckingNetwork.State r,Map<SpeakerEntity,UUID> members,long now){
   this.player=player;this.menu=menu;this.anchor=anchor;device=r.device();lease=r.lease();source=r.source();this.members=members;since=now;until=now+r.duration();env.target(true,now);
  }
  void release(long now){if(released==Long.MIN_VALUE){released=now;env.target(false,now);}}
 }
 private static Active active;
 private static void reset(){active=null;}
 private static boolean current(Minecraft mc){return mc.isSameThread()&&SCOPE.enter(mc.player==null?null:mc.level,mc.getConnection(),AnnouncementDuckingClient::reset);}
 private static boolean fits(Minecraft mc,Active a){
  return mc.level!=null&&mc.player==a.player&&a.player.containerMenu==a.menu&&mc.level.hasChunkAt(a.menu.pos)&&mc.level.getBlockEntity(a.menu.pos)==a.anchor&&a.anchor.getLevel()==mc.level&&!a.anchor.isRemoved()&&a.anchor.id.equals(a.device)&&a.anchor.powered&&a.menu.computer()==a.anchor&&a.menu.stillValid(a.player)&&a.anchor.canView(a.player)&&a.anchor.allowed(a.player)&&a.anchor.canSettings(a.player);
 }
 static void receive(Player recipient,AnnouncementDuckingNetwork.State r){
  var mc=Minecraft.getInstance();if(!current(mc)||mc.player==null||recipient!=mc.player||mc.level==null)return;
  long now=mc.level.getGameTime();
  if(r.duration()==0){if(active!=null&&active.lease.equals(r.lease())&&active.menu.containerId==r.menuId()&&active.device.equals(r.device()))active.release(now);return;}
  if(!(mc.player.containerMenu instanceof ComputerMenu m)||m.containerId!=r.menuId()||!m.pos.equals(r.pos())||!mc.level.hasChunkAt(m.pos)||!(mc.level.getBlockEntity(m.pos) instanceof ComputerEntity a))return;
  var members=new IdentityHashMap<SpeakerEntity,UUID>();
  for(var out:r.outputs()){if(!mc.level.hasChunkAt(out.pos())||!(mc.level.getBlockEntity(out.pos()) instanceof SpeakerEntity s)||s.isRemoved()||!s.enabled||!s.equipment().emits()||!out.generation().equals(s.voiceGeneration()))return;members.put(s,out.generation());}
  var candidate=new Active(mc.player,m,a,r,members,now);if(fits(mc,candidate))active=candidate;
 }
 private static Active inspect(Minecraft mc){
  if(!current(mc)||active==null)return null;var a=active;long now=mc.level.getGameTime();
  if(now<a.since||!fits(mc,a)){reset();return null;}
  if(now>=a.until)a.release(Math.min(now,a.until));
  if(a.released!=Long.MIN_VALUE&&now-a.released>=10){reset();return null;}
  return a;
 }
 static boolean activeFor(ComputerMenu menu){var a=inspect(Minecraft.getInstance());return a!=null&&a.menu==menu&&a.released==Long.MIN_VALUE;}
 static float gain(SpeakerEntity speaker,UUID voiceSource,boolean personal){
  if(personal||speaker==null)return 1f;var mc=Minecraft.getInstance();var a=inspect(mc);
  float local=1f;
  if(a!=null&&!a.source.equals(voiceSource)&&speaker.getLevel()==mc.level&&!speaker.isRemoved()&&speaker.enabled&&mc.level.hasChunkAt(speaker.getBlockPos())&&mc.level.getBlockEntity(speaker.getBlockPos())==speaker&&speaker.voiceGeneration().equals(a.members.get(speaker)))local=a.env.gain(mc.level.getGameTime());
  return Math.min(local,AnnouncementAudienceClient.gain(speaker,voiceSource,false));
 }
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){inspect(Minecraft.getInstance());}
 @SubscribeEvent public static void unload(LevelEvent.Unload e){if(e.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel)SCOPE.unload(e.getLevel(),AnnouncementDuckingClient::reset);}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){SCOPE.logout(AnnouncementDuckingClient::reset);}
}
