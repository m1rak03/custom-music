package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
public class EngineeringBlock extends Block {
    public EngineeringBlock(Properties p) { super(p); }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer server) {
            server.openMenu(new SimpleMenuProvider((id, inv, p) -> new EngineeringMenu(id, inv, pos), Component.translatable("block.custommusic.engineering_table")), pos);
            if(server.containerMenu instanceof EngineeringMenu menu&&menu.pos.equals(pos))ProgressionService.observeTable(server,menu);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
