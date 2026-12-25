package ru.custommusic;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.nbt.CompoundTag;
import java.util.UUID;
/** Worn in the head slot. Personal audio never leaves the player's client. */
public final class HeadphonesItem extends Item implements Equipable {
 public static Runnable open=()->{};
 public HeadphonesItem(){super(new Item.Properties().stacksTo(1));}
 public EquipmentSlot getEquipmentSlot(){return EquipmentSlot.HEAD;}
 /** This identifier is a pairing label, NOT an authentication secret. */
 public static UUID identifier(ItemStack stack){
  if(stack.isEmpty()||!(stack.getItem() instanceof HeadphonesItem))return null;
  CompoundTag tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
  return tag.hasUUID("HeadphonesId")?tag.getUUID("HeadphonesId"):null;
 }
 /** Cosmetic-only field: pairing, identity, names and every other item component are retained. */
 public static final String SKIN_KEY="CustomMusicHeadphoneCosmetic";
 public static HeadphoneFinish.Style skin(ItemStack stack){
  if(stack.isEmpty()||!(stack.getItem() instanceof HeadphonesItem))return HeadphoneFinish.Style.STANDARD;
  return HeadphoneFinish.read(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getString(SKIN_KEY));
 }
 static boolean refinish(ItemStack stack,ItemStack kit,HeadphoneFinish.Style to){
  if(!(stack.getItem() instanceof HeadphonesItem)||!kit.is(CustomMusic.HEADPHONE_FINISH.get())||!HeadphoneFinish.canChange(stack.getCount(),kit.getCount(),skin(stack),to))return false;
  CompoundTag tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
  if(to==HeadphoneFinish.Style.STANDARD)tag.remove(SKIN_KEY);else tag.putString(SKIN_KEY,to.key());
  if(tag.isEmpty())stack.remove(DataComponents.CUSTOM_DATA);else stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
  kit.shrink(1);return true;
 }
 public static void ensureId(ItemStack stack){
  if(stack.isEmpty()||!(stack.getItem() instanceof HeadphonesItem)||identifier(stack)!=null)return;
  CompoundTag tag=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
  tag.putUUID("HeadphonesId",UUID.randomUUID());stack.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
 }
 @Override public void inventoryTick(ItemStack stack,Level level,net.minecraft.world.entity.Entity holder,int slot,boolean selected){
  super.inventoryTick(stack,level,holder,slot,selected);if(!level.isClientSide&&holder instanceof Player)ensureId(stack);
 }
 @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
  ItemStack stack=player.getItemInHand(hand);
  if(!level.isClientSide)ensureId(stack);
  // First right click equips the headset. Once worn, press H to open the audio panel.
  if(!player.getItemBySlot(EquipmentSlot.HEAD).is(this))return swapWithEquipmentSlot(this,level,player,hand);
  if(level.isClientSide)open.run();
  return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
 }
}
