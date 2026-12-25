package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;
public final class ProjectionScreenBlock extends BaseEntityBlock {
 public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
 public ProjectionScreenBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
 protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(ProjectionScreenBlock::new);}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACING);}
 public BlockState getStateForPlacement(BlockPlaceContext c){Direction clicked=c.getClickedFace();var neighbour=c.getLevel().getBlockState(c.getClickedPos().relative(clicked.getOpposite()));if(neighbour.getBlock() instanceof ProjectionScreenBlock){Direction normal=neighbour.getValue(FACING);if(clicked.getAxis()!=normal.getAxis())return defaultBlockState().setValue(FACING,normal);}return defaultBlockState().setValue(FACING,clicked.getAxis().isHorizontal()?clicked:c.getHorizontalDirection().getOpposite());}
 protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
 protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return s.getValue(FACING).getAxis()==Direction.Axis.Z?Block.box(0,0,7.5,16,16,8.5):Block.box(7.5,0,0,8.5,16,16);}
 protected net.minecraft.world.InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,net.minecraft.world.entity.player.Player p,net.minecraft.world.phys.BlockHitResult h){return WallPhysicalControls.use(l,s,pos,p,h)?net.minecraft.world.InteractionResult.sidedSuccess(l.isClientSide):super.useWithoutItem(s,l,pos,p,h);}
 public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new ProjectionScreenEntity(p,s);}
 protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){super.onPlace(s,l,p,old,moving);ru.custommusic.network.ProjectionNetworks.changed(l,p);}
 protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock()))ru.custommusic.network.ProjectionNetworks.changed(l,p);super.onRemove(s,l,p,next,moving);}
}
