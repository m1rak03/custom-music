package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.CustomMusic;
import ru.custommusic.HeadphoneAdvancement;

/** Native equipment, actual vanilla advancement state and NeoForge event dispatch. */
@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class HeadphoneAdvancementGameTests{
 private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"meloman");
 private static final class Actor extends ServerPlayer{
  boolean fake,spectator;
  Actor(ServerLevel level){super(level.getServer(),level,new GameProfile(UUID.randomUUID(),"MusicLoverTest"),ClientInformation.createDefault());}
  @Override public boolean isFakePlayer(){return fake;}
  @Override public boolean isSpectator(){return spectator;}
  @Override public boolean hasDisconnected(){return false;}
 }
 private static AdvancementHolder advancement(GameTestHelper h){
  var result=h.getLevel().getServer().getAdvancements().get(ID);h.assertTrue(result!=null,"Actual music-lover advancement is loaded from datapack");return result;
 }
 private static boolean done(Actor actor,AdvancementHolder advancement){return actor.getAdvancements().getOrStartProgress(advancement).isDone();}
 private static void changed(Actor p,EquipmentSlot slot,ItemStack before,ItemStack after){
  NeoForge.EVENT_BUS.post(new LivingEquipmentChangeEvent(p,slot,before,after));
 }
 // The synthetic GameTest actor has no network connection. Exercise the production
 // login hook without dispatching a login to unrelated installed mods (e.g. Curios).
 private static void login(Actor p){HeadphoneAdvancement.login(new PlayerEvent.PlayerLoggedInEvent(p));}

 @GameTest(template="test_empty",batch="headphone_advancement")
 public static void actualEquipAwardsOnceNotPossessionOrOtherSlots(GameTestHelper h){
  var advancement=advancement(h);var p=new Actor(h.getLevel());
  var headphones=new ItemStack(CustomMusic.HEADPHONES.get());
  var before=headphones.copy();
  p.setItemInHand(InteractionHand.MAIN_HAND,headphones);
  login(p);changed(p,EquipmentSlot.MAINHAND,ItemStack.EMPTY,headphones);
  changed(p,EquipmentSlot.HEAD,ItemStack.EMPTY,headphones); // mismatched/stale notification: not actually worn
  h.assertTrue(!done(p,advancement),"Holding, receiving and a mismatched equipment event do not grant achievement");
  var result=CustomMusic.HEADPHONES.get().use(h.getLevel(),p,InteractionHand.MAIN_HAND);
  var worn=p.getItemBySlot(EquipmentSlot.HEAD);
  h.assertTrue(result.getResult().consumesAction()&&worn.is(CustomMusic.HEADPHONES.get()),"Right click equips actual decorative headgear via vanilla slot swap");
  h.assertTrue(ItemStack.matches(before,worn),"Equip does not mint pairing ID, modify data, or replace a skin");
  changed(p,EquipmentSlot.HEAD,ItemStack.EMPTY,worn);
  h.assertTrue(done(p,advancement),"Actual head-slot equipment event grants vanilla advancement");
  var awardedAt=p.getAdvancements().getOrStartProgress(advancement).getCriterion("equipped").getObtained();
  p.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);changed(p,EquipmentSlot.HEAD,worn,ItemStack.EMPTY);
  p.setItemSlot(EquipmentSlot.HEAD,before.copy());changed(p,EquipmentSlot.HEAD,ItemStack.EMPTY,p.getItemBySlot(EquipmentSlot.HEAD));login(p);
  var progress=p.getAdvancements().getOrStartProgress(advancement);
  h.assertTrue(progress.isDone()&&awardedAt.equals(progress.getCriterion("equipped").getObtained()),"Repeated equip and login leave one completed vanilla criterion");
  h.succeed();
 }

 @GameTest(template="test_empty",batch="headphone_advancement")
 public static void preexistingWornHeadgearReconcilesOnLoginAndOthersNeverEarn(GameTestHelper h){
  var advancement=advancement(h);var l=h.getLevel();
  var prior=new Actor(l);prior.setItemSlot(EquipmentSlot.HEAD,new ItemStack(CustomMusic.HEADPHONES.get()));
  h.assertTrue(!done(prior,advancement),"Equipped old save scenario starts before reconciliation");login(prior);
  h.assertTrue(done(prior,advancement),"Existing real wearer reconciles without scanning inventory");
  for(boolean fake:new boolean[]{true,false}){
   var actor=new Actor(l);actor.fake=fake;actor.spectator=!fake;
   var headset=new ItemStack(CustomMusic.HEADPHONES.get());actor.setItemSlot(EquipmentSlot.HEAD,headset);
   changed(actor,EquipmentSlot.HEAD,ItemStack.EMPTY,headset);login(actor);
   h.assertTrue(!done(actor,advancement),"Automation and spectators cannot earn decorative achievement");
  }
  var other=new Actor(l);other.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));login(other);
  changed(other,EquipmentSlot.HEAD,ItemStack.EMPTY,other.getItemBySlot(EquipmentSlot.HEAD));
  h.assertTrue(!done(other,advancement),"Unrelated equipped headgear is not headphones");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="headphone_advancement")
 public static void alreadyWornWhenLeavingSpectatorAwardsOnlyAfterActualModeChange(GameTestHelper h){
  var a=advancement(h);var l=h.getLevel();
  var actual=new Actor(l);var canceled=new Actor(l);var rewritten=new Actor(l);var removed=new Actor(l);
  for(var p:new Actor[]{actual,canceled,rewritten,removed}){
   p.spectator=true;p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(CustomMusic.HEADPHONES.get()));login(p);
   h.assertTrue(!done(p,a),"Spectator login with old worn headgear does not award");
  }
  var event=new PlayerEvent.PlayerChangeGameModeEvent(actual,GameType.SPECTATOR,GameType.SURVIVAL);
  HeadphoneAdvancement.gameModeChange(event);
  h.assertTrue(!done(actual,a),"Pre-change event must not award before actual eligibility");
  actual.spectator=false; // detached GameTest actor simulates the actual final mode
  var lateCancel=new PlayerEvent.PlayerChangeGameModeEvent(canceled,GameType.SPECTATOR,GameType.SURVIVAL);
  HeadphoneAdvancement.gameModeChange(lateCancel);lateCancel.setCanceled(true);
  var lateRewrite=new PlayerEvent.PlayerChangeGameModeEvent(rewritten,GameType.SPECTATOR,GameType.CREATIVE);
  HeadphoneAdvancement.gameModeChange(lateRewrite);lateRewrite.setNewGameMode(GameType.SPECTATOR);
  HeadphoneAdvancement.gameModeChange(new PlayerEvent.PlayerChangeGameModeEvent(removed,GameType.SPECTATOR,GameType.SURVIVAL));
  removed.spectator=false;removed.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
  h.succeedWhen(()->{
   h.assertTrue(done(actual,a),"Already worn equipment earns achievement after real eligible mode");
   h.assertTrue(!done(canceled,a)&&!done(rewritten,a)&&!done(removed,a),"Canceled/rewritten changes and lost headgear never award");
  });
 }
}
