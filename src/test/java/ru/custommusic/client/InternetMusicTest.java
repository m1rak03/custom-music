package ru.custommusic.client;

import com.google.gson.*;
import org.junit.jupiter.api.Test;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;

class InternetMusicTest {
    private static JsonObject json(String value) { return JsonParser.parseString(value).getAsJsonObject(); }
    private static final InternetMusic.JsonFetcher NO_NETWORK = uri -> { throw new AssertionError("Unexpected request: " + uri); };

    @Test void recognisesOfficialServiceDomains() {
        assertTrue(InternetMusic.service("https://open.spotify.com/track/abc?si=123"));
        assertTrue(InternetMusic.service("https://spotify.link/abc"));
        assertTrue(InternetMusic.service("https://music.yandex.ru/album/1/track/2"));
        assertTrue(InternetMusic.service("https://music.yandex.kz/album/1"));
        assertTrue(InternetMusic.service("HTTPS://OPEN.SPOTIFY.COM/track/abc"));
    }

    @Test void doesNotTreatLookalikeHostsAsOfficialServices() {
        assertFalse(InternetMusic.service("https://music.yandex.evil.example/album/1"));
        assertFalse(InternetMusic.service("https://open.spotify.com.evil.example/track/1"));
        assertFalse(InternetMusic.service("https://open.spotify.com@evil.example/track/1"));
        assertFalse(InternetMusic.service("not a URL"));
    }

    @Test void rejectsNonHttpAndCredentialUrls() {
        assertThrows(IllegalArgumentException.class, () -> InternetMusic.audioUri("file:///tmp/song.mp3"));
        assertThrows(IllegalArgumentException.class, () -> InternetMusic.audioUri("ftp://example.com/song.mp3"));
        assertThrows(IllegalArgumentException.class, () -> InternetMusic.audioUri("https://user:password@example.com/song.mp3"));
        assertThrows(IllegalArgumentException.class, () -> InternetMusic.audioUri("https:///song.mp3"));
    }

    @Test void directLinkKeepsItsQueryAndDoesNotGoThroughResolver() throws Exception {
        String url = "HTTPS://example.com/song.mp3?signature=abc%2Fdef&expires=1";
        var result = InternetMusic.searchWith(url, "https://resolver.example/search", NO_NETWORK);
        assertEquals(1, result.size()); assertEquals(url, result.getFirst().url()); assertFalse(result.getFirst().archive());
        assertEquals(url, InternetMusic.resolveWith(result.getFirst(), NO_NETWORK));
    }

    @Test void serviceLinkWithoutResolverExplainsExternalPlayer() {
        var error = assertThrows(IllegalArgumentException.class,
            () -> InternetMusic.searchWith("https://open.spotify.com/track/abc", "", NO_NETWORK));
        assertTrue(error.getMessage().contains("official player"));
    }

    @Test void resolverGetsServiceLinkAsOneEncodedQueryValue() throws Exception {
        AtomicReference<URI> request = new AtomicReference<>();
        String query = "https://music.yandex.ru/album/12/track/34?activeTab=track-list";
        var result = InternetMusic.searchWith(query, "http://localhost:8123/music?source=mine#docs", uri -> {
            request.set(uri);
            return json("{\"tracks\":[{\"title\":\"Song\",\"url\":\"https://cdn.example/song.mp3\"}]}");
        });
        assertEquals("source=mine&query=" + URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8), request.get().getRawQuery());
        assertNull(request.get().getFragment()); assertEquals("Song", result.getFirst().title());
    }

    @Test void titleSearchStaysInArchiveAudioCatalogue() throws Exception {
        AtomicReference<URI> request = new AtomicReference<>();
        var result = InternetMusic.searchWith("Лунная соната", "", uri -> {
            request.set(uri);
            return json("{\"response\":{\"docs\":[{\"identifier\":\"moonlight-1\",\"title\":[\"Лунная соната\"]},{\"identifier\":\"moonlight-2\"}]}}");
        });
        assertEquals("archive.org", request.get().getHost());
        String decoded = URLDecoder.decode(request.get().getRawQuery(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(decoded.contains("mediatype:audio AND format:MP3"));
        assertTrue(decoded.contains("Лунная соната"));
        assertEquals("Лунная соната", result.getFirst().title()); assertTrue(result.getFirst().archive());
        assertEquals("moonlight-2", result.get(1).title());
    }

    @Test void emptyAndPunctuationQueriesNeverRequestTheWholeCatalogue() {
        for (String query : new String[]{"", "   ", "!!!", "(){}*"})
            assertThrows(IllegalArgumentException.class, () -> InternetMusic.searchWith(query, "", NO_NETWORK));
    }

    @Test void archiveMetadataSkipsPrivateAndNonMp3FilesAndEncodesNestedPath() throws Exception {
        String resolved = InternetMusic.resolveWith(new InternetMusic.Track("Album", "album-id", true), uri -> {
            assertEquals("https://archive.org/metadata/album-id", uri.toString());
            return json("{\"files\":[{\"name\":\"cover.jpg\"},{\"name\":\"private.mp3\",\"private\":true},{\"name\":\"../escape.mp3\"},{\"name\":\"Disc 1/Track #2.MP3\"}]}");
        });
        assertEquals("https://archive.org/download/album-id/Disc%201/Track%20%232.MP3", resolved);
    }

    @Test void archiveWithoutMp3ProducesAUsefulFailure() {
        var error = assertThrows(IllegalArgumentException.class, () -> InternetMusic.resolveWith(
            new InternetMusic.Track("Album", "id", true), uri -> json("{\"files\":[{\"name\":\"song.flac\"}]}")));
        assertTrue(error.getMessage().contains("no available MP3"));
    }

    @Test void invalidArchiveIdentifierCannotChangeMetadataRequestPath() {
        assertThrows(IllegalArgumentException.class, () -> InternetMusic.resolveWith(
            new InternetMusic.Track("Album", "../private", true), NO_NETWORK));
    }

    @Test void malformedResolverResponseDoesNotBecomeAnEmptySuccessfulSearch() {
        assertThrows(IllegalArgumentException.class, () -> InternetMusic.resolverTracks(json("{\"wrong\":[]}")));
        assertThrows(IllegalArgumentException.class, () -> InternetMusic.resolverTracks(json("{\"tracks\":{}}")));
    }

    @Test void resolverCannotPassAServiceWebpageOffAsAudio() {
        assertThrows(IllegalArgumentException.class, () -> InternetMusic.resolverTracks(json(
            "{\"tracks\":[{\"title\":\"Song\",\"url\":\"https://open.spotify.com/track/a\"}]}")));
    }

    @Test void resolverSkipsIncompleteEntriesAndCapsVisibleResults() {
        JsonObject response = json("{\"tracks\":[null,{}, {\"title\":\"missing url\"}]}");
        JsonArray tracks = response.getAsJsonArray("tracks");
        for (int i = 0; i < 8; i++) tracks.add(json("{\"title\":\"Song " + i + "\",\"url\":\"https://cdn.example/" + i + ".mp3\"}"));
        assertEquals(5, InternetMusic.resolverTracks(response).size());
    }

    @Test void cancelInterruptsPendingWorkerAndDoesNotPublishItsResult() throws Exception {
        CountDownLatch started = new CountDownLatch(1), interrupted = new CountDownLatch(1);
        CompletableFuture<String> future = InternetMusic.async(() -> {
            started.countDown();
            try { new CountDownLatch(1).await(); return "stale result"; }
            catch (InterruptedException ex) { interrupted.countDown(); throw ex; }
        });
        assertTrue(started.await(3, TimeUnit.SECONDS));
        assertTrue(future.cancel(true)); assertTrue(interrupted.await(3, TimeUnit.SECONDS));
        assertTrue(future.isCancelled());
    }

    @Test void networkFailureCompletesFutureExceptionally() {
        CompletableFuture<String> future = InternetMusic.async(() -> { throw new java.io.IOException("HTTP 503"); });
        CompletionException error = assertThrows(CompletionException.class, future::join);
        assertInstanceOf(java.io.IOException.class, error.getCause());
    }
}
