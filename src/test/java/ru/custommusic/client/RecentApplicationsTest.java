package ru.custommusic.client;

import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.client.RecentApplications.App.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;

class RecentApplicationsTest {
    @TempDir Path directory;

    @Test void recordsOnlySuccessfulExplicitLaunches() {
        var history = new RecentApplications(directory.resolve("apps.json"));
        history.opened(SETTINGS, false);
        assertEquals(List.of(), history.rows());
        history.opened(DEVICES, true);
        history.opened(FILES, true);
        history.opened(MUSIC, false);
        assertEquals(List.of(FILES, DEVICES), history.rows());
        history.opened(DEVICES, true);
        assertEquals(List.of(DEVICES, FILES), history.rows());
    }

    @Test void recentHistoryIsUniqueBoundedAndRestoredOnReopen() {
        Path file = directory.resolve("apps.json");
        var history = new RecentApplications(file);
        for (var app : RecentApplications.App.values()) history.opened(app, true);
        var expected = new ArrayList<>(List.of(RecentApplications.App.values()));
        Collections.reverse(expected);
        assertEquals(expected.subList(0, RecentApplications.MAX), history.rows());
        assertEquals(history.rows(), new RecentApplications(file).rows());
        assertThrows(UnsupportedOperationException.class, () -> history.rows().clear());
    }

    @Test void clearRemovesPersistedHistoryWithoutLaunchingAnything() {
        Path file = directory.resolve("apps.json");
        var history = new RecentApplications(file);
        history.opened(BROWSER, true);
        assertEquals(List.of(BROWSER), new RecentApplications(file).rows());
        history.clear();
        assertEquals(List.of(), new RecentApplications(file).rows());
    }

    @Test void perPlayerSaveDimensionAndComputerDoNotShareData() {
        UUID player = UUID.randomUUID(), pc = UUID.randomUUID();
        Path original = DesktopLocalFile.scoped(directory, "world/saves/первый", "minecraft:overworld", player, pc);
        new RecentApplications(original).opened(SETTINGS, true);
        assertEquals(List.of(SETTINGS), new RecentApplications(original).rows());
        for (Path other : List.of(
            DesktopLocalFile.scoped(directory, "world/saves/второй", "minecraft:overworld", player, pc),
            DesktopLocalFile.scoped(directory, "world/saves/первый", "minecraft:the_nether", player, pc),
            DesktopLocalFile.scoped(directory, "world/saves/первый", "minecraft:overworld", UUID.randomUUID(), pc),
            DesktopLocalFile.scoped(directory, "world/saves/первый", "minecraft:overworld", player, UUID.randomUUID()))) {
            assertNotEquals(original, other);
            assertEquals(List.of(), new RecentApplications(other).rows());
        }
        assertEquals(directory, original.getParent());
        assertFalse(original.toString().contains("world/saves"));
        assertNull(DesktopLocalFile.scoped(directory, "", "minecraft:overworld", player, pc));
        assertNull(DesktopLocalFile.scoped(directory, "world", "", player, pc));
    }

    @Test void unreadableOrForeignSchemaIsNeverOverwritten() throws Exception {
        Path file = directory.resolve("apps.json");
        for (String bad : List.of("{", "[]", "{\"schema\":42,\"apps\":[\"MUSIC\"]}", "{\"schema\":1,\"apps\":[\"https://private.example/file\"]}")) {
            Files.writeString(file, bad);
            var history = new RecentApplications(file);
            assertTrue(history.hasError());
            assertTrue(history.rows().isEmpty());
            history.opened(SETTINGS, true);
            history.clear();
            assertEquals(bad, Files.readString(file));
        }
    }

    @Test void fileNeverStoresPathsNamesOrUrlsAndCannotGrowUnbounded() throws Exception {
        Path file = directory.resolve("apps.json");
        for (int i = 0; i < 50; i++) new RecentApplications(file).opened(BROWSER, true);
        assertEquals(List.of(BROWSER), new RecentApplications(file).rows());
        assertTrue(Files.size(file) < 256);
        Files.writeString(file, "{\"schema\":1,\"apps\":[]}" + " ".repeat(32769));
        var history = new RecentApplications(file);
        assertTrue(history.hasError());
        assertTrue(history.rows().isEmpty());
    }

    @Test void unknownWorldAllowsOnlyScreenLocalMemory() {
        var history = new RecentApplications(null);
        history.opened(VIDEO, true);
        assertEquals(List.of(VIDEO), history.rows());
        assertFalse(history.hasError());
        assertEquals(List.of(), new RecentApplications(null).rows());
    }
}
