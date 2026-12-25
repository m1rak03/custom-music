package ru.custommusic.client;

import java.util.*;
import java.util.function.*;

/** A voice belongs to a block, not to the listener or to a music-file identifier. */
public final class PlaybackSessions<K, V> {
    private record Entry<V>(String track, int revision, V voice) {}
    private final Map<K, Entry<V>> entries = new HashMap<>();
    private final Consumer<V> dispose;
    public PlaybackSessions(Consumer<V> dispose) { this.dispose = dispose; }
    public V ensure(K key, String track, int revision, Supplier<V> create) {
        Entry<V> old = entries.get(key);
        if (old != null && (!old.track.equals(track) || old.revision != revision)) {
            entries.remove(key); dispose.accept(old.voice); old = null;
        }
        if (old == null) {
            old = new Entry<>(track, revision, create.get());
            entries.put(key, old);
        }
        return old.voice;
    }
    public void retain(Set<K> keys) {
        var it = entries.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            if (!keys.contains(entry.getKey())) { dispose.accept(entry.getValue().voice); it.remove(); }
        }
    }
    public void remove(K key) { Entry<V> old = entries.remove(key); if (old != null) dispose.accept(old.voice); }
    public boolean removeIf(K key,Predicate<V> exact) {
        Entry<V> old=entries.get(key);if(old==null||!exact.test(old.voice))return false;
        entries.remove(key);dispose.accept(old.voice);return true;
    }
    public void clear() { retain(Set.of()); }
    public void forEach(Consumer<V> action){for(var entry:entries.values())action.accept(entry.voice);}
    public int size() { return entries.size(); }
}
