package ru.custommusic;

import net.minecraft.nbt.*;

/** Save compatibility for old inactive modular workstations. No live lookup, pairing or routing. */
final class StationLinks {
    private StationLinks(){}
    static StationBinding read(CompoundTag t){
        return t.hasUUID("StationPeer")&&t.contains("StationPosition",Tag.TAG_LONG)?new StationBinding(t.getUUID("StationPeer"),t.getLong("StationPosition")):null;
    }
    static void save(CompoundTag t,StationBinding p){if(p!=null){t.putUUID("StationPeer",p.id());t.putLong("StationPosition",p.position());}}
    static void strip(CompoundTag t){t.remove("StationPeer");t.remove("StationPosition");}
}
