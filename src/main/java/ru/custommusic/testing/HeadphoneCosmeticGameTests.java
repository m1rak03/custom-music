package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import ru.custommusic.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class HeadphoneCosmeticGameTests{
 private static class Actor extends ServerPlayer {
  boolean fake;
  Actor(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"SkinTest"),ClientInformation.createDefault());}
  @Override public boolean isFakePlayer(){return fake;}@Override public boolean hasDisconnected(){return false;}@Override public void displayClientMessage(Component c,boolean o){}
 }
 @GameTest(template="test_empty",batch="headphone_cosmetic")public static void inPlaceChangePreservesEveryOtherComponentAndConsumesExactlyOne(GameTestHelper h){
  var l=h.getLevel();var pos=h.absolutePos(new BlockPos(2,1,2));l.setBlockAndUpdate(pos,CustomMusic.ENGINEERING.get().defaultBlockState());
  var p=new Actor(l);p.setPos(pos.getCenter());var m=new EngineeringMenu(53,p.getInventory(),pos);p.containerMenu=m;
  var headphones=new ItemStack(CustomMusic.HEADPHONES.get());var id=UUID.randomUUID();
  var tag=headphones.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();tag.putUUID("HeadphonesId",id);tag.putString("ExternalPairing","paired-a");var nested=new CompoundTag();nested.putInt("Volume",47);nested.putBoolean("Flag",true);tag.put("OtherModData",nested);
  headphones.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));headphones.set(DataComponents.CUSTOM_NAME,Component.literal("Owner headset"));
  var before=headphones.copy();var kit=new ItemStack(CustomMusic.HEADPHONE_FINISH.get(),3);m.parts.setItem(0,headphones);m.parts.setItem(1,kit);
  h.assertTrue(m.finishReady(HeadphoneFinish.Style.SHOWER_HEAD)&&m.clickMenuButton(p,EngineeringMenu.APPLY_SHOWER_SKIN),"Explicit current table action");
  h.assertTrue(m.parts.getItem(0)==headphones&&headphones.getCount()==1&&kit.getCount()==2&&HeadphonesItem.skin(headphones)==HeadphoneFinish.Style.SHOWER_HEAD&&id.equals(headphones.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getUUID("HeadphonesId")),"Same item and identity, one kit spent");
  var comparison=headphones.copy();var raw=comparison.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();raw.remove(HeadphonesItem.SKIN_KEY);comparison.set(DataComponents.CUSTOM_DATA,CustomData.of(raw));
  h.assertTrue(ItemStack.matches(before,comparison),"All original custom data, component patches and name preserved");
  h.assertTrue(!m.clickMenuButton(p,EngineeringMenu.APPLY_SHOWER_SKIN)&&kit.getCount()==2,"Repainting same skin is rejected");
  h.assertTrue(m.clickMenuButton(p,EngineeringMenu.RESTORE_STANDARD_SKIN)&&kit.getCount()==1&&ItemStack.matches(before,headphones),"Explicit restore costs one kit and exactly restores full original data");
  h.assertTrue(p.getInventory().countItem(CustomMusic.HEADPHONES.get())==0,"No generated/replacement headset placed into inventory");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="headphone_cosmetic_stale")public static void staleButtonsAndMissingInputsNeverMutateInventory(GameTestHelper h){
  var l=h.getLevel();var pos=h.absolutePos(new BlockPos(2,1,2));l.setBlockAndUpdate(pos,CustomMusic.ENGINEERING.get().defaultBlockState());var p=new Actor(l);p.setPos(pos.getCenter());var m=new EngineeringMenu(54,p.getInventory(),pos);p.containerMenu=m;
  var headphones=new ItemStack(CustomMusic.HEADPHONES.get());var kit=new ItemStack(CustomMusic.HEADPHONE_FINISH.get(),2);m.parts.setItem(0,headphones);p.getInventory().setItem(4,kit.copy());
  h.assertTrue(!m.clickMenuButton(p,EngineeringMenu.APPLY_SHOWER_SKIN),"Never consume general inventory to modify a headset");
  m.parts.setItem(1,kit);
  var b=new FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());try{var packet=new ServerboundContainerButtonClickPacket(m.containerId,EngineeringMenu.APPLY_SHOWER_SKIN);ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(b,packet);
   var decoded=ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(b);h.assertTrue(decoded.containerId()==m.containerId&&decoded.buttonId()==EngineeringMenu.APPLY_SHOWER_SKIN,"Signed button round-trips the actual native packet codec");
  }finally{b.release();}
  var other=new Actor(l);other.setPos(pos.getCenter());other.containerMenu=m;h.assertTrue(!m.clickMenuButton(other,EngineeringMenu.APPLY_SHOWER_SKIN),"Different player cannot change this menu");
  p.fake=true;h.assertTrue(!m.clickMenuButton(p,EngineeringMenu.APPLY_SHOWER_SKIN),"Fake actor not authorized to perform cosmetics");p.fake=false;
  p.containerMenu=new EngineeringMenu(54,p.getInventory(),pos);h.assertTrue(!m.clickMenuButton(p,EngineeringMenu.APPLY_SHOWER_SKIN),"Reopened menu with same ID doesn't authorize stale menu action");
  p.containerMenu=m;p.setPos(pos.east(20).getCenter());h.assertTrue(!m.clickMenuButton(p,EngineeringMenu.APPLY_SHOWER_SKIN),"Distance rechecked");
  h.assertTrue(HeadphonesItem.skin(headphones)==HeadphoneFinish.Style.STANDARD&&kit.getCount()==2&&p.getInventory().getItem(4).getCount()==2,"Every refusal leaves exact inputs unchanged");
  h.succeed();
 }
}
