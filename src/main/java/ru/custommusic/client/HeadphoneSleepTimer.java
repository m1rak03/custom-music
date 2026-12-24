package ru.custommusic.client;

import java.util.Objects;
import java.util.UUID;

/** Session-only, no networking/persistence. Times are monotonic milliseconds. */
final class HeadphoneSleepTimer {
    record Scope(Object world, Object player, Object wornStack, UUID headsetId) {
        Scope { Objects.requireNonNull(world); Objects.requireNonNull(player); Objects.requireNonNull(wornStack); Objects.requireNonNull(headsetId); }
    }
    static final int MAX_MINUTES = 240;
    private Scope owner;
    private long began, duration;
    private boolean sleeping;

    boolean start(Scope current, int minutes, long now) {
        if (current == null || minutes < 1 || minutes > MAX_MINUTES || !mayPlay(current, now)) return false;
        owner=current; began=now; duration=minutes*60_000L; sleeping=false;
        return true;
    }
    boolean cancel(Scope current,long now) {
        if (!matches(current) || sleeping || elapsed(now)>=duration) return false;
        reset(); return true;
    }
    boolean wake(Scope current) {
        if (!sleeping(current)) return false;
        reset(); return true;
    }
    boolean mayPlay(Scope current,long now) { return !matches(current) || (!sleeping && elapsed(now)<duration); }
    boolean sleeping(Scope current) { return matches(current) && sleeping; }
    long remaining(Scope current,long now) {
        return !matches(current) || sleeping ? 0 : (Math.max(0L,duration-elapsed(now))+999L)/1000L;
    }
    void tick(Scope current,long now,Runnable pausePersonal) {
        if (!matches(current)) { reset(); return; }
        if (!sleeping && elapsed(now)>=duration) { sleeping=true; pausePersonal.run(); }
    }
    private boolean matches(Scope current) { return owner!=null && owner.equals(current); }
    private long elapsed(long now) { return Math.max(0L,now-began); }
    void reset() { owner=null; began=0; duration=0; sleeping=false; }
}
