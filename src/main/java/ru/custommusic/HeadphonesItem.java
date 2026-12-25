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
/** Decorative head-slot item; old custom data is retained but has no audio behavior. */
public final class HeadphonesItem extends Item implements Equipable {
 public HeadphonesItem(){super(new Item.Properties().stacksTo(1));}
 public EquipmentSlot getEquipmentSlot(){return EquipmentSlot.HEAD;}
 /** Cosmetic-only field: existing names and every other item component are retained. */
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
 @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
  return swapWithEquipmentSlot(this,level,player,hand);
 }
}
