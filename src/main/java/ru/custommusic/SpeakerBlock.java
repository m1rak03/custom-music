package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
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
import net.minecraft.world.phys.shapes.*;

public final class SpeakerBlock extends BaseEntityBlock {
    public static final MapCodec<SpeakerBlock> CODEC=simpleCodec(SpeakerBlock::new);
    public static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    public SpeakerBlock(Properties properties){super(properties);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
    @Override protected MapCodec<? extends BaseEntityBlock> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(FACING);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){return defaultBlockState().setValue(FACING,context.getHorizontalDirection().getOpposite());}
    @Override protected BlockState rotate(BlockState state,Rotation r){return state.setValue(FACING,r.rotate(state.getValue(FACING)));}
    @Override protected BlockState mirror(BlockState state,Mirror m){return rotate(state,m.getRotation(state.getValue(FACING)));}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){
        return SpeakerCabinetShapes.get(AudioEquipment.of(state),state.getValue(FACING));
    }    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new SpeakerEntity(pos,state);}
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack){super.setPlacedBy(level,pos,state,placer,stack);if(!level.isClientSide&&level.getBlockEntity(pos) instanceof SpeakerEntity speaker&&!speaker.equipment().retired()){speaker.resetPlacedOutputId();speaker.resetPlacedMediaRoute();speaker.cycleSource();}}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
        if(AudioEquipment.of(state).retired())return InteractionResult.PASS;
        if(level instanceof net.minecraft.server.level.ServerLevel serverLevel&&player instanceof ServerPlayer server&&level.getBlockEntity(pos) instanceof SpeakerEntity speaker){
            var action=SpeakerFaceControls.interact(serverLevel,state,pos,server,speaker,hit);
            if(action==SpeakerFaceControls.Result.DENIED)return InteractionResult.FAIL;
            if(action==SpeakerFaceControls.Result.GUI){server.openMenu(speaker,pos);}
            else {
                net.minecraft.network.chat.Component label=switch(action){
                    case ENABLE->net.minecraft.network.chat.Component.translatable("speaker.custommusic."+(speaker.enabled?"on":"off"));
                    case VOLUME->net.minecraft.network.chat.Component.translatable("audio.custommusic.volume").append(": "+speaker.volumePercent+"%");
                    case BASS->net.minecraft.network.chat.Component.translatable("audio.custommusic.bass").append(": "+speaker.bassDb+" ").append(net.minecraft.network.chat.Component.translatable("unit.custommusic.db"));
                    default->null;
                };
                if(label!=null)server.displayClientMessage(label,true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override protected boolean hasAnalogOutputSignal(BlockState state){return AudioEquipment.of(state).emits();}
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos){
        return level.getBlockEntity(pos) instanceof SpeakerEntity speaker?speaker.redstoneOutput():0;
    }
    @Override protected void neighborChanged(BlockState state,Level level,BlockPos pos,Block block,BlockPos from,boolean moving){
        super.neighborChanged(state,level,pos,block,from,moving);
        if(!level.isClientSide&&level.getBlockEntity(pos) instanceof SpeakerEntity speaker)speaker.redstoneNeighborChanged();
    }
    @Override protected void tick(BlockState state,net.minecraft.server.level.ServerLevel level,BlockPos pos,net.minecraft.util.RandomSource random){
        if(AudioEquipment.of(state).retired()){
            for(var d:Direction.values()){
                AudioCableBlock.removeRetiredArms(level,pos.relative(d));
                MediaCableBlock.removeRetiredArms(level,pos.relative(d));
            }
            return;
        }
        if(level.getBlockEntity(pos) instanceof SpeakerEntity speaker)speaker.updateComparator();
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving){super.onPlace(state,level,pos,old,moving);if(!state.is(old.getBlock())){ru.custommusic.network.AudioNetworks.changed(level,pos);ru.custommusic.network.MediaNetworks.changed(level,pos);}}    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){if(!state.is(next.getBlock())){ru.custommusic.network.AudioNetworks.changed(level,pos);ru.custommusic.network.MediaNetworks.changed(level,pos);}super.onRemove(state,level,pos,next,moving);}}
