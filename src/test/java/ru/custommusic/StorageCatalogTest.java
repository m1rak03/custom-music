package ru.custommusic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.ServerStorageNetwork.Asset;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class StorageCatalogTest {
    @TempDir Path folder;

    @Test void corruptIndexCannotBeReplaced() throws IOException {
        var index = folder.resolve("catalog.json");
        var catalog = new StorageCatalog(folder);
        for (String invalid : List.of("", "null", "[", "[null]", "[{}]")) {
            Files.writeString(index, invalid);
            assertThrows(IOException.class, catalog::load);
            assertThrows(IOException.class, () -> catalog.save(List.of()));
            assertEquals(invalid, Files.readString(index));
        }
    }

    @Test void missingMediaSurvivesSavingOtherFiles() throws IOException {
        var catalog = new StorageCatalog(folder);
        assertTrue(catalog.load().isEmpty());
        var id = UUID.randomUUID();
        var movie = new Asset(id, UUID.randomUUID(), UUID.randomUUID(), "Фильм.mp4", 3);
        catalog.save(List.of(movie));
        assertTrue(catalog.load().isEmpty());
        assertEquals(1, catalog.reservedCount());
        catalog.save(List.of());
        Files.write(folder.resolve(id + ".media"), new byte[3]);
        assertEquals(movie, new StorageCatalog(folder).load().get(id));
    }

    @Test void onlyAbandonedModUploadsAreRemoved() throws IOException {
        var owned = Files.createFile(folder.resolve(UUID.randomUUID() + ".part"));
        var other = Files.createFile(folder.resolve("movie.part"));
        new StorageCatalog(folder).load();
        assertFalse(Files.exists(owned));
        assertTrue(Files.exists(other));
    }
}
