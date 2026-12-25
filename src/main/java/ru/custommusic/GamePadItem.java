package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

public final class GamePadItem extends Item {
 private static final String LINK="CustomMusicGamePad";
 public record Link(UUID pad,UUID owner,String dimension,BlockPos position,UUID console){}
 public GamePadItem(){super(new Properties().stacksTo(1));}
 static Link read(ItemStack item){
  if(!(item.getItem() instanceof GamePadItem))return null;
  var t=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().getCompound(LINK);
  if(!t.hasUUID("Pad")||!t.hasUUID("Owner")||!t.hasUUID("Console")||!t.contains("Position",Tag.TAG_LONG)||!t.contains("Dimension",Tag.TAG_STRING))return null;
  String dim=t.getString("Dimension");if(dim.isEmpty()||dim.length()>128)return null;
  return new Link(t.getUUID("Pad"),t.getUUID("Owner"),dim,BlockPos.of(t.getLong("Position")),t.getUUID("Console"));
 }
 static void write(ItemStack stack,Link link){
  var all=stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();var t=new CompoundTag();
  t.putUUID("Pad",link.pad);t.putUUID("Owner",link.owner);t.putUUID("Console",link.console);t.putString("Dimension",link.dimension);t.putLong("Position",link.position.asLong());all.put(LINK,t);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(all));
 }
 private static GameConsoleEntity resolve(ServerPlayer p,Link link){
  var level=p.serverLevel();
  if(link==null||!p.isAlive()||p.isSpectator()||!p.getUUID().equals(link.owner)||!level.dimension().location().toString().equals(link.dimension)||
     !level.hasChunkAt(link.position)||!(level.getBlockEntity(link.position) instanceof GameConsoleEntity c)||!link.console.equals(c.id())||!c.owns(p)&&!c.guestAuthorized(p,link.pad))return null;
  return c;
 }
 @Override public InteractionResult useOn(UseOnContext ctx){
  var p=ctx.getPlayer();var level=ctx.getLevel();var pos=ctx.getClickedPos();if(p==null||!p.isShiftKeyDown())return InteractionResult.PASS;
  if(level.isClientSide)return InteractionResult.SUCCESS;
  if(!(p instanceof ServerPlayer player)||!p.isAlive()||p.isSpectator()||!level.hasChunkAt(pos)||p.distanceToSqr(pos.getCenter())>64||!p.mayUseItemAt(pos,ctx.getClickedFace(),ctx.getItemInHand())||p.getItemInHand(ctx.getHand())!=ctx.getItemInHand())return InteractionResult.FAIL;
  var stack=ctx.getItemInHand();boolean ok=false;
  if(level.getBlockEntity(pos) instanceof GameConsoleEntity c&&c.owns(player)){
   var prior=read(stack);
   var link=new Link(prior!=null&&player.getUUID().equals(prior.owner)?prior.pad:UUID.randomUUID(),p.getUUID(),level.dimension().location().toString(),pos.immutable(),c.id());
   c.release();write(stack,link);player.getInventory().setChanged();ok=true;
  }else if(level.getBlockEntity(pos) instanceof ConsoleDisplayPort display){
   var c=resolve(player,read(stack));ok=c!=null&&c.bind(player,display);
  }
  player.displayClientMessage(Component.translatable(ok?"console.custommusic.paired":"console.custommusic.unavailable"),true);
  return ok?InteractionResult.SUCCESS:InteractionResult.FAIL;
 }
 /** Owner gives one named, physically present consenting player a separate pad. No name lookup or remote claim. */
 @Override public InteractionResult interactLivingEntity(ItemStack stack,Player player,LivingEntity target,InteractionHand hand){
  if(!player.isShiftKeyDown()||!(target instanceof Player guest)||!guest.isShiftKeyDown())return InteractionResult.PASS;
  if(player.level().isClientSide)return InteractionResult.SUCCESS;
  if(!(player instanceof ServerPlayer owner)||!(guest instanceof ServerPlayer second)||owner==second||owner.getItemInHand(hand)!=stack||
     !owner.isAlive()||owner.hasDisconnected()||second.hasDisconnected()||owner.distanceToSqr(second.position())>16)return InteractionResult.FAIL;
  var c=resolve(owner,read(stack));var held=second.getMainHandItem();
  if(c==null||!c.owns(owner)||!(held.getItem() instanceof GamePadItem)||read(held)!=null&&!second.getUUID().equals(read(held).owner))return InteractionResult.FAIL;
  UUID id=UUID.randomUUID();
  if(!c.grantGuest(owner,second,id))return InteractionResult.FAIL;
  write(held,new Link(id,second.getUUID(),owner.level().dimension().location().toString(),c.getBlockPos().immutable(),c.id()));
  second.getInventory().setChanged();owner.displayClientMessage(Component.translatable("console.dual.invited"),true);second.displayClientMessage(Component.translatable("console.dual.invited"),true);
  return InteractionResult.SUCCESS;
 }
 @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
  var stack=player.getItemInHand(hand);
  if(player instanceof ServerPlayer p){
   var link=read(stack);var c=resolve(p,link);
   boolean guest=c!=null&&!c.owns(p);
   if(c==null||player.distanceToSqr(c.getBlockPos().getCenter())>64||(guest?!c.guestCanJoin(p,link.pad):!c.pairReady(p))){
    p.displayClientMessage(Component.translatable("console.custommusic.unavailable"),true);return InteractionResultHolder.fail(stack);
   }
   UUID nonce=UUID.randomUUID();
   p.openMenu(new SimpleMenuProvider((id,inv,actor)->new GameConsoleMenu(id,inv,c.getBlockPos(),c.id(),link.pad,nonce,hand,guest),Component.translatable("console.custommusic.title")),
    b->{b.writeBlockPos(c.getBlockPos());b.writeUUID(c.id());b.writeUUID(link.pad);b.writeUUID(nonce);b.writeEnum(hand);b.writeBoolean(guest);});
  }
  return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
 }
 @Override public void appendHoverText(ItemStack stack,TooltipContext ctx,java.util.List<Component> lore,TooltipFlag flags){
  super.appendHoverText(stack,ctx,lore,flags);lore.add(Component.translatable("console.custommusic.pair_hint"));lore.add(Component.translatable("console.dual.invite_hint"));
  if(read(stack)!=null)lore.add(Component.translatable("console.custommusic.paired"));
 }
}
