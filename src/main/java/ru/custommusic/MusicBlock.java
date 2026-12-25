package ru.custommusic;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public class MusicBlock extends BaseEntityBlock {
    public static final MapCodec<MusicBlock> CODEC = simpleCodec(p -> new MusicBlock(false, p));
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public final boolean writer;
    public MusicBlock(boolean writer, Properties properties) {
        super(properties); this.writer = writer;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite()); }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return rotate(state, mirror.getRotation(state.getValue(FACING))); }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state, net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        var drops=super.getDrops(state,params);
        if(state.is(CustomMusic.RADIO.get()) && params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY) instanceof MusicEntity entity)
            for(var item:drops) if(item.is(CustomMusic.RADIO_ITEM.get())){
                entity.saveToItem(item,params.getLevel().registryAccess());
                var data=item.get(DataComponents.BLOCK_ENTITY_DATA);
                if(data!=null){
                    var tag=data.copyTag();MusicEntity.discardPortablePresetBank(tag);
                    item.set(DataComponents.BLOCK_ENTITY_DATA,CustomData.of(tag));
                }
            }
        return drops;
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,net.minecraft.world.entity.LivingEntity placer,net.minecraft.world.item.ItemStack stack){
        super.setPlacedBy(level,pos,state,placer,stack);
        if(!level.isClientSide&&level.getBlockEntity(pos) instanceof MusicEntity entity)entity.resetRemotePlacementId();
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new MusicEntity(pos, state); }
    /**
     * Native server block-use policy: the normal vanilla use packet supplies the hit;
     * only the server resolves a panel action on its current loaded radio. The usual
     * vanilla reach/protection boundary still applies, plus the existing device/menu
     * range and identity check. No custom action packet or station address is accepted.
     */
    public static MusicEntity.PanelResult interactRadio(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(!state.is(CustomMusic.RADIO.get()))return MusicEntity.PanelResult.GUI;
        if(!(level instanceof ServerLevel server)||!(player instanceof ServerPlayer)||!player.isAlive()||player.isSpectator()
                ||player.level()!=level||!level.hasChunkAt(pos)||!server.mayInteract(player,pos))return MusicEntity.PanelResult.DENIED;
        var actual=level.getBlockState(pos);
        if(!actual.is(CustomMusic.RADIO.get())||actual.getValue(FACING)!=state.getValue(FACING)
                ||!(level.getBlockEntity(pos) instanceof MusicEntity radio)||radio.isRemoved()||radio.getLevel()!=level||!radio.radio()||!radio.stillValid(player))
            return MusicEntity.PanelResult.DENIED;
        if(!ExteriorControlHand.canOperate(player,actual))return MusicEntity.PanelResult.GUI;
        if(hit==null||hit.getType()!=HitResult.Type.BLOCK||!pos.equals(hit.getBlockPos())||hit.isInside()||hit.getDirection()==null||hit.getLocation()==null)return MusicEntity.PanelResult.DENIED;
        var location=hit.getLocation();
        var action=RadioPanelLayout.hit(RadioPanelLayout.Facing.valueOf(actual.getValue(FACING).name()),
                RadioPanelLayout.Face.valueOf(hit.getDirection().name()),
                location.x-pos.getX(),location.y-pos.getY(),location.z-pos.getZ(),player.isShiftKeyDown());
        return radio.applyRadioPanel(action);
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if(!level.isClientSide&&player instanceof ServerPlayer server){
            if(state.is(CustomMusic.RADIO.get())){
                var result=interactRadio(state,level,pos,player,hit);
                if(result!=MusicEntity.PanelResult.GUI){
                    if(result==MusicEntity.PanelResult.DENIED)return InteractionResult.FAIL;
                    if(level.getBlockEntity(pos) instanceof MusicEntity radio){
                        if(result.changed())level.playSound(null,pos,SoundEvents.LEVER_CLICK,SoundSource.BLOCKS,0.25f,1.0f);
                        Component feedback=panelFeedback(radio,result);
                        if(feedback!=null)server.displayClientMessage(feedback,true);
                    }
                    return InteractionResult.sidedSuccess(false);
                }
            }
            if((state.is(CustomMusic.WRITER.get())||state.is(CustomMusic.PLAYER.get()))&&level.getBlockEntity(pos) instanceof MusicEntity device){
                var r=WorkshopControls.interact(server.serverLevel(),state,pos,server,device,hit);
                if(r==WorkshopControls.Result.DENIED)return InteractionResult.FAIL;
                if(r!=WorkshopControls.Result.GUI){
                    Component feedback=switch(r){
                        case EMPTY,BLANK,RECORDED,PAUSE_FIRST->Component.translatable("workshop.custommusic."+r.name().toLowerCase(java.util.Locale.ROOT));
                        case PAUSED->Component.translatable("radio.panel.custommusic.paused");
                        case STOPPED->Component.translatable("storage.custommusic.stop");
                        case VOLUME->Component.translatable("radio.panel.custommusic.volume",device.volumePercent);
                        case SLOT->Component.translatable("workshop.custommusic.slot",device.selected+1);
                        default->null;};
                    if(feedback!=null)server.displayClientMessage(feedback,true);
                    return InteractionResult.sidedSuccess(false);
                }
            }
            if(level.getBlockEntity(pos) instanceof MusicEntity entity)server.openMenu(entity,pos);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    private static Component panelFeedback(MusicEntity e,MusicEntity.PanelResult result){
        String key="radio.panel.custommusic.";
        return switch(result){
            case VOLUME -> Component.translatable(key+"volume",e.volumePercent);
            case TUNED -> Component.literal("FM "+e.radioFrequency/10+"."+e.radioFrequency%10+" MHz");
            case POWER -> Component.translatable(key+(e.playing?"playing":"paused"));
            case PRESET_SAVED -> Component.translatable(key+"preset_saved",e.radioSelectedPreset()+1);
            case PRESET_RECALLED -> Component.translatable(key+"preset_selected",e.radioSelectedPreset()+1);
            case ANTENNA -> Component.translatable(key+(e.radioAntennaExtended()?"antenna_extended":"antenna_retracted"));
            case NO_STATION -> Component.translatable(key+"no_station");
            case EMPTY_PRESET -> Component.translatable(key+"empty_preset");
            case INVALID_PRESET -> Component.translatable(key+"preset_invalid");
            default -> null;
        };
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof MusicEntity entity) {
            if (!entity.radio()) Containers.dropContents(level, pos, entity);
        }
        if(!state.is(next.getBlock()))ru.custommusic.network.AudioNetworks.changed(level,pos);
        super.onRemove(state, level, pos, next, moving);
    }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, CustomMusic.ENTITY.get(), MusicEntity::tick);
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving){super.onPlace(state,level,pos,old,moving);if(!state.is(old.getBlock()))ru.custommusic.network.AudioNetworks.changed(level,pos);}}
