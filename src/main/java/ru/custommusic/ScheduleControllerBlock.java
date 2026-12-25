package ru.custommusic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

/** Inert former scheduler, retaining orientation, shape and saved ARMED property for compatibility. */
public final class ScheduleControllerBlock extends BaseEntityBlock {
    public static final BooleanProperty ARMED=BooleanProperty.create("armed");
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape BODY_COLLISION=Block.box(1,0,1,15,7,15);
    private static final java.util.EnumMap<Direction,VoxelShape> OUTLINES=new java.util.EnumMap<>(Direction.class);
    static {
        for(var f:Direction.Plane.HORIZONTAL){
            VoxelShape shape=Shapes.empty();
            // Exact static old item-model body, clock, hands, knob, switch and inert LED.
            for(double[] b:new double[][]{{1,0,1,15,4,15},{2,4,2,13,5,11},{7,5,4,8,5.25,8},{7,5,7,11,5.25,8},{3,4,12,5,6.5,14},{7,4,12,9,5.5,14},{11,4,12,13,5,14}}){
                shape=Shapes.or(shape,switch(f){
                    case WEST -> box(16-b[5],b[1],b[0],16-b[2],b[4],b[3]);
                    case NORTH -> box(16-b[3],b[1],16-b[5],16-b[0],b[4],16-b[2]);
                    case EAST -> box(b[2],b[1],16-b[3],b[5],b[4],16-b[0]);
                    default -> box(b[0],b[1],b[2],b[3],b[4],b[5]);
                });
            }OUTLINES.put(f,shape);
        }
    }
    public ScheduleControllerBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(ARMED,false).setValue(FACING,Direction.SOUTH));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(ScheduleControllerBlock::new);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(ARMED,FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext ctx){return OUTLINES.get(s.getValue(FACING));}
    @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext ctx){return BODY_COLLISION;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new ScheduleControllerEntity(p,s);}
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult hit){return InteractionResult.PASS;}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){return null;}
    @Override protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){
        super.onPlace(s,l,p,old,moving);
        if(l instanceof ServerLevel server&&s.getValue(ARMED))server.scheduleTick(p,this,1);
    }
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos p,RandomSource random){
        if(!l.hasChunkAt(p)||l.getBlockState(p)!=s||!s.getValue(ARMED))return;
        l.setBlock(p,s.setValue(ARMED,false),3);l.getChunkSource().getLightEngine().checkBlock(p);
    }
}
