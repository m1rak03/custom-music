package ru.custommusic;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** Operating a device immediately after placing it should not require an empty hotbar slot.
 * Only its own matching block item gets this exception, on non-sneaking default block use.
 * Vanilla retains item-first tool actions and sneak-to-place with a stack in hand. */
public final class ExteriorControlHand {
    private ExteriorControlHand() {}
    public static boolean canOperate(Player player,BlockState device) {
        var held=player.getMainHandItem();
        return held.isEmpty() || (!player.isShiftKeyDown() && held.is(device.getBlock().asItem()));
    }
}
