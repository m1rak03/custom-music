package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class ClientSessionScopeTest {
    // Equal "dimension" names are insufficient: the actual level objects can be different.
    record Level(String dimension) {}

    @Test void sameDimensionNewLevelDisposesExistingBindings() {
        var scope = new ClientSessionScope();
        Object first = new Level("overworld"), replacement = new Level("overworld"), connection = new Object();
        assertEquals(first, replacement);
        var sessions = new HashMap<UUID, String>();
        var id = UUID.randomUUID();
        Runnable release = sessions::clear;
        assertTrue(scope.enter(first, connection, release));
        sessions.put(id, "old lease");
        assertTrue(scope.enter(first, connection, release));
        assertEquals("old lease", sessions.get(id));
        assertTrue(scope.enter(replacement, connection, release));
        assertTrue(sessions.isEmpty(), "A copied device UUID cannot revive a previous level lease");
        sessions.put(id, "new lease");
        scope.unload(first, release);
        assertEquals("new lease", sessions.get(id), "Late old unload cannot tear down the new level");
    }

    @Test void unloadAndLogoutRetireOldPairEvenBeforeMinecraftFieldChanges() {
        var scope = new ClientSessionScope(); var held = new ArrayList<String>();
        Object level = new Level("overworld"), connection = new Object(), nextConnection = new Object();
        assertTrue(scope.enter(level, connection, held::clear));
        held.add("session");
        scope.unload(level, held::clear);
        assertTrue(held.isEmpty());
        assertFalse(scope.enter(level, connection, held::clear), "The unloaded level cannot accept another callback");
        assertTrue(scope.enter(level, nextConnection, held::clear));
        held.add("reconnected");
        scope.logout(held::clear);
        assertTrue(held.isEmpty());
        assertFalse(scope.enter(level, nextConnection, held::clear));
        assertTrue(scope.enter(new Level("overworld"), nextConnection, held::clear));
    }

    @Test void missingPlayerOrConnectionClearsMetadata() {
        var scope = new ClientSessionScope(); var held = new ArrayList<String>();
        Object level = new Object(), connection = new Object();
        assertTrue(scope.enter(level, connection, held::clear)); held.add("lease");
        assertFalse(scope.enter(null, connection, held::clear)); assertTrue(held.isEmpty());
        assertTrue(scope.enter(level, connection, held::clear)); held.add("lease2");
        assertFalse(scope.enter(level, null, held::clear)); assertTrue(held.isEmpty());
    }
    @Test void addressResponseMustBelongToRequestedCurrentPosition() {
        var scope = new ClientSessionScope();
        Object first = new Level("overworld"), next = new Level("overworld"), connection = new Object();
        assertTrue(scope.enter(first, connection, () -> {}));
        assertFalse(scope.accepts(first, connection, "anchor", "anchor", false), "No current WATCH was sent");
        assertTrue(scope.accepts(first, connection, "anchor", "anchor", true));
        assertFalse(scope.accepts(first, connection, "new anchor", "anchor", true), "Late old anchor lease");
        assertTrue(scope.enter(next, connection, () -> {}));
        assertFalse(scope.accepts(first, connection, "anchor", "anchor", true), "Same-dimension old level");
        assertTrue(scope.accepts(next, connection, "anchor", "anchor", true));
    }

}
