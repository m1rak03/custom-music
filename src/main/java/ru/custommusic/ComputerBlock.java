package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
public final class ComputerBlock extends BaseEntityBlock {
 public static final MapCodec<ComputerBlock> CODEC=simpleCodec(ComputerBlock::new);public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
 public ComputerBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
 protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
 public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
 protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
 protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){if(!s.is(CustomMusic.COMPUTER_TOWER.get()))return Block.box(0,0,0,16,16,16);return s.getValue(FACING).getAxis()==Direction.Axis.Z?Block.box(3,0,1,13,16,15):Block.box(1,0,3,15,16,13);}
 public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new ComputerEntity(p,s);}
 /** Update public presentation metadata even when nobody has the computer GUI open. */
 @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type){
  return level.isClientSide?null:createTickerHelper(type,CustomMusic.COMPUTER_ENTITY.get(),ComputerBlock::tickPresentation);
 }
 private static void tickPresentation(Level level,BlockPos pos,BlockState state,ComputerEntity c){
  if(c.isTower()&&c.powered&&!c.stationReady()){c.stopStation();return;}
  if(c.powered&&c.presenting&&(c.presentationApp==DesktopPresentation.MUSIC||c.presentationApp==DesktopPresentation.DEVICES)&&level.getGameTime()%20==0)c.refresh();
 }

 public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity actor,ItemStack stack){super.setPlacedBy(l,p,s,actor,stack);if(!l.isClientSide&&l.getBlockEntity(p) instanceof ComputerEntity c)c.resetPlacedIdentity(actor instanceof Player player?player.getUUID():null);}
 protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult hit){if(actor instanceof ServerPlayer sp&&l.getBlockEntity(p) instanceof ComputerEntity c){if(c.isTower()){
   if(c.stationReady()&&StationLinks.reach(sp,c)&&c.allowed(sp)&&hit.getDirection()==s.getValue(FACING))c.command(0);
   else sp.displayClientMessage(net.minecraft.network.chat.Component.translatable("station.custommusic.use_monitor"),true);
 }else sp.openMenu(c,p);}return InteractionResult.sidedSuccess(l.isClientSide);}
 protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){super.onPlace(s,l,p,old,moving);if(!s.is(old.getBlock())){ru.custommusic.network.AudioNetworks.changed(l,p);ru.custommusic.network.MediaNetworks.changed(l,p);}}
 protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock())){if(!l.isClientSide&&s.is(CustomMusic.COMPUTER_TOWER.get())&&l.getBlockEntity(p) instanceof ComputerEntity c)StationLinks.detach(c);ru.custommusic.network.AudioNetworks.changed(l,p);ru.custommusic.network.MediaNetworks.changed(l,p);}super.onRemove(s,l,p,next,moving);}
}
