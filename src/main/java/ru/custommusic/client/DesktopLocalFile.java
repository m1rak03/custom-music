package ru.custommusic.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.UUID;

/** Bounded, local, app-only records. A missing world identity never shares a fallback file. */
final class DesktopLocalFile {
    private static final int MAX_BYTES = 16384;
    private DesktopLocalFile() {}

    static Path scoped(Path directory, String world, String dimension, UUID player, UUID computer) {
        if (world == null || world.isBlank() || dimension == null || dimension.isBlank()
                || player == null || computer == null) return null;
        String key = UUID.nameUUIDFromBytes(("cm-desktop-v1\0" + world + "\0" + dimension
            + "\0" + player + "\0" + computer).getBytes(StandardCharsets.UTF_8)).toString();
        return directory.resolve(key + ".json");
    }

    /** Missing file means defaults; malformed or unreadable file throws. */
    static JsonObject read(Path file) throws IOException {
        if (file == null || Files.notExists(file)) return null;
        try (var input = Files.newInputStream(file)) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw new IOException("Desktop data exceeds limit");
            var root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            var schema = root.getAsJsonPrimitive("schema");
            if (schema == null || !schema.isNumber() || !"1".equals(schema.getAsString()))
                throw new IOException("Unsupported desktop data version");
            return root;
        }
    }

    static void replace(Path file, JsonObject root) throws IOException {
        if (file == null) return;
        byte[] data = root.toString().getBytes(StandardCharsets.UTF_8);
        if (data.length > MAX_BYTES) throw new IOException("Desktop data exceeds limit");
        Path parent = file.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Path temp = Files.createTempFile(parent, "desktop-", ".tmp");
        try {
            Files.write(temp, data);
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
