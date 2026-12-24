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
    private static JsonArray storedArray(JsonObject root,String key){
        JsonElement value=root.get(key);
        return value!=null&&value.isJsonArray()?value.getAsJsonArray():new JsonArray();
    }
    private static String storedString(JsonObject row,String key){
        JsonElement value=row.get(key);
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isString())throw new IllegalArgumentException("profile row");
        return value.getAsString();
    }
    private void read() {
        final JsonObject root;
        try {
            if (!Files.isRegularFile(file) || Files.size(file) > 4_000_000) return;
            JsonElement parsed=JsonParser.parseString(Files.readString(file));
            if(!parsed.isJsonObject())return;
            root=parsed.getAsJsonObject();
        } catch(IOException|RuntimeException invalid){return;}
        // Recover independent preferences and rows. One malformed value
        // should not wipe valid history, bookmarks or playback settings.
        try{if(root.has("volume"))volume=Math.clamp(root.get("volume").getAsInt(),0,100);}catch(RuntimeException ignored){}
        try{if(root.has("zoom"))zoom=Math.clamp(root.get("zoom").getAsInt(),25,300);}catch(RuntimeException ignored){}
        JsonElement playback=root.get("backgroundPlayback");
        if(playback!=null&&playback.isJsonPrimitive()&&playback.getAsJsonPrimitive().isBoolean())backgroundPlayback=playback.getAsBoolean();
        for(var entry:storedArray(root,"history")){
            if(history.size()>=MAX_HISTORY)break;
            try{
                var v=entry.getAsJsonObject();
                String url=web(storedString(v,"url"));
                JsonElement time=v.get("time");
                if(url!=null&&time!=null&&time.isJsonPrimitive()&&time.getAsJsonPrimitive().isNumber())
                    history.add(new Visit(url,title(storedString(v,"title")),time.getAsLong()));
            }catch(RuntimeException ignored){}
        }
        for(var entry:storedArray(root,"bookmarks")){
            if(bookmarks.size()>=MAX_BOOKMARKS)break;
            try{
                var b=entry.getAsJsonObject();
                String url=web(storedString(b,"url"));
                if(url!=null&&!bookmarked(url))bookmarks.add(new Bookmark(url,title(storedString(b,"title"))));
            }catch(RuntimeException ignored){}
        }
        // Reading/recovery alone never overwrites the source profile.
        dirty=false;
    }
}
