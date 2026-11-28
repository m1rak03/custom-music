package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.client.CursorCapturePolicy.Recovery.*;

/** No native client required: verify transition decisions separately. */
class CursorCapturePolicyTest {
    @Test void healthyGameNeverGrabs() {
        var p = new CursorCapturePolicy();
        for (int i = 0; i < 1000; i++)
            assertEquals(NONE, p.sample(1_000_000L + i * 100_000_000L, true, true, true, true));
    }
    @Test void guiAndAltTabNeverGrab() {
        var p = new CursorCapturePolicy();
        for (int i = 0; i < 100; i++) {
            assertEquals(NONE, p.sample(i * 100_000_000L+1, false, true, false, false));
            assertEquals(NONE, p.sample(i * 100_000_000L+2, true, false, false, false));
        }
    }
    @Test void nativeCursorDesyncNeedsReleaseAndRegrab() {
        var p = new CursorCapturePolicy();
        assertEquals(NONE, p.sample(1_000_000_000L, true, true, true, true));
        assertEquals(NONE, p.sample(1_100_000_000L, true, true, true, false));
        assertEquals(NONE, p.sample(1_200_000_000L, true, true, true, false));
        assertEquals(RESYNC, p.sample(1_300_000_000L, true, true, true, false));
        assertEquals(NONE, p.sample(1_400_000_000L, true, true, true, false));
    }
    @Test void lostMouseHandlerFlagNeedsGrabOnly() {
        var p = new CursorCapturePolicy();
        p.sample(1_000_000_000L, true, true, true, true);
        assertEquals(NONE, p.sample(1_100_000_000L, true, true, false, false));
        assertEquals(NONE, p.sample(1_200_000_000L, true, true, false, false));
        assertEquals(GRAB, p.sample(1_300_000_000L, true, true, false, false));
    }
    @Test void retriesAreBoundedAndRenewedAfterStableRecovery() {
        var p = new CursorCapturePolicy();
        p.sample(1_000_000_000L,true,true,true,true);
        assertEquals(NONE, p.sample(1_100_000_000L,true,true,true,false));
        assertEquals(NONE, p.sample(1_200_000_000L,true,true,true,false));
        assertEquals(RESYNC, p.sample(1_300_000_000L,true,true,true,false));
        assertEquals(RESYNC, p.sample(2_900_000_000L,true,true,true,false));
        assertEquals(RESYNC, p.sample(4_500_000_000L,true,true,true,false));
        assertEquals(NONE, p.sample(6_100_000_000L,true,true,true,false));
        assertEquals(3, p.recoveries());
        p.sample(7_100_000_000L,true,true,true,true);
        p.sample(8_200_000_000L,true,true,true,true);
        assertEquals(0, p.recoveries());
        p.sample(8_300_000_000L,true,true,true,false);
        p.sample(8_400_000_000L,true,true,true,false);
        assertEquals(RESYNC, p.sample(8_500_000_000L,true,true,true,false));
    }
}
