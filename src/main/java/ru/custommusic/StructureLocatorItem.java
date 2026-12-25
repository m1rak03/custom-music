package ru.custommusic;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
/** A handheld guide; only an opaque device ID is stored on the stack, never a player's waypoint. */
public final class StructureLocatorItem extends Item {
 private static final String KEY="CustomMusicLocatorId";
 public StructureLocatorItem(){super(new Properties().stacksTo(1));}
 static UUID device(ItemStack s){if(!(s.getItem() instanceof StructureLocatorItem))return null;var t=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();return t.hasUUID(KEY)?t.getUUID(KEY):null;}
 static UUID ensure(ItemStack s){var existing=device(s);if(existing!=null)return existing;var id=UUID.randomUUID();var t=s.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();t.putUUID(KEY,id);s.set(DataComponents.CUSTOM_DATA,CustomData.of(t));return id;}
 @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
  var held=player.getItemInHand(hand);
  if(player instanceof ServerPlayer p){
   if(!p.isAlive()||p.isSpectator()||p.hasDisconnected()||p.isFakePlayer())return InteractionResultHolder.fail(held);
   var device=ensure(held);var token=UUID.randomUUID();p.getInventory().setChanged();
   p.openMenu(new SimpleMenuProvider((id,inv,who)->new StructureLocatorMenu(id,inv,hand,device,token),getDescription()),b->{b.writeEnum(hand);b.writeUUID(device);b.writeUUID(token);});
  }
  return InteractionResultHolder.sidedSuccess(held,level.isClientSide);
 }
 @Override public void appendHoverText(ItemStack s,TooltipContext c,List<Component> lines,TooltipFlag f){super.appendHoverText(s,c,lines,f);lines.add(Component.translatable("locator.custommusic.hint"));}
}
