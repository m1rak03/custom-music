package ru.custommusic;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import ru.custommusic.console.ConsoleFrame;
/** Explicit port: existing display routes and workstation pairing stay independent. */
public interface ConsoleDisplayPort {
 BlockEntity consoleBlock();
 UUID consoleDisplayId();
 boolean consoleReady(ServerPlayer player);
 boolean consoleView(Player player);
 boolean claimConsole(GameConsoleEntity console);
 boolean claimedBy(GameConsoleEntity console);
 void releaseConsole(GameConsoleEntity console);
 ConsoleFrame consoleFrame();
}
