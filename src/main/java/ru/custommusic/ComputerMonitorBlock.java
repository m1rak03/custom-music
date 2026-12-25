package ru.custommusic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class ComputerMonitorBlock extends BaseEntityBlock {
    public static final BooleanProperty ON=BooleanProperty.create("on");
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public ComputerMonitorBlock(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(ON,false));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(ComputerMonitorBlock::new);}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,ON);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState s,Rotation r){return s.setValue(FACING,r.rotate(s.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext ctx){
        return s.getValue(FACING).getAxis()==Direction.Axis.Z?Block.box(1,0,5,15,15,11):Block.box(5,0,1,11,15,15);
    }
    @Override public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level l,BlockState s,net.minecraft.world.level.block.entity.BlockEntityType<T> type){
        return l.isClientSide?null:createTickerHelper(type,CustomMusic.COMPUTER_MONITOR_ENTITY.get(),(level,pos,state,m)->{if(level.getGameTime()%5==0)m.updatePower();});
    }
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new ComputerMonitorEntity(p,s);}
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity actor,ItemStack stack){
        super.setPlacedBy(l,p,s,actor,stack);
        if(!l.isClientSide&&l.getBlockEntity(p) instanceof ComputerMonitorEntity m)m.placed(actor instanceof Player pl?pl.getUUID():null);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player actor,BlockHitResult hit){
        if(actor instanceof ServerPlayer player&&l.getBlockEntity(p) instanceof ComputerMonitorEntity m && StationLinks.reach(player,m)){
            if(actor.isShiftKeyDown()){
                player.displayClientMessage(Component.translatable(m.bind(player)?"station.custommusic.paired":"station.custommusic.need_pair"),true);
            }else{
                var c=m.station();
                if(c==null&&StationLinks.bindAdjacent(player,m,false))c=m.station();
                if(c!=null&&StationLinks.reach(player,c)&&c.canView(player)){
                    ProgressionService.assembledStation(player,c,m);
                    // BE updates are batched; send the exact pair with the menu even on its first click.
                    var tower=c;player.openMenu(tower,buf->{buf.writeBlockPos(tower.getBlockPos());buf.writeUUID(tower.id);buf.writeUUID(m.id());buf.writeBlockPos(m.getBlockPos());});
                }
                else player.displayClientMessage(Component.translatable("station.custommusic.need_pair"),true);
            }
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){
        if(!l.isClientSide&&!s.is(next.getBlock())&&l.getBlockEntity(p) instanceof ComputerMonitorEntity m)StationLinks.detach(m);
        super.onRemove(s,l,p,next,moving);
    }
}
