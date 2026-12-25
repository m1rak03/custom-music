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
public final class DisplayBlock extends BaseEntityBlock {
 public final DisplayType type;public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
 public DisplayBlock(DisplayType type,Properties p){super(p);this.type=type;registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
 protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(p->new DisplayBlock(type,p));}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACING);}
 public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
 protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
 protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return PhysicalPanelShapes.display(s.getValue(FACING),type);}
 protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return s.getValue(FACING).getAxis()==Direction.Axis.Z?Block.box(0,0,6,16,16,11):Block.box(6,0,0,11,16,16);}
 public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new DisplayEntity(p,s);}
 public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity actor,ItemStack stack){super.setPlacedBy(l,p,s,actor,stack);if(!l.isClientSide&&l.getBlockEntity(p) instanceof DisplayEntity e){e.id=java.util.UUID.randomUUID();e.owner=actor instanceof Player player?player.getUUID():null;e.resetPlacedMediaRoute();e.sync();}}
 protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult hit){var action=PhysicalPanelControls.displayHit(this,s,p,hit,actor.isShiftKeyDown());
  if(action==PhysicalPanelLayout.Action.INVALID)return InteractionResult.FAIL;
  if(!actor.getMainHandItem().isEmpty()||!actor.getOffhandItem().isEmpty())action=PhysicalPanelLayout.Action.GUI;
  if(actor instanceof ServerPlayer player&&l.getBlockEntity(p) instanceof DisplayEntity e){
   if(action!=PhysicalPanelLayout.Action.GUI){if(!PhysicalPanelControls.actualClick(player,p,hit)||!PhysicalPanelControls.display(player,e,s,action,actor.isShiftKeyDown()))return InteractionResult.FAIL;}
   else player.openMenu(e,p);
  }return InteractionResult.sidedSuccess(l.isClientSide);}
 protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){super.onPlace(s,l,p,old,moving);if(!s.is(old.getBlock()))ru.custommusic.network.MediaNetworks.changed(l,p);}
 protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock()))ru.custommusic.network.MediaNetworks.changed(l,p);super.onRemove(s,l,p,next,moving);}
}
