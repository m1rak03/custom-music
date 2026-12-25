package ru.custommusic.client;

import java.util.*;
import net.minecraft.client.*;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.*;

/** Separate consenting audience. The key must be pressed locally; receiving a packet never opens a screen. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class AnnouncementAudienceClient {
 private AnnouncementAudienceClient(){}
 static final KeyMapping OPEN=new KeyMapping("announce.custommusic.listener_key",GLFW.GLFW_KEY_J,"key.categories.misc");
 @EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
 public static final class Register{ @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event){event.register(OPEN);} }
 private static final ClientSessionScope SCOPE=new ClientSessionScope();
 private static final AnnouncementJoinGate JOIN=new AnnouncementJoinGate();
 private static Active active;
 private static final LinkedHashSet<UUID> retired=new LinkedHashSet<>();
 private static final class Active{
  final Player player;final UUID lease,source;final String dimension;final Map<SpeakerEntity,UUID> members;final long since,until;final DuckingEnvelope env=new DuckingEnvelope();
  long releaseAt=Long.MIN_VALUE;
  Active(Player p,AnnouncementAudienceNetwork.Mix r,Map<SpeakerEntity,UUID> m,long now){
   player=p;lease=r.lease();source=r.source();dimension=r.dimension();members=m;since=now;until=now+r.remaining();env.target(true,now);
  }
  void release(long now){if(releaseAt==Long.MIN_VALUE){releaseAt=now;env.target(false,now);}}
 }
 private static void reset(){active=null;JOIN.clear();retired.clear();}
 private static boolean current(Minecraft mc){return mc.isSameThread()&&SCOPE.enter(mc.player==null?null:mc.level,mc.getConnection(),AnnouncementAudienceClient::reset);}
 private static boolean sameDimension(Minecraft mc,String d){return mc.level!=null&&d.equals(mc.level.dimension().location().toString());}
 static void expect(long nonce){var mc=Minecraft.getInstance();if(current(mc)&&nonce>0)JOIN.arm(nonce,mc.level.getGameTime());}
 static void clearExpected(){JOIN.clear();}
 static void releaseLocally(){clearExpected();var mc=Minecraft.getInstance();if(current(mc)&&active!=null)active.release(mc.level.getGameTime());}
 private static boolean eligible(Minecraft mc,SpeakerEntity s,UUID generation){
  return s.getLevel()==mc.level&&!s.isRemoved()&&s.enabled&&s.equipment().emits()&&s.volumePercent>0&&mc.level.hasChunkAt(s.getBlockPos())&&
   mc.level.getBlockEntity(s.getBlockPos())==s&&generation.equals(s.voiceGeneration())&&
   ru.custommusic.compat.MovingAudio.worldPosition(mc.level,mc.player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(mc.level,s.getBlockPos()))<=64;
 }
 static void receiveMix(Player recipient,AnnouncementAudienceNetwork.Mix r){
  var mc=Minecraft.getInstance();if(!current(mc)||recipient!=mc.player||!sameDimension(mc,r.dimension()))return;long now=mc.level.getGameTime();
  if(r.remaining()==0){if(active!=null&&active.lease.equals(r.lease()))active.release(now);return;}
  if(retired.contains(r.lease())||!JOIN.accept(r.nonce(),now))return;
  var members=new IdentityHashMap<SpeakerEntity,UUID>();
  for(var output:r.outputs()){
   if(!mc.level.hasChunkAt(output.pos())||!(mc.level.getBlockEntity(output.pos()) instanceof SpeakerEntity s)||!eligible(mc,s,output.generation()))return;
   members.put(s,output.generation());
  }
  if(members.isEmpty())return;
  retired.add(r.lease());while(retired.size()>32)retired.remove(retired.getFirst());active=new Active(mc.player,r,members,now);
 }
 static void receiveReply(Player recipient,AnnouncementAudienceNetwork.Reply r){
  var mc=Minecraft.getInstance();if(current(mc)&&recipient==mc.player&&mc.screen instanceof AnnouncementAudienceScreen screen)screen.accept(r);
 }
 private static Active inspect(Minecraft mc){
  if(!current(mc))return null;long now=mc.level.getGameTime();
  JOIN.expire(now);var a=active;if(a==null)return null;
  if(now<a.since||mc.player!=a.player||!sameDimension(mc,a.dimension)||!mc.player.isAlive()||mc.player.isSpectator()){
   active=null;return null;
  }
  for(var e:a.members.entrySet())if(!eligible(mc,e.getKey(),e.getValue())){active=null;return null;}
  if(now>=a.until)a.release(Math.min(now,a.until));
  if(a.releaseAt!=Long.MIN_VALUE&&now-a.releaseAt>=10){active=null;return null;}
  return a;
 }
 static boolean listening(){var a=inspect(Minecraft.getInstance());return a!=null&&a.releaseAt==Long.MIN_VALUE;}
 static float gain(SpeakerEntity speaker,UUID voiceSource,boolean personal){
  if(personal||speaker==null)return 1f;var mc=Minecraft.getInstance();var a=inspect(mc);
  if(a==null||a.source.equals(voiceSource)||!a.members.containsKey(speaker))return 1f;
  return a.env.gain(mc.level.getGameTime());
 }
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){
  var mc=Minecraft.getInstance();inspect(mc);while(OPEN.consumeClick())if(mc.screen==null&&mc.player!=null&&mc.level!=null&&mc.getConnection()!=null)mc.setScreen(new AnnouncementAudienceScreen());
 }
 @SubscribeEvent public static void unload(LevelEvent.Unload e){if(e.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel)SCOPE.unload(e.getLevel(),AnnouncementAudienceClient::reset);}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){SCOPE.logout(AnnouncementAudienceClient::reset);}
}
