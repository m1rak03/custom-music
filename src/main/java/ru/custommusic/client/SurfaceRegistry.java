package ru.custommusic.client;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** A native surface holds its owner strongly only while the surface is alive.
 * MCEF callbacks can arrive on non-Minecraft threads, hence concurrent access.
 */
final class SurfaceRegistry<K, V> {
    private final ConcurrentMap<K, V> owners = new ConcurrentHashMap<>();

    void bind(K surface, V owner) { owners.put(surface, owner); }
    V owner(K surface) { return owners.get(surface); }
    void unbind(K surface) { owners.remove(surface); }
    void unbindOwner(V owner) { owners.entrySet().removeIf(entry -> entry.getValue() == owner); }
    int size() { return owners.size(); }
}
