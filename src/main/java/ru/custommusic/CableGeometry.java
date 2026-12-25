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
    private static final double L=7.5,H=8.5;
    static {
        VoxelShape hub = Block.box(L,L,L,H,H,H);
        for (int mask=0; mask<64; mask++) {
            VoxelShape shape=hub;
            for (Direction d : DIRECTIONS) if ((mask & (1<<d.ordinal()))!=0)
                shape=Shapes.or(shape,switch(d) {
                    case DOWN  -> Block.box(L,0,L,H,L,H);
                    case UP    -> Block.box(L,H,L,H,16,H);
                    case NORTH -> Block.box(L,L,0,H,H,L);
                    case SOUTH -> Block.box(L,L,H,H,H,16);
                    case WEST  -> Block.box(0,L,L,L,H,H);
                    case EAST  -> Block.box(H,L,L,16,H,H);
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
