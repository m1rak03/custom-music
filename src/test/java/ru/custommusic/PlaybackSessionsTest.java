package ru.custommusic;

import ru.custommusic.client.PlaybackSessions;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class PlaybackSessionsTest {
    @Test void twoPlayersRemainAudibleSimultaneously() {
        List<Object> stopped = new ArrayList<>();
        PlaybackSessions<String, Object> registry = new PlaybackSessions<>(stopped::add);
        Object left = registry.ensure("left block", "song A", 1, Object::new);
        Object right = registry.ensure("right block", "song B", 1, Object::new);
        registry.retain(Set.of("left block", "right block"));
        assertEquals(2, registry.size()); assertNotSame(left, right); assertTrue(stopped.isEmpty());
    }
    @Test void sameFileInDifferentBlocksStillHasTwoVoices() {
        PlaybackSessions<String, Object> registry = new PlaybackSessions<>(v -> {});
        assertNotSame(registry.ensure("a", "same UUID", 0, Object::new), registry.ensure("b", "same UUID", 0, Object::new));
    }
    @Test void pauseOrUnloadStopsOnlyItsOwnVoice() {
        List<Object> stopped = new ArrayList<>();
        PlaybackSessions<String, Object> registry = new PlaybackSessions<>(stopped::add);
        Object a = registry.ensure("a", "song", 1, Object::new), b = registry.ensure("b", "other", 1, Object::new);
        registry.retain(Set.of("b"));
        assertEquals(List.of(a), stopped);
        assertSame(b, registry.ensure("b", "other", 1, Object::new));
    }
    @Test void seekReplacesOnlyOneSourceAndMixerDoesNotRestartIt() {
        List<Object> stopped = new ArrayList<>();
        PlaybackSessions<String, Object> registry = new PlaybackSessions<>(stopped::add);
        Object a = registry.ensure("a", "song", 1, Object::new), b = registry.ensure("b", "other", 1, Object::new);
        assertSame(a, registry.ensure("a", "song", 1, Object::new));
        Object seeked = registry.ensure("a", "song", 2, Object::new);
        assertNotSame(a, seeked); assertEquals(List.of(a), stopped);
        assertSame(b, registry.ensure("b", "other", 1, Object::new));
    }
    @Test void disconnectDisposesEverySource() {
        List<Object> stopped = new ArrayList<>();
        PlaybackSessions<Integer, Object> registry = new PlaybackSessions<>(stopped::add);
        for (int i = 0; i < 20; i++) registry.ensure(i, "music", 1, Object::new);
        assertEquals(20, registry.size()); registry.clear();
        assertEquals(20, stopped.size()); assertEquals(0, registry.size());
    }
}
