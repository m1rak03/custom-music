package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
public final class CinemaControllerBlock extends BaseEntityBlock {
 public static final IntegerProperty POWER=BlockStateProperties.POWER;
 public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
 public CinemaControllerBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(POWER,15).setValue(FACING,Direction.NORTH));}
 protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(CinemaControllerBlock::new);}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(POWER,FACING);}
 public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
 protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return PhysicalPanelShapes.cinema(s.getValue(FACING));}
 protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return Shapes.block();}
 protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
 protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 protected boolean isSignalSource(BlockState s){return true;}
 protected int getSignal(BlockState s,BlockGetter l,BlockPos p,Direction d){return s.getValue(POWER);}
 protected int getDirectSignal(BlockState s,BlockGetter l,BlockPos p,Direction d){return s.getValue(POWER);}
 public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new CinemaControllerEntity(p,s);}
 public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity actor,ItemStack stack){super.setPlacedBy(l,p,s,actor,stack);if(!l.isClientSide&&l.getBlockEntity(p) instanceof CinemaControllerEntity c){c.id=java.util.UUID.randomUUID();if(actor instanceof Player player)c.owner=player.getUUID();c.scenes=new CinemaSceneBank();c.resetLightTransition();c.sync();}}
 protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult hit){var action=PhysicalPanelControls.cinemaHit(s,p,hit,actor.isShiftKeyDown());
  if(action==PhysicalPanelLayout.Action.INVALID)return InteractionResult.FAIL;
  if(!actor.getMainHandItem().isEmpty()||!actor.getOffhandItem().isEmpty())action=PhysicalPanelLayout.Action.GUI;
  if(actor instanceof ServerPlayer player&&l.getBlockEntity(p) instanceof CinemaControllerEntity c){
   if(action!=PhysicalPanelLayout.Action.GUI){if(!PhysicalPanelControls.actualClick(player,p,hit)||!PhysicalPanelControls.cinema(player,c,s,action,actor.isShiftKeyDown()))return InteractionResult.FAIL;}
   else player.openMenu(c,p);
  }return InteractionResult.sidedSuccess(l.isClientSide);}
 protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){super.onPlace(s,l,p,old,moving);if(!s.is(old.getBlock()))ru.custommusic.network.MediaNetworks.changed(l,p);}
 protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock()))ru.custommusic.network.MediaNetworks.changed(l,p);super.onRemove(s,l,p,next,moving);}
 public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide?null:createTickerHelper(t,CustomMusic.CINEMA_ENTITY.get(),(level,pos,state,entity)->{if(level.getGameTime()%10==0)CinemaControllerEntity.tick(level,pos,state,entity);});}
}
