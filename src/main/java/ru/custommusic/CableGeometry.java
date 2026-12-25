package ru.custommusic;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.*;

/** Exactly matches the existing multipart model after its six rotations. Shared immutable shape table. */
final class CableGeometry {
    private CableGeometry() {}
    private static final VoxelShape[] SHAPES = new VoxelShape[64];
    private static final Direction[] DIRECTIONS = Direction.values();
    static {
        VoxelShape hub = Block.box(6.5,6.5,6.5,9.5,9.5,9.5);
        for (int mask=0; mask<64; mask++) {
            VoxelShape shape=hub;
            for (Direction d : DIRECTIONS) if ((mask & (1<<d.ordinal()))!=0)
                shape=Shapes.or(shape,switch(d) {
                    case DOWN  -> Block.box(7,0,7,9,6.5,9);
                    case UP    -> Block.box(7,9.5,7,9,16,9);
                    case NORTH -> Block.box(7,7,0,9,9,6.5);
                    case SOUTH -> Block.box(7,7,9.5,9,9,16);
                    case WEST  -> Block.box(0,7,7,6.5,9,9);
                    case EAST  -> Block.box(9.5,7,7,16,9,9);
                });
            SHAPES[mask]=shape;
        }
    }
    static VoxelShape forState(BlockState state, Map<Direction,BooleanProperty> ports) {
        int mask=0;
        for(Direction d:DIRECTIONS) if(state.getValue(ports.get(d))) mask|=1<<d.ordinal();
        return SHAPES[mask];
    }
}
