package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.BlockHitResult;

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
    @Override protected BlockState mirror(BlockState s,Mirror m){return rotate(s,m.getRotation(s.getValue(FACING)));}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new WirelessEntity(p,s);}
    @Override public void setPlacedBy(Level l,BlockPos p,BlockState s,LivingEntity placer,ItemStack stack){
        super.setPlacedBy(l,p,s,placer,stack);if(!l.isClientSide&&placer instanceof Player player&&l.getBlockEntity(p) instanceof WirelessEntity w){w.owner=player.getUUID();w.sync();}
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
        return l.isClientSide?null:createTickerHelper(type,CustomMusic.WIRELESS_ENTITY.get(),(level,pos,state,w)->{if(level.getGameTime()%5==0)w.refreshPanel();});
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){
        if(l.isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer sp)||!EquipmentPanelAccess.near(player,l,p)||!(l.getBlockEntity(p) instanceof WirelessEntity w)
            ||!EquipmentPanelAccess.current(player,l,p,s,w)||!w.allowed(player))return InteractionResult.FAIL;
        var kind=w.transmitter()?EquipmentPanelLayout.Kind.TRANSMITTER:EquipmentPanelLayout.Kind.RECEIVER;
        var action=EquipmentPanelAccess.action(kind,s,p,player,hit);
        Component message=null;
        switch(action){
            case INVALID->{return InteractionResult.FAIL;}
            case GUI->{sp.openMenu(w,p);return InteractionResult.sidedSuccess(false);}
            case RANGE_DOWN,RANGE_UP->{int before=w.range;w.range=Math.clamp(before+(action==EquipmentPanelLayout.Action.RANGE_DOWN?-16:16),1,128);
                if(before!=w.range)w.sync();message=Component.translatable("bluetooth.custommusic.range",w.range);}
            case TOGGLE_PAIR->{if(w.pairingOpen())w.closePairing();else w.openPairing();message=Component.translatable(w.pairingOpen()?"bluetooth.custommusic.discoverable":"bluetooth.custommusic.locked");}
            case STATUS->{w.refreshPanel();message=Component.translatable(w.bound==null?"wireless.custommusic.disconnected":
                ru.custommusic.network.AudioNetworks.hasWirelessLink(sp.serverLevel(),w)?"wireless.custommusic.connected":"wireless.custommusic.link_failed");}
            case UNLINK->{if(w.bound!=null){w.bound=null;w.sync();}message=Component.translatable("wireless.custommusic.disconnected");}
        }
        if(message!=null)sp.displayClientMessage(message,true);
        if(action!=EquipmentPanelLayout.Action.STATUS)l.playSound(null,p,SoundEvents.LEVER_CLICK,SoundSource.BLOCKS,.25f,1f);
        return InteractionResult.sidedSuccess(false);
    }
    @Override protected void onPlace(BlockState s,Level l,BlockPos p,BlockState old,boolean moving){super.onPlace(s,l,p,old,moving);if(!s.is(old.getBlock()))ru.custommusic.network.AudioNetworks.changed(l,p);}
    @Override protected void onRemove(BlockState s,Level l,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock()))ru.custommusic.network.AudioNetworks.changed(l,p);super.onRemove(s,l,p,next,moving);}
}
