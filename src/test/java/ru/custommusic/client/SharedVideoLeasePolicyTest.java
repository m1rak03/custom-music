package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SharedVideoLeasePolicyTest {
    @Test void admittedCommandErrorDoesNotInvalidateFreshPlayableState() {
        assertTrue(SharedVideoLeasePolicy.usable("synthetic-lease", true, 1_000, 2_000));
        assertFalse(SharedVideoLeasePolicy.usable("", true, 1_000, 2_000));
        assertFalse(SharedVideoLeasePolicy.usable("synthetic-lease", false, 1_000, 2_000));
        assertFalse(SharedVideoLeasePolicy.stale("synthetic-lease", "library", 1_000, 2_000));
        assertFalse(SharedVideoLeasePolicy.stale("synthetic-lease", "stale", 1_000, 2_000));
        assertTrue(SharedVideoLeasePolicy.stale("", "library", 1_000, 2_000));
        assertFalse(SharedVideoLeasePolicy.stale("", "", 1_000, 2_000));
    }

    @Test void expiredStateCannotOpenOrKeepDecoderUntilRenewed() {
        assertTrue(SharedVideoLeasePolicy.usable("synthetic-lease", true, 1_000, 7_000));
        assertFalse(SharedVideoLeasePolicy.usable("synthetic-lease", true, 1_000, 7_001));
        assertTrue(SharedVideoLeasePolicy.usable("synthetic-lease", true, 7_001, 7_001));
        assertFalse(SharedVideoLeasePolicy.fresh(10, 9));
    }

    @Test void rejectOldRevisionSolicitedReplyAndInitialUnsolicitedBroadcast() {
        assertFalse(SharedVideoLeasePolicy.accepts(false, 0, 100, 0, 99, 2));
        assertFalse(SharedVideoLeasePolicy.accepts(false, 0, 100, 0, 0, 2));
        assertTrue(SharedVideoLeasePolicy.accepts(false, 0, 100, 0, 100, 2));
        assertFalse(SharedVideoLeasePolicy.accepts(true, 2, 100, 120, 119, 3));
        assertFalse(SharedVideoLeasePolicy.accepts(true, 2, 100, 120, 121, 1));
        assertTrue(SharedVideoLeasePolicy.accepts(true, 2, 100, 120, 0, 2));
        assertTrue(SharedVideoLeasePolicy.accepts(true, 2, 100, 120, 121, 3));
    }
}
