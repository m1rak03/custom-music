package ru.custommusic.client;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/** Public catalogue and explicit resolvers; service HTML is never treated as audio. */
public final class InternetMusic {
    public record Track(String title, String url, boolean archive) {}
    private static final int MAX_RESULTS = 5, MAX_JSON_BYTES = 4 * 1024 * 1024;
    private static final Set<String> SERVICE_HOSTS = Set.of("open.spotify.com", "spotify.link",
        "music.yandex.ru", "music.yandex.com", "music.yandex.kz", "music.yandex.by",
        "music.yandex.uz", "music.yandex.com.tr", "youtube.com", "www.youtube.com", "music.youtube.com",
        "youtu.be", "soundcloud.com", "www.soundcloud.com", "bandcamp.com");
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20))
        .followRedirects(HttpClient.Redirect.NORMAL).build();
    private static final ExecutorService IO = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "CustomMusic internet"); t.setDaemon(true); return t;
    });
    @FunctionalInterface interface JsonFetcher { JsonObject get(URI uri) throws Exception; }
    private static String enc(String value) { return URLEncoder.encode(value, StandardCharsets.UTF_8); }

    static URI audioUri(String value) {
        if (value == null || value.length() > 8192) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m080"));
        final URI uri;
        try { uri = URI.create(value.trim()); }
        catch (IllegalArgumentException ex) { throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m081")); }
        if (uri.getHost() == null || uri.getUserInfo() != null
            || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme())))
            throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m082"));
        return uri;
    }

    public static boolean service(String value) {
        try { return SERVICE_HOSTS.contains(audioUri(value).getHost().toLowerCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { return false; }
    }

    private static JsonObject json(URI uri) throws Exception {
        var response = HTTP.send(HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
            .header("User-Agent", "CustomMusic/1.2.0").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m083") + response.statusCode());
            byte[] bytes = body.readNBytes(MAX_JSON_BYTES + 1);
            if (bytes.length > MAX_JSON_BYTES) throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m084"));
            JsonElement parsed = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m085"));
            return parsed.getAsJsonObject();
        }
    }

    /** Cancellation interrupts a pending HTTP request or removes a queued search. */
    static <T> CompletableFuture<T> async(Callable<T> action) {
        CompletableFuture<T> result = new CompletableFuture<>();
        Future<?> task = IO.submit(() -> {
            try { if (!result.isCancelled()) result.complete(action.call()); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); result.cancel(false); }
            catch (Exception ex) { result.completeExceptionally(ex); }
        });
        result.whenComplete((value, error) -> { if (result.isCancelled()) task.cancel(true); });
        return result;
    }

    public static CompletableFuture<List<Track>> search(String input) {
        return async(() -> {
            Path config = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath()
                .resolve("config/custommusic-internet.properties");
            Properties properties = new Properties();
            if (Files.exists(config)) try (Reader reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) { properties.load(reader); }
            return searchWith(input, properties.getProperty("resolver", "").trim(), InternetMusic::json);
        });
    }

    static List<Track> searchWith(String input, String resolver, JsonFetcher fetch) throws Exception {
        String query = input == null ? "" : input.trim();
        if (query.isEmpty()) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m086"));
        if (query.length() > 4096) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m087"));
        boolean link = query.matches("(?is)^[a-z][a-z0-9+.-]*://.*");
        // A configured resolver must not break direct MP3 URLs.
        if (link && !service(query)) return List.of(new Track(ru.custommusic.Texts.tr("legacy.custommusic.m088"), audioUri(query).toString(), false));
        if (resolver != null && !resolver.isBlank()) return resolverTracks(fetch.get(resolverUri(resolver, query)));
        if (service(query)) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m089"));
        String words = query.replaceAll("[^\\p{L}\\p{N} _-]", " ").replaceAll("\\s+", " ").trim();
        if (words.isEmpty()) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m090"));
        String q = "mediatype:audio AND format:MP3 AND (title:(" + words + "))";
        JsonObject response = fetch.get(URI.create("https://archive.org/advancedsearch.php?q=" + enc(q)
            + "&fl%5B%5D=identifier&fl%5B%5D=title&rows=5&output=json"));
        JsonObject body = object(response.get("response"), ru.custommusic.Texts.tr("legacy.custommusic.m091"));
        JsonArray docs = array(body.get("docs"), ru.custommusic.Texts.tr("legacy.custommusic.m092"));
        List<Track> out = new ArrayList<>();
        for (JsonElement el : docs) {
            if (!el.isJsonObject()) continue;
            JsonObject doc = el.getAsJsonObject();
            String id = scalar(doc.get("identifier"));
            if (id == null || !id.matches("[A-Za-z0-9_.-]+")) continue;
            String title = scalar(doc.get("title"));
            out.add(new Track(title(title == null ? id : title), id, true));
            if (out.size() == MAX_RESULTS) break;
        }
        return List.copyOf(out);
    }

    static URI resolverUri(String resolver, String query) {
        URI base = audioUri(resolver);
        String url = base.toString();
        int fragment = url.indexOf('#');
        if (fragment >= 0) url = url.substring(0, fragment);
        return URI.create(url + (base.getRawQuery() == null ? "?" : "&") + "query=" + enc(query));
    }

    static List<Track> resolverTracks(JsonObject response) {
        JsonArray tracks = array(response.get("tracks"), ru.custommusic.Texts.tr("legacy.custommusic.m093"));
        List<Track> out = new ArrayList<>();
        for (JsonElement el : tracks) {
            if (!el.isJsonObject()) continue;
            JsonObject track = el.getAsJsonObject();
            String name = scalar(track.get("title")), url = scalar(track.get("url"));
            if (name == null || name.isBlank() || url == null) continue;
            URI uri = audioUri(url);
            if (service(uri.toString())) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m094"));
            out.add(new Track(title(name), uri.toString(), false));
            if (out.size() == MAX_RESULTS) break;
        }
        return List.copyOf(out);
    }

    public static CompletableFuture<String> resolve(Track track) { return async(() -> resolveWith(track, InternetMusic::json)); }

    static String resolveWith(Track track, JsonFetcher fetch) throws Exception {
        if (track == null) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m095"));
        if (!track.archive()) {
            URI uri = audioUri(track.url());
            if (service(uri.toString())) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m096"));
            return uri.toString();
        }
        if (track.url() == null || !track.url().matches("[A-Za-z0-9_.-]+")) throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m097"));
        JsonArray files = array(fetch.get(URI.create("https://archive.org/metadata/" + enc(track.url()))).get("files"), ru.custommusic.Texts.tr("legacy.custommusic.m098"));
        for (JsonElement el : files) {
            if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            if (!el.isJsonObject()) continue;
            JsonObject file = el.getAsJsonObject();
            String name = scalar(file.get("name")), privateFlag = scalar(file.get("private"));
            if ("true".equalsIgnoreCase(privateFlag) || name == null || !name.toLowerCase(Locale.ROOT).endsWith(".mp3")) continue;
            if (name.startsWith("/") || Arrays.asList(name.split("/")).contains("..")) continue;
            String path = Arrays.stream(name.split("/", -1)).map(InternetMusic::enc).map(s -> s.replace("+", "%20"))
                .reduce((a, b) -> a + "/" + b).orElseThrow();
            return "https://archive.org/download/" + enc(track.url()) + "/" + path;
        }
        throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m099"));
    }

    private static String title(String value) { return value.substring(0, Math.min(200, value.length())); }
    private static String scalar(JsonElement value) {
        if (value == null || value.isJsonNull()) return null;
        if (value.isJsonArray()) return value.getAsJsonArray().isEmpty() ? null : scalar(value.getAsJsonArray().get(0));
        return value.isJsonPrimitive() ? value.getAsString() : null;
    }
    private static JsonArray array(JsonElement value, String message) {
        if (value == null || !value.isJsonArray()) throw new IllegalArgumentException(message);
        return value.getAsJsonArray();
    }
    private static JsonObject object(JsonElement value, String message) {
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException(message);
        return value.getAsJsonObject();
    }
}
