package ru.custommusic;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import ru.custommusic.ServerStorageNetwork.Asset;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Accessed only by the storage IO worker. A failed load must never enable writes. */
final class StorageCatalog {
    static final int MAX_FILES = 32768;
    private static final long MAX_BYTES = 32L * 1024 * 1024;
    private static final Gson JSON = new Gson();
    private final Path folder;
    private final Path index;
    private boolean ready;
    private final Map<UUID, Asset> unavailable = new HashMap<>();

    int reservedCount() { return unavailable.size(); }

    StorageCatalog(Path folder) {
        this.folder = folder;
        this.index = folder.resolve("catalog.json");
    }

    boolean ready() { return ready; }

    Map<UUID, Asset> load() throws IOException {
        ready = false;
        unavailable.clear();
        Files.createDirectories(folder);
        Map<UUID, Asset> entries = new HashMap<>();
        if (!Files.notExists(index, LinkOption.NOFOLLOW_LINKS)) {
            if (!Files.isRegularFile(index, LinkOption.NOFOLLOW_LINKS) || Files.size(index) > MAX_BYTES)
                throw new IOException("Invalid catalog file");
            Asset[] data;
            try {
                data = JSON.fromJson(Files.readString(index), Asset[].class);
            } catch (JsonParseException ex) {
                throw new IOException("Invalid storage JSON", ex);
            }
            if (data == null || data.length > MAX_FILES) throw new IOException("Invalid catalog size");
            for (Asset entry : data) {
                if (entry == null || entry.id() == null || entry.block() == null || entry.size() <= 0
                        || !ServerStorageNetwork.validName(entry.name()) || entries.containsKey(entry.id()) || unavailable.containsKey(entry.id()))
                    throw new IOException("Invalid or duplicate storage record");
                Path media = folder.resolve(entry.id() + ".media");
                if (!Files.isRegularFile(media, LinkOption.NOFOLLOW_LINKS) || Files.size(media) != entry.size())
                    unavailable.put(entry.id(), entry);
                else entries.put(entry.id(), entry);
            }
        }
        try (var files = Files.newDirectoryStream(folder, "*.part")) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                if (name.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}[.]part")
                        && Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) Files.deleteIfExists(file);
            }
        }
        ready = true;
        return entries;
    }

    void save(Collection<Asset> entries) throws IOException {
        if (!ready || entries.size() + unavailable.size() > MAX_FILES) throw new IOException("Storage unavailable or full");
        Path temp = Files.createTempFile(folder, "catalog-", ".tmp");
        try {
            var all = new ArrayList<>(entries);
            all.addAll(unavailable.values());
            Files.writeString(temp, JSON.toJson(all));
            if (Files.size(temp) > MAX_BYTES) throw new IOException("Catalog too large");
            Files.move(temp, index, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
