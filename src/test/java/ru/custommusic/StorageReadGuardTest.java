package ru.custommusic;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class StorageReadGuardTest {
    @Test void staleCompletionRechecksIdentityAndLiveRouteAcl(){
        var lifecycle=new Object();var player=new Object();var connection=new Object();var world=new Object();var endpoint=new Object();
        var guard=new StorageReadGuard(lifecycle,player,connection,world,endpoint);
        var allows=new AtomicBoolean(true);
        assertTrue(guard.sameSession(lifecycle,player,connection,world));
        assertTrue(guard.routeAllowed(endpoint,allows::get));
        assertFalse(guard.sameSession(lifecycle,player,connection,new Object()));
        assertFalse(guard.sameSession(lifecycle,new Object(),connection,world));
        assertFalse(guard.sameSession(lifecycle,player,new Object(),world));
        assertFalse(guard.sameSession(new Object(),player,connection,world));
        assertFalse(guard.routeAllowed(null,allows::get));
        assertFalse(guard.routeAllowed(new Object(),allows::get));
        allows.set(false);assertFalse(guard.routeAllowed(endpoint,allows::get));
    }

    @Test void textFieldEnvelopePreservesLegacyRequestsAndBoundsUpdatedReads(){
        var nonce=UUID.randomUUID();
        var meta=StorageReadProtocol.parse(StorageReadProtocol.request(nonce,true));
        var data=StorageReadProtocol.parse(StorageReadProtocol.request(nonce,false));
        assertEquals(0,meta.maxBytes());assertEquals(262144,data.maxBytes());
        assertEquals(nonce,meta.nonce());assertEquals("9|video/mp4",StorageReadProtocol.body(nonce,data.reply("9|video/mp4")).orElseThrow());
        assertTrue(StorageReadProtocol.body(UUID.randomUUID(),data.reply("9|video/mp4")).isEmpty());
        assertThrows(IllegalArgumentException.class,()->StorageReadProtocol.parse("metadata:bad-nonce"));
        assertEquals("old",StorageReadProtocol.parse("metadata").reply("old"));
        assertEquals(0,StorageReadProtocol.parse("metadata").maxBytes());
        assertEquals(262144,StorageReadProtocol.parse("range256").maxBytes());
        assertEquals(32768,StorageReadProtocol.parse("").maxBytes());
    }
}
