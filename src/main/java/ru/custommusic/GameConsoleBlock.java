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

public final class GameConsoleBlock extends BaseEntityBlock {
 public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
 public static final BooleanProperty LIT=BlockStateProperties.LIT;
 private final boolean tower;
 public GameConsoleBlock(boolean tower,Properties p){super(p);this.tower=tower;registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(LIT,false));}
 protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(p->new GameConsoleBlock(tower,p));}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACING,LIT);}
 public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
 protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
 protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
  boolean z=s.getValue(FACING).getAxis()==Direction.Axis.Z;
  return tower?(z?Block.box(6,0,4,10,13,12):Block.box(4,0,6,12,13,10)):(z?Block.box(2,0,4,14,4,12):Block.box(4,0,2,12,4,14));
 }
 // FACING and legacy LIT remain valid even for worlds saved during the arcade build.
 public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new GameConsoleEntity(p,s);}
}
