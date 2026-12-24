package ru.custommusic.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Personal MRU: only fixed application IDs, never media, browser history, URLs or shortcut labels. */
final class RecentApplications {
    enum App { BROWSER, MUSIC, DEVICES, VIDEO, SETTINGS, FILES, SYSTEM, WEB_DISPLAY, GUIDE }
    static final int MAX = 6;
    private final Path file;
    private final List<App> apps = new ArrayList<>();
    private boolean error, readOnly;

    RecentApplications(Path file) {
        this.file = file;
        try {
            var root = DesktopLocalFile.read(file);
            if (root == null) return;
            var entries = root.getAsJsonArray("apps");
            if (entries.size() > MAX) throw new IOException("Too many recent applications");
            for (var entry : entries) {
                App app = App.valueOf(entry.getAsString());
                if (apps.contains(app)) throw new IOException("Duplicate application");
                apps.add(app);
            }
        } catch (IOException | RuntimeException ex) {
            apps.clear();
            error = readOnly = true;
        }
    }

    List<App> rows() { return List.copyOf(apps); }
    boolean hasError() { return error; }

    void opened(App app, boolean successfullyOpened) {
        if (!successfullyOpened || app == null || !apps.isEmpty() && apps.getFirst() == app) return;
        apps.remove(app);
        apps.addFirst(app);
        if (apps.size() > MAX) apps.removeLast();
        save();
    }

    void clear() {
        apps.clear();
        save();
    }

    private void save() {
        if (readOnly) return;
        var root = new JsonObject();
        root.addProperty("schema", 1);
        var entries = new JsonArray();
        apps.forEach(app -> entries.add(app.name()));
        root.add("apps", entries);
        try {
            DesktopLocalFile.replace(file, root);
            error = false;
        } catch (IOException | RuntimeException ex) {
            error = true; // Current screen can still use memory; do not claim disk success.
        }
    }
}
