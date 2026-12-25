package ru.custommusic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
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
    private static final VoxelShape SHAPE=Block.box(1,0,1,15,7,15);
    public ScheduleControllerBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(ARMED,false));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(ScheduleControllerBlock::new);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(ARMED);}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override protected VoxelShape getShape(BlockState s,net.minecraft.world.level.BlockGetter l,BlockPos p,CollisionContext ctx){return SHAPE;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new ScheduleControllerEntity(pos,state);}
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity actor,ItemStack stack){
        super.setPlacedBy(l,p,s,actor,stack);
        if(!l.isClientSide && l.getBlockEntity(p) instanceof ScheduleControllerEntity c)c.placed(actor instanceof ServerPlayer player?player.getUUID():null);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult hit){
        if(actor instanceof ServerPlayer player && l.getBlockEntity(p) instanceof ScheduleControllerEntity c && c.allow(player)){
            double x=(hit.getLocation().x-p.getX())*16,z=(hit.getLocation().z-p.getZ())*16;
            boolean top=hit.getDirection()==net.minecraft.core.Direction.UP&&z>=11.5&&z<=14.5;
            if(top&&x>=2.5&&x<=5.5) c.configure(player,player.isShiftKeyDown()?6:7); // ±100 game ticks
            else if(top&&x>=6.5&&x<=9.5) c.configure(player,s.getValue(ARMED)?3:2); // physical arm switch
            else player.openMenu(c,p);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
        return l.isClientSide?null:createTickerHelper(type,CustomMusic.SCHEDULE_ENTITY.get(),(level,pos,state,c)->c.tick(level.getDayTime()));
    }
}
