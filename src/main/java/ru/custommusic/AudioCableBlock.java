package ru.custommusic;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.shapes.*;
import ru.custommusic.network.AudioNetworks;
import java.util.*;

public final class AudioCableBlock extends Block {
    public static final MapCodec<AudioCableBlock> CODEC=simpleCodec(AudioCableBlock::new);
    public static final Map<Direction,BooleanProperty> CONNECTIONS=Map.of(Direction.DOWN,BlockStateProperties.DOWN,Direction.UP,BlockStateProperties.UP,Direction.NORTH,BlockStateProperties.NORTH,Direction.SOUTH,BlockStateProperties.SOUTH,Direction.WEST,BlockStateProperties.WEST,Direction.EAST,BlockStateProperties.EAST);
    public AudioCableBlock(Properties p){super(p);BlockState state=stateDefinition.any();for(var property:CONNECTIONS.values())state=state.setValue(property,false);registerDefaultState(state);}
    @Override protected MapCodec<? extends Block> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder){builder.add(CONNECTIONS.values().toArray(BooleanProperty[]::new));}
    private boolean connects(BlockState state){return state.is(CustomMusic.COMPUTER.get())||state.getBlock() instanceof AudioCableBlock||state.is(CustomMusic.PLAYER.get())||state.is(CustomMusic.RADIO.get())||state.getBlock() instanceof SpeakerBlock&&!AudioEquipment.of(state).retired();}
    /** One-shot saved blockstate migration used as either of the adjacent chunks loads.
     * Old decorative boxes must not show a misleading attached cable arm. */
    public static void removeRetiredArms(ServerLevel level,BlockPos p){
        if(!level.hasChunkAt(p))return;
        BlockState state=level.getBlockState(p),next=state;
        if(!(state.getBlock() instanceof AudioCableBlock))return;
        for(var d:Direction.values()){
            var prop=CONNECTIONS.get(d);var neighbor=p.relative(d);
            if(!state.getValue(prop)||!level.hasChunkAt(neighbor))continue;
            var other=level.getBlockState(neighbor);
            if(other.is(CustomMusic.TRANSMITTER.get())||other.is(CustomMusic.RECEIVER_BLOCK.get())||other.is(CustomMusic.COMPUTER_TOWER.get())||other.getBlock() instanceof SpeakerBlock&&AudioEquipment.of(other).retired())next=next.setValue(prop,false);
        }
        if(next!=state)level.setBlock(p,next,2);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){BlockState state=defaultBlockState();for(Direction d:Direction.values())state=state.setValue(CONNECTIONS.get(d),connects(context.getLevel().getBlockState(context.getClickedPos().relative(d))));return state;}
    @Override protected BlockState updateShape(BlockState state,Direction direction,BlockState neighbour,LevelAccessor level,BlockPos pos,BlockPos next){return state.setValue(CONNECTIONS.get(direction),connects(neighbour));}
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving){super.onPlace(state,level,pos,old,moving);if(!state.is(old.getBlock()))AudioNetworks.changed(level,pos);}
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){if(!state.is(next.getBlock()))AudioNetworks.changed(level,pos);super.onRemove(state,level,pos,next,moving);}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){return CableGeometry.forState(state,CONNECTIONS);}
    @Override protected BlockState rotate(BlockState state,Rotation rotation){BlockState out=state;for(Direction d:Direction.values())out=out.setValue(CONNECTIONS.get(rotation.rotate(d)),state.getValue(CONNECTIONS.get(d)));return out;}
    @Override protected BlockState mirror(BlockState state,Mirror mirror){BlockState out=state;for(Direction d:Direction.values())out=out.setValue(CONNECTIONS.get(mirror.mirror(d)),state.getValue(CONNECTIONS.get(d)));return out;}
}
