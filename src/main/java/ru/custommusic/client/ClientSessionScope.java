package ru.custommusic.client;

import java.lang.ref.WeakReference;
import java.util.Objects;

/** The exact client level and connection own all local lease/session metadata. Main-thread only. */
final class ClientSessionScope {
    private Object level, connection;
    private WeakReference<Object> retiredLevel = new WeakReference<>(null), retiredConnection = new WeakReference<>(null);

    boolean enter(Object nextLevel, Object nextConnection, Runnable release) {
        if (nextLevel == null || nextConnection == null) {
            if (level != null) {
                level = connection = null;
                release.run();
            }
            return false;
        }
        // An unload/logout event can arrive before Minecraft clears its old fields.
        if (nextLevel == retiredLevel.get() && nextConnection == retiredConnection.get()) return false;
        if (nextLevel == level && nextConnection == connection) return true;
        retiredLevel.clear();
        retiredConnection.clear();
        level = nextLevel;
        connection = nextConnection;
        release.run();
        return true;
    }

    /** An address-bearing response must match the current world/connection and requested position. */
    boolean accepts(Object currentLevel, Object currentConnection, Object expectedPosition,
                    Object responsePosition, boolean requested) {
        return requested && currentLevel != null && currentConnection != null
            && level == currentLevel && connection == currentConnection
            && Objects.equals(expectedPosition, responsePosition);
    }

    void unload(Object removedLevel, Runnable release) {
        if (removedLevel != null && removedLevel == level) logout(release);
    }

    void logout(Runnable release) {
        if (level != null) {
            retiredLevel = new WeakReference<>(level);
            retiredConnection = new WeakReference<>(connection);
        }
        level = connection = null;
        release.run();
    }
}
