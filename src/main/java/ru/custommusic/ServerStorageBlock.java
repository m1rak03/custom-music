package ru.custommusic;
import net.minecraft.core.*;import net.minecraft.world.*;import net.minecraft.world.entity.*;import net.minecraft.world.entity.player.*;import net.minecraft.world.item.*;import net.minecraft.world.level.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.level.block.state.*;import net.minecraft.world.phys.*;import net.minecraft.server.level.*;
public final class ServerStorageBlock extends BaseEntityBlock {
 public static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING=net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
 public static final net.minecraft.world.level.block.state.properties.IntegerProperty PANEL_STATE=net.minecraft.world.level.block.state.properties.IntegerProperty.create("panel_state",0,2);
 public ServerStorageBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(PANEL_STATE,0));}
 @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACING,PANEL_STATE);}
 @Override public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
 @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 @Override protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
 @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
   return l.isClientSide?null:createTickerHelper(type,CustomMusic.STORAGE_ENTITY.get(),(level,pos,state,e)->{if(level.getGameTime()%10==0)e.refreshPanel();});
 }protected com.mojang.serialization.MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(ServerStorageBlock::new);}public RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new ServerStorageEntity(p,s);}
 protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){
  if(l.isClientSide)return InteractionResult.SUCCESS;
  if(!(player instanceof ServerPlayer sp)||!EquipmentPanelAccess.near(player,l,p)||!(l.getBlockEntity(p) instanceof ServerStorageEntity storage)
      ||!EquipmentPanelAccess.current(player,l,p,s,storage))return InteractionResult.FAIL;
  var action=EquipmentPanelAccess.action(EquipmentPanelLayout.Kind.STORAGE,s,p,player,hit);
  if(action==EquipmentPanelLayout.Action.INVALID)return InteractionResult.FAIL;
  if(action==EquipmentPanelLayout.Action.STATUS)return storage.inspect(sp)?InteractionResult.sidedSuccess(false):InteractionResult.FAIL;
  sp.openMenu(storage,p);return InteractionResult.sidedSuccess(false);
 }
 protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){super.onPlace(s,l,p,old,moving);if(!s.is(old.getBlock()))ru.custommusic.network.MediaNetworks.changed(l,p);}
 protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock()))ru.custommusic.network.MediaNetworks.changed(l,p);super.onRemove(s,l,p,next,moving);}
 public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity who,ItemStack stack){super.setPlacedBy(l,p,s,who,stack);if(!l.isClientSide&&who!=null&&l.getBlockEntity(p) instanceof ServerStorageEntity e){e.owner=who.getUUID();var data=stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);if(data!=null){var tag=data.copyTag();if(tag.hasUUID("StorageId"))e.id=tag.getUUID("StorageId");if(tag.hasUUID("StorageOwner"))e.owner=tag.getUUID("StorageOwner");}e.setChanged();}}
 public java.util.List<ItemStack> getDrops(BlockState state,net.minecraft.world.level.storage.loot.LootParams.Builder builder){var stacks=super.getDrops(state,builder);if(builder.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof ServerStorageEntity e)for(var item:stacks)if(item.is(CustomMusic.STORAGE_ITEM.get())){var tag=new net.minecraft.nbt.CompoundTag();tag.putUUID("StorageId",e.id);if(e.owner!=null)tag.putUUID("StorageOwner",e.owner);item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));}return stacks;}
}