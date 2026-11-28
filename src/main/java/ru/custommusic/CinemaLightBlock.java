package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.item.context.BlockPlaceContext;
/** Actual variable light emission driven by redstone strength, not a client brightness overlay. */
public final class CinemaLightBlock extends Block {
 public static final IntegerProperty LEVEL=BlockStateProperties.POWER;
 public CinemaLightBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(LEVEL,0));}
 protected MapCodec<? extends Block> codec(){return simpleCodec(CinemaLightBlock::new);}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(LEVEL);}
 public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(LEVEL,c.getLevel().getBestNeighborSignal(c.getClickedPos()));}
 protected void neighborChanged(BlockState s,Level l,BlockPos p,Block block,BlockPos from,boolean moving){if(!l.isClientSide){int power=l.getBestNeighborSignal(p);if(power!=s.getValue(LEVEL))l.setBlock(p,s.setValue(LEVEL,power),3);}}
}
