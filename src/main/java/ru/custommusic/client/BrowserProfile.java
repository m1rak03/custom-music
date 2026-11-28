package ru.custommusic.client;

import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.*;

/** Local browser preferences only. Never sent to the server or included in world saves. */
public final class BrowserProfile {
    public record Visit(String url, String title, long time) {}
    public record Bookmark(String url, String title) {}
    public static final int MAX_HISTORY = 1000, MAX_BOOKMARKS = 200;
    private final Path file;
    private final List<Visit> history = new ArrayList<>();
    private final List<Bookmark> bookmarks = new ArrayList<>();
    private int volume = 80, zoom = 100;
    private boolean backgroundPlayback = true;
    private boolean dirty;
    public BrowserProfile(Path file) { this.file = file; read(); }
    public int volume() { return volume; }
    public int zoom() { return zoom; }
    public boolean backgroundPlayback(){return backgroundPlayback;}
    public void backgroundPlayback(boolean value){backgroundPlayback=value;dirty=true;}
    public void volume(int value) { volume = Math.clamp(value, 0, 100); dirty = true; }
    public void zoom(int value) { zoom = Math.clamp(value, 25, 300); dirty = true; }
    public List<Visit> history() { return List.copyOf(history); }
    public List<Bookmark> bookmarks() { return List.copyOf(bookmarks); }
    static String web(String value) {
        if (value == null || !value.matches("(?i)^https?://.*")) return null;
        try { return BrowserScreenBridge.normalize(value); } catch (IllegalArgumentException e) { return null; }
    }
    private static String title(String value) { return value == null ? "" : value.substring(0, Math.min(256, value.length())).replaceAll("[\\p{Cntrl}]", ""); }
    public void visit(String url, String name) {
        url = web(url); if (url == null) return;
        if (!history.isEmpty() && history.getFirst().url().equals(url)) history.removeFirst();
        history.addFirst(new Visit(url, title(name), System.currentTimeMillis()));
        while (history.size() > MAX_HISTORY) history.removeLast();
        dirty = true;
    }
    public boolean bookmarked(String url) { return bookmarks.stream().anyMatch(b -> b.url().equals(url)); }
    public void toggleBookmark(String url, String name) {
        url = web(url); if (url == null) return;
        String target = url;
        if (!bookmarks.removeIf(b -> b.url().equals(target))) {
            if (bookmarks.size() >= MAX_BOOKMARKS) bookmarks.removeFirst();
            bookmarks.add(new Bookmark(url, title(name)));
        }
        dirty = true;
    }
    public void clearHistory() { history.clear(); dirty = true; }
    public void clearBookmarks() { bookmarks.clear(); dirty = true; }
    public void save() throws IOException {
        if (!dirty) return;
        JsonObject root = new JsonObject(); root.addProperty("version", 1); root.addProperty("volume", volume); root.addProperty("zoom", zoom); root.addProperty("backgroundPlayback", backgroundPlayback);
        Gson gson = new GsonBuilder().setPrettyPrinting().create(); root.add("history", gson.toJsonTree(history)); root.add("bookmarks", gson.toJsonTree(bookmarks));
        Files.createDirectories(file.toAbsolutePath().getParent()); Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, gson.toJson(root), StandardCharsets.UTF_8);
        try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
        dirty = false;
    }
    private void read() {
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > 4_000_000) return;
            JsonObject root = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            if (root.has("volume")) volume(root.get("volume").getAsInt()); if (root.has("zoom")) zoom(root.get("zoom").getAsInt()); if(root.has("backgroundPlayback")) backgroundPlayback=root.get("backgroundPlayback").getAsBoolean();
            if (root.has("history")) for (var entry : root.getAsJsonArray("history")) {
                var v = entry.getAsJsonObject(); String url = web(v.get("url").getAsString());
                if (url != null && history.size() < MAX_HISTORY) history.add(new Visit(url, title(v.get("title").getAsString()), v.get("time").getAsLong()));
            }
            if (root.has("bookmarks")) for (var entry : root.getAsJsonArray("bookmarks")) {
                var b = entry.getAsJsonObject(); String url = web(b.get("url").getAsString());
                if (url != null && !bookmarked(url) && bookmarks.size() < MAX_BOOKMARKS) bookmarks.add(new Bookmark(url, title(b.get("title").getAsString())));
            }
        } catch (IOException | RuntimeException e) { history.clear(); bookmarks.clear(); volume = 80; zoom = 100; }
        dirty = false;
    }
}
