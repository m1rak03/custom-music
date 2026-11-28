package ru.custommusic;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Ordered, bounded pairing list. Device IDs are public identifiers, not passwords. */
public final class HeadphonePairings {
    public static final int MAX_LISTENERS = 8;
    private final LinkedHashSet<UUID> entries = new LinkedHashSet<>();

    public boolean add(UUID id) {
        if (id == null || entries.contains(id) || entries.size() >= MAX_LISTENERS) return false;
        return entries.add(id);
    }
    public boolean remove(UUID id) { return id != null && entries.remove(id); }
    public boolean contains(UUID id) { return id != null && entries.contains(id); }
    public boolean isEmpty() { return entries.isEmpty(); }
    public int size() { return entries.size(); }
    public UUID first() { return entries.isEmpty() ? null : entries.iterator().next(); }
    public List<UUID> ids() { return List.copyOf(entries); }
    public void clear() { entries.clear(); }
    /** Import is also bounded, even if world NBT has been edited or corrupted. */
    public void load(Iterable<UUID> ids) {
        clear();
        if (ids == null) return;
        for (UUID id : ids) add(id);
    }
}
