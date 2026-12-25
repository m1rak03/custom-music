package ru.custommusic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;

/** Retired block IDs from existing worlds. Decorative only; no audio route, pairing, menu or recurring ticker. */
public final class WirelessBlock extends BaseEntityBlock {
    public static final MapCodec<WirelessBlock> CODEC=simpleCodec(WirelessBlock::new);
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public static final IntegerProperty PANEL_STATE=IntegerProperty.create("panel_state",0,2);
    public static final IntegerProperty RANGE_STEP=IntegerProperty.create("range_step",1,8);
    public WirelessBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(PANEL_STATE,0).setValue(RANGE_STEP,4));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,PANEL_STATE,RANGE_STEP);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return s.setValue(FACING,m.getRotation(s.getValue(FACING)));}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new WirelessEntity(p,s);}
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){return InteractionResult.PASS;}
    @Override protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){
        super.onPlace(s,l,p,old,moving);
        // One deferred visual cleanup, even for an old lit model placed by a structure.
        if(l instanceof ServerLevel server&&(!s.is(old.getBlock())||s.getValue(PANEL_STATE)!=0))server.scheduleTick(p,this,1);
    }
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource random){
        if(!l.hasChunkAt(p)||l.getBlockState(p)!=s)return;
        if(s.getValue(PANEL_STATE)!=0)l.setBlock(p,s.setValue(PANEL_STATE,0),3);
        for(var d:Direction.values())AudioCableBlock.removeRetiredArms(l,p.relative(d));
    }
}
