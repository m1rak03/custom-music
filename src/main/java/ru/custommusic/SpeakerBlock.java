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
        double[] b=switch(AudioEquipment.of(state)){case SMALL->new double[]{3,0,4,13,12,12};case HOME->new double[]{2,0,3,14,15,13};case WALL->new double[]{2,2,11,14,15,16};case OUTDOOR->new double[]{0,0,1,16,15,14};case CONCERT->new double[]{0,0,1,16,16,15};case ARRAY->new double[]{1,0,5,15,16,13};case SUB->new double[]{0,0,0,16,13,16};case AMPLIFIER->new double[]{1,0,2,15,7,14};case DJ->new double[]{0,0,1,16,6,15};case CONTROLLER->new double[]{1,0,1,15,13,15};};
        return switch(state.getValue(FACING)){case EAST->Block.box(16-b[5],b[1],b[0],16-b[2],b[4],b[3]);case SOUTH->Block.box(16-b[3],b[1],16-b[5],16-b[0],b[4],16-b[2]);case WEST->Block.box(b[2],b[1],16-b[3],b[5],b[4],16-b[0]);default->Block.box(b[0],b[1],b[2],b[3],b[4],b[5]);};
    }    @Override protected RenderShape getRenderShape(BlockState state){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new SpeakerEntity(pos,state);}
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,LivingEntity placer,ItemStack stack){super.setPlacedBy(level,pos,state,placer,stack);if(!level.isClientSide&&level.getBlockEntity(pos) instanceof SpeakerEntity speaker){speaker.resetPlacedOutputId();speaker.resetPlacedMediaRoute();speaker.cycleSource();}}
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit){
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
        if(level.getBlockEntity(pos) instanceof SpeakerEntity speaker)speaker.updateComparator();
    }
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving){super.onPlace(state,level,pos,old,moving);if(!state.is(old.getBlock())){ru.custommusic.network.AudioNetworks.changed(level,pos);ru.custommusic.network.MediaNetworks.changed(level,pos);}}    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){if(!state.is(next.getBlock())){ru.custommusic.network.AudioNetworks.changed(level,pos);ru.custommusic.network.MediaNetworks.changed(level,pos);}super.onRemove(state,level,pos,next,moving);}}
