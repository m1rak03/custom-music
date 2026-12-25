package ru.custommusic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class ScheduleControllerBlock extends BaseEntityBlock {
    public static final BooleanProperty ARMED=BooleanProperty.create("armed");
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape BODY_COLLISION=Block.box(1,0,1,15,7,15);
    private static final java.util.EnumMap<Direction,VoxelShape> OUTLINES=new java.util.EnumMap<>(Direction.class);
    static {
        for(var d:Direction.Plane.HORIZONTAL){
            var f=SchedulePanelGeometry.Facing.valueOf(d.name());
            VoxelShape shape=Shapes.empty();
            for(double[] box:new double[][]{{1,0,1,15,4,15},{2,4,2,13,5,11},{3,4,12,5,6.5,14},{7,4,12,9,5.75,14},{11,4,12,13,5,14}}){
                var a=SchedulePanelGeometry.world(f,box[0],box[2]);var b=SchedulePanelGeometry.world(f,box[3],box[5]);
                shape=Shapes.or(shape,Block.box(Math.min(a.x(),b.x()),box[1],Math.min(a.z(),b.z()),Math.max(a.x(),b.x()),box[4],Math.max(a.z(),b.z())));
            }
            OUTLINES.put(d,shape);
        }
    }
    // SOUTH preserves the original orientation for old saves with no facing value.
    public ScheduleControllerBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(ARMED,false).setValue(FACING,Direction.SOUTH));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(ScheduleControllerBlock::new);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(ARMED,FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override protected VoxelShape getShape(BlockState s,net.minecraft.world.level.BlockGetter l,BlockPos p,CollisionContext ctx){return OUTLINES.get(s.getValue(FACING));}
    @Override protected VoxelShape getCollisionShape(BlockState s,net.minecraft.world.level.BlockGetter l,BlockPos p,CollisionContext ctx){return BODY_COLLISION;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new ScheduleControllerEntity(pos,state);}
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity actor,ItemStack stack){
        super.setPlacedBy(l,p,s,actor,stack);
        if(!l.isClientSide && l.getBlockEntity(p) instanceof ScheduleControllerEntity c)c.placed(actor instanceof ServerPlayer player?player.getUUID():null);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult hit){
        if(actor instanceof ServerPlayer player && l.getBlockEntity(p) instanceof ScheduleControllerEntity c && c.allow(player)){
            if(hit==null||hit.isInside()||!p.equals(hit.getBlockPos()))return InteractionResult.FAIL;
            var q=hit.getLocation();var side=SchedulePanelGeometry.Facing.valueOf(s.getValue(FACING).name());
            var button=SchedulePanelGeometry.hit(side,hit.getDirection().name(),(q.x-p.getX())*16,(q.y-p.getY())*16,(q.z-p.getZ())*16);
            if(button==SchedulePanelGeometry.Control.TIME) {
                if(c.configure(player,player.isShiftKeyDown()?6:7)){
                    int tick=c.value(0),minutes=(360+tick*60/1000)%1440;
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("schedule.custommusic.time",
                            String.format(java.util.Locale.ROOT,"%02d:%02d",minutes/60,minutes%60),tick),true);
                }
            }
            else if(button==SchedulePanelGeometry.Control.ARM)c.configure(player,s.getValue(ARMED)?3:2);
            else player.openMenu(c,p);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
        return l.isClientSide?null:createTickerHelper(type,CustomMusic.SCHEDULE_ENTITY.get(),(level,pos,state,c)->c.tick(level.getDayTime()));
    }
}
