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
 public static final BooleanProperty SHUTTER_CLOSED=BooleanProperty.create("shutter_closed");
 public static int emission(BlockState state){return CinemaPhysicalGeometry.emission(state.getValue(LEVEL),state.getValue(SHUTTER_CLOSED));}
 public CinemaLightBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(LEVEL,0).setValue(SHUTTER_CLOSED,false));}
 protected MapCodec<? extends Block> codec(){return simpleCodec(CinemaLightBlock::new);}
 protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(LEVEL,SHUTTER_CLOSED);}
 public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(LEVEL,c.getLevel().getBestNeighborSignal(c.getClickedPos()));}
 protected net.minecraft.world.InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,net.minecraft.world.entity.player.Player actor,net.minecraft.world.phys.BlockHitResult h){
   if(l instanceof net.minecraft.server.level.ServerLevel server&&actor instanceof net.minecraft.server.level.ServerPlayer player){
     var r=CinemaPhysicalUse.shutter(server,p,s,player,h);
     if(r==CinemaPhysicalUse.Result.DENIED)return net.minecraft.world.InteractionResult.FAIL;
     if(r!=CinemaPhysicalUse.Result.PASS)return net.minecraft.world.InteractionResult.sidedSuccess(false);
   }else if(l.isClientSide&&actor.getMainHandItem().isEmpty()&&actor.getOffhandItem().isEmpty()&&h!=null&&h.getDirection()!=null){
     var q=h.getLocation();if(CinemaPhysicalGeometry.latch(h.getDirection().name(),q.x-p.getX(),q.y-p.getY(),q.z-p.getZ()))return net.minecraft.world.InteractionResult.sidedSuccess(true);
   }return super.useWithoutItem(s,l,p,actor,h);
 }
 protected void neighborChanged(BlockState s,Level l,BlockPos p,Block block,BlockPos from,boolean moving){if(!l.isClientSide){int power=l.getBestNeighborSignal(p);if(power!=s.getValue(LEVEL))l.setBlock(p,s.setValue(LEVEL,power),3);}}
}
