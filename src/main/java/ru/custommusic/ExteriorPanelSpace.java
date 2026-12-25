package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;

/** A cable, plant or half slab is not an opaque wall. Let the depth buffer hide
 * only the portion it actually covers; don't remove the device's whole panel. */
public final class ExteriorPanelSpace {
    private ExteriorPanelSpace() {}
    public static boolean visible(Level level, BlockPos device, Direction side) {
        BlockPos adjacent = device.relative(side);
        if (!level.hasChunkAt(adjacent)) return false;
        var state = level.getBlockState(adjacent);
        return !(state.canOcclude() && state.isCollisionShapeFullBlock(level, adjacent));
    }
}
