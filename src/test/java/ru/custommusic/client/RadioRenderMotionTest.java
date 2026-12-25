package ru.custommusic.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RadioRenderMotionTest {
    @Test void initializesFromActualStateWithoutFakeStartupMovement() {
        var motion = new RadioRenderMotion();
        var frame = motion.update(100, 25, 1080, true, true, 0b0101, 2);
        assertEquals(.25, frame.volume());
        assertEquals(1, frame.tuning());
        assertEquals(1, frame.rocker());
        assertEquals(1, frame.antenna());
        assertTrue(frame.playing());
        assertTrue(frame.occupied(0));
        assertFalse(frame.occupied(1));
        assertEquals(1, frame.key(2));
        assertEquals(0, frame.key(0));
    }

    @Test void smoothlyTracksCommittedTargetsAndActualIndicators() {
        var motion = new RadioRenderMotion();
        motion.update(0, 0, 875, false, false, 1, 0);
        var a = motion.update(1, 100, 1080, true, true, 0b1010, 3);
        assertTrue(a.playing());
        assertFalse(a.occupied(0));
        assertTrue(a.occupied(3));
        assertEquals(3, a.selected());
        for (double value : new double[]{a.volume(), a.tuning(), a.rocker(), a.antenna(), a.key(3), a.key(0)}) {
            assertTrue(value > 0 && value < 1);
        }
        var b = motion.update(2, 100, 1080, true, true, 0b1010, 3);
        assertTrue(b.volume() > a.volume());
        assertTrue(b.tuning() > a.tuning());
        assertTrue(b.antenna() > a.antenna());
        assertTrue(b.key(0) < a.key(0));
        assertTrue(b.key(3) > a.key(3));
        for(int tick = 3; tick < 40; tick++) b = motion.update(tick, 100, 1080, true, true, 0b1010, 3);
        assertEquals(1, b.antenna());
        assertEquals(1, b.volume());
        assertEquals(0, b.key(0));
        assertEquals(1, b.key(3));
    }

    @Test void noExtraProgressOnSameGameTimeAndReverseTargetsAreBounded() {
        var motion = new RadioRenderMotion();
        motion.update(0, 0, 875, false, false, 0, -1);
        var first = motion.update(1, 100, 1080, true, true, 1, 0);
        assertEquals(first, motion.update(1, 100, 1080, true, true, 1, 0));
        var reversed = motion.update(2, 0, 875, false, false, 0, -1);
        assertFalse(reversed.playing());
        assertFalse(reversed.occupied(0));
        assertTrue(reversed.volume() >= 0 && reversed.volume() < first.volume());
        assertTrue(reversed.tuning() >= 0 && reversed.tuning() < first.tuning());
        assertTrue(reversed.antenna() >= 0 && reversed.antenna() < first.antenna());
    }

    @Test void invalidRangesAndSelectionNeverCreateInvalidMotionOrOccupiedState() {
        var motion = new RadioRenderMotion();
        var frame = motion.update(0, -50, 9000, false, false, 0b11110000, 4);
        assertEquals(0, frame.volume());
        assertEquals(1, frame.tuning());
        assertEquals(0, frame.occupied());
        assertEquals(-1, frame.selected());
        assertEquals(0, frame.key(3));
        frame = motion.update(1, 900, -20, false, false, 2, 0);
        assertEquals(-1, frame.selected());
        assertFalse(frame.occupied(0));
        assertTrue(frame.occupied(1));
        assertThrows(IndexOutOfBoundsException.class, () -> motion.update(1, 0, 900, false, false, 0, -1).key(4));
    }

    @Test void longGapTimeResetAndNonFiniteClockSnapToActualState() {
        var motion = new RadioRenderMotion();
        motion.update(0, 0, 875, false, false, 0, -1);
        assertEquals(1, motion.update(22, 100, 1080, true, true, 1, 0).antenna());
        var reset = motion.update(1, 0, 875, false, false, 0, -1);
        assertEquals(0, reset.antenna());
        assertEquals(0, reset.rocker());
        assertEquals(1, motion.update(Double.NaN, 100, 1080, true, true, 8, 3).key(3));
        assertEquals(0, motion.update(3, 0, 875, false, false, 0, -1).key(3));
    }
}
