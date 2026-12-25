package ru.custommusic.console;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConsoleRegistryTest {
    @Test void allThreeRegisteredGamesInstantiateAndKeepTheirOwnProgression() {
        var records = new ConsoleRecords();
        Class<?>[] classes = {SignalRally.class, RelayRunner.class, RelayWorkshop.class};
        for (int id = 0; id < classes.length; id++) {
            assertTrue(ConsoleGames.available(id), "game " + id + " must be available");
            var game = ConsoleGames.open(id, records);
            assertNotNull(game);
            assertEquals(classes[id], game.getClass());
            assertEquals(3, game.stages());
            assertTrue(game.stageAvailable(0));
            assertFalse(game.stageAvailable(1));
            assertFalse(game.stageAvailable(2));
            game.tick(0);
            assertNotNull(ConsoleFrame.decode(game.frame().bytes()));
            assertEquals(id == 2, game.supportsTwoPlayers());
        }
        for (int id : new int[]{Integer.MIN_VALUE, -1, 3, Integer.MAX_VALUE}) {
            assertFalse(ConsoleGames.available(id));
            assertNull(ConsoleGames.open(id, records));
        }
    }
}
