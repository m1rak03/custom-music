package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;

public final class GameConsoleBlock extends BaseEntityBlock {
 public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
 private final boolean tower;
 public GameConsoleBlock(boolean tower,Properties p){super(p);this.tower=tower;registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
 protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(p->new GameConsoleBlock(tower,p));}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(FACING);}
 public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
 protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
 protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
 protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
 protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
  boolean z=s.getValue(FACING).getAxis()==Direction.Axis.Z;
  return tower?(z?Block.box(6,0,4,10,13,12):Block.box(4,0,6,12,13,10)):(z?Block.box(2,0,4,14,4,12):Block.box(4,0,2,12,4,14));
 }
 public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new GameConsoleEntity(p,s);}
 public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity actor,ItemStack stack){super.setPlacedBy(l,p,s,actor,stack);
  if(!l.isClientSide&&l.getBlockEntity(p) instanceof GameConsoleEntity c)c.placed(actor instanceof Player player?player.getUUID():null);
 }
 public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> t){return l.isClientSide?null:createTickerHelper(t,CustomMusic.GAME_CONSOLE_ENTITY.get(),(level,pos,state,c)->c.tick());}
}
