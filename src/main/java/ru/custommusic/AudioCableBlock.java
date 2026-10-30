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
    private boolean connects(BlockState state){return state.getBlock() instanceof ComputerBlock||state.getBlock() instanceof WirelessBlock||state.getBlock() instanceof AudioCableBlock||state.is(CustomMusic.PLAYER.get())||state.is(CustomMusic.RADIO.get())||state.getBlock() instanceof SpeakerBlock;}
    @Override public BlockState getStateForPlacement(BlockPlaceContext context){BlockState state=defaultBlockState();for(Direction d:Direction.values())state=state.setValue(CONNECTIONS.get(d),connects(context.getLevel().getBlockState(context.getClickedPos().relative(d))));return state;}
    @Override protected BlockState updateShape(BlockState state,Direction direction,BlockState neighbour,LevelAccessor level,BlockPos pos,BlockPos next){return state.setValue(CONNECTIONS.get(direction),connects(neighbour));}
    @Override protected void onPlace(BlockState state,Level level,BlockPos pos,BlockState old,boolean moving){super.onPlace(state,level,pos,old,moving);if(!state.is(old.getBlock()))AudioNetworks.changed(level,pos);}
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState next,boolean moving){if(!state.is(next.getBlock()))AudioNetworks.changed(level,pos);super.onRemove(state,level,pos,next,moving);}
    @Override protected VoxelShape getShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context){VoxelShape shape=box(6,6,6,10,10,10);for(Direction d:Direction.values())if(state.getValue(CONNECTIONS.get(d)))shape=Shapes.or(shape,switch(d){case DOWN->box(6,0,6,10,6,10);case UP->box(6,10,6,10,16,10);case NORTH->box(6,6,0,10,10,6);case SOUTH->box(6,6,10,10,10,16);case WEST->box(0,6,6,6,10,10);case EAST->box(10,6,6,16,10,10);});return shape;}
    @Override protected BlockState rotate(BlockState state,Rotation rotation){BlockState out=state;for(Direction d:Direction.values())out=out.setValue(CONNECTIONS.get(rotation.rotate(d)),state.getValue(CONNECTIONS.get(d)));return out;}
    @Override protected BlockState mirror(BlockState state,Mirror mirror){BlockState out=state;for(Direction d:Direction.values())out=out.setValue(CONNECTIONS.get(mirror.mirror(d)),state.getValue(CONNECTIONS.get(d)));return out;}
}
