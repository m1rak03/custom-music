package ru.custommusic;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.AdaptiveQualityPolicy.SECOND;
import ru.custommusic.AdaptiveQualityPolicy.Profile;
import ru.custommusic.AdaptiveQualityPolicy.Sample;

class AdaptiveQualityPolicyTest {
    private static final Profile HIGH = new Profile(1920, 1080, 60, 95);
    private static final Profile HD = new Profile(1920, 1080, 30, 85);
    private static final Profile BALANCED = new Profile(1280, 720, 30, 82);
    private static final Profile LOW = new Profile(854, 480, 20, 78);
    private static final Profile LOWER = new Profile(640, 360, 15, 65);
    private static final Profile MIN = new Profile(320, 180, 8, 50);
    private static final long BUDGET = 1_048_576;

    private static Sample bad(long at) {
        return sample(at, 12, 9, 4, 300_000, 25_000_000, 10_000_000);
    }

    private static Sample good(long at) {
        return sample(at, 10, 10, 0, 200_000, 30_000_000, 8_000_000);
    }

    private static Sample neutral(long at) {
        return sample(at, 10, 10, 1, 200_000, 30_000_000, 8_000_000);
    }

    private static Sample sample(long at, int captured, int encoded, int dropped, long bytes,
                                 long encode, long age) {
        return new Sample(at, SECOND, captured, encoded, dropped, bytes, encode, age, BUDGET);
    }

    private static Profile tick(AdaptiveQualityPolicy p, long second, boolean pressured) {
        return p.update(HIGH, true, pressured ? bad(second * SECOND) : good(second * SECOND));
    }

    private static void atMost(Profile lower, Profile upper) {
        assertTrue(lower.width() <= upper.width(), "width");
        assertTrue(lower.height() <= upper.height(), "height");
        assertTrue(lower.fps() <= upper.fps(), "fps");
        assertTrue(lower.quality() <= upper.quality(), "quality");
    }

    @Test void manualModeAndCustomCeilingsStayExact() {
        var policy = new AdaptiveQualityPolicy();
        var custom = new Profile(999, 181, 53, 42);
        assertNull(policy.effective());
        assertEquals(custom, policy.update(custom, false, null));
        for (int i = 1; i < 20; i++)
            assertEquals(custom, policy.update(custom, false, bad(i * SECOND)));
        assertEquals(SECOND / 53, custom.intervalNanos());
        assertThrows(IllegalArgumentException.class, () -> new Profile(319, 180, 5, 40));
        assertThrows(IllegalArgumentException.class, () -> new Profile(1920, 1081, 60, 95));
        assertThrows(IllegalArgumentException.class, () -> new Profile(1280, 720, 0, 82));
        assertThrows(IllegalArgumentException.class, () -> new Profile(1280, 720, 30, 96));
    }

    @Test void sustainedPressureUsesMonotonicLadderIncludingLowBudgetFallback() {
        var p = new AdaptiveQualityPolicy();
        assertEquals(HIGH, p.update(HIGH, true, null));
        assertEquals(HIGH, tick(p, 1, true));
        assertEquals(HD, tick(p, 2, true));
        assertEquals(HD, tick(p, 3, true));
        assertEquals(BALANCED, tick(p, 4, true));
        assertEquals(BALANCED, tick(p, 5, true));
        assertEquals(LOW, tick(p, 6, true));
        assertEquals(LOW, tick(p, 7, true));
        assertEquals(LOWER, tick(p, 8, true));
        assertEquals(LOWER, tick(p, 9, true));
        assertEquals(MIN, tick(p, 10, true));
        for (int i = 11; i < 100; i++) assertEquals(MIN, tick(p, i, true));
    }

    @Test void slowRecoveryNeverSkipsARungAndHasIndependentCooldown() {
        var p = new AdaptiveQualityPolicy();
        for (int i = 1; i <= 4; i++) tick(p, i, true);
        assertEquals(BALANCED, p.effective());
        // Five healthy samples insufficient until eight seconds from last switch.
        for (int i = 5; i < 12; i++) assertEquals(BALANCED, tick(p, i, false));
        assertEquals(HD, tick(p, 12, false));
        for (int i = 13; i < 20; i++) assertEquals(HD, tick(p, i, false));
        assertEquals(HIGH, tick(p, 20, false));
        assertEquals(HIGH, tick(p, 21, true));
        assertEquals(HD, tick(p, 22, true));
    }

    @Test void alternatingPressureAndHeadroomCannotOscillate() {
        var p = new AdaptiveQualityPolicy();
        for (int i = 1; i <= 1000; i++)
            assertEquals(HIGH, tick(p, i, i % 2 != 0));
        tick(p, 1001, true);
        tick(p, 1002, true);
        assertEquals(HD, p.effective());
        for (int i = 1003; i <= 2000; i++)
            assertEquals(HD, tick(p, i, i % 3 == 0));
    }

    @Test void stoppingOrUnchangedFramesNeverPromotesOrInventsHeadroom() {
        var p = new AdaptiveQualityPolicy();
        tick(p, 1, true);
        tick(p, 2, true);
        for (int i = 3; i < 50; i++) {
            Sample idle = i % 2 == 0
                    ? sample(i * SECOND, 0, 0, 0, 0, 0, 0)
                    : sample(i * SECOND, 1, 1, 0, 10_000, 3_000_000, 3_000_000);
            assertEquals(HD, p.update(HIGH, true, idle));
        }
        // A five-second window with five periodic unchanged refreshes is still 1 FPS.
        for (int i = 54; i <= 100; i += 5) {
            var sparse = new Sample(i * SECOND, 5 * SECOND, 5, 5, 0, 50_000,
                    15_000_000, 3_000_000, BUDGET);
            assertEquals(HD, p.update(HIGH, true, sparse));
        }
        assertEquals(HD, p.update(HIGH, true, null));
        for (int i = 1; i <= 100; i++) assertEquals(HD, p.update(HIGH, true, null));
    }

    @Test void eachLocalPressureSignalAndFailedEncodeCanDownshift() {
        // Independent causes: pending/replaced raw, high local byte demand,
        // costly encoder, old captured frame, and failed encode (0 successes).
        Sample[] signals = {
                bad(SECOND),
                sample(SECOND, 10, 10, 0, 900_000, 20_000_000, 5_000_000),
                sample(SECOND, 10, 10, 0, 200_000, 160_000_000, 5_000_000),
                sample(SECOND, 10, 10, 0, 200_000, 20_000_000, 40_000_000),
                sample(SECOND, 2, 0, 2, 0, 300_000_000, 0)
        };
        for (Sample one : signals) {
            var p = new AdaptiveQualityPolicy();
            assertEquals(HIGH, p.update(HIGH, true, one));
            var two = new Sample(2 * SECOND, SECOND, one.captured(), one.encoded(), one.dropped(),
                    one.encodedBytes(), one.encodeNanos(), one.maxFrameAgeNanos(), one.budgetBytesPerSecond());
            assertEquals(HD, p.update(HIGH, true, two), one.toString());
        }
    }

    @Test void noFakeDeliveryOrRecoveryForMarginalBudgetAndDrop() {
        var p = new AdaptiveQualityPolicy();
        tick(p, 1, true);
        tick(p, 2, true);
        // 70% local demand is neither pressure nor recovery; occasional drop
        // below 20% pressure threshold still blocks promotion.
        for (int i = 3; i < 25; i++) {
            Sample middle = i % 2 == 0
                    ? sample(i * SECOND, 10, 10, 0, 740_000, 30_000_000, 8_000_000)
                    : neutral(i * SECOND);
            assertEquals(HD, p.update(HIGH, true, middle));
        }
        // Local budget share changes independently of configured resolution.
        var q = new AdaptiveQualityPolicy();
        for (int i = 1; i <= 2; i++)
            q.update(HIGH, true, new Sample(i * SECOND, SECOND, 10, 10, 0,
                    200_000, 30_000_000, 8_000_000, BUDGET / 5));
        assertEquals(HD, q.effective());
    }

    @Test void rejectsInvalidOverlappingRepeatedAndGappedWindows() {
        var p = new AdaptiveQualityPolicy();
        assertEquals(HIGH, tick(p, 1, true));
        assertEquals(HIGH, tick(p, 1, true)); // replay
        assertEquals(HIGH, tick(p, 2, true));
        assertEquals(HIGH, p.update(HIGH, true, bad(2 * SECOND - 1))); // backward
        assertEquals(HIGH, tick(p, 3, true));
        // A whole unobserved second breaks consecutive evidence.
        assertEquals(HIGH, tick(p, 5, true));
        assertEquals(HIGH, p.update(HIGH, true,
                new Sample(5 * SECOND + SECOND / 2, SECOND, 10, 9, 3,
                        100_000, 0, 0, BUDGET))); // overlap
        assertEquals(HIGH, tick(p, 6, true));
        Sample[] invalid = {
                new Sample(7 * SECOND, 0, 10, 10, 8, 100_000, 0, 0, BUDGET),
                new Sample(7 * SECOND, 6 * SECOND, 10, 10, 8, 100_000, 0, 0, BUDGET),
                new Sample(7 * SECOND, SECOND, -1, 10, 8, 100_000, 0, 0, BUDGET),
                new Sample(7 * SECOND, SECOND, 10, -1, 8, 100_000, 0, 0, BUDGET),
                new Sample(7 * SECOND, SECOND, 10, 10, -1, 100_000, 0, 0, BUDGET),
                new Sample(7 * SECOND, SECOND, 10, 10, 8, -1, 0, 0, BUDGET),
                new Sample(7 * SECOND, SECOND, 10, 10, 8, Long.MAX_VALUE, 0, 0, BUDGET),
                new Sample(7 * SECOND, SECOND, 10, 10, 8, 100_000, -1, 0, BUDGET),
                new Sample(7 * SECOND, SECOND, 10, 10, 8, 100_000, 0, -1, BUDGET),
                new Sample(7 * SECOND, SECOND, 10, 10, 8, 100_000, 0, 0, 0),
                new Sample(7 * SECOND, SECOND, 10, 10, 8, 100_000, 0, 0, Long.MAX_VALUE),
                new Sample(7 * SECOND, SECOND, 10, 0, 8, 100_000, 0, 0, BUDGET),
                new Sample(7 * SECOND, SECOND, 10, 10, 8, 0, 0, 0, BUDGET)
        };
        for (Sample invalidWindow : invalid) assertEquals(HIGH, p.update(HIGH, true, invalidWindow));
        assertEquals(HIGH, tick(p, 7, true));
        assertEquals(HD, tick(p, 8, true));
    }

    @Test void monotonicSignedWrapAndCrossWindowCompletionAreSupported() {
        var p = new AdaptiveQualityPolicy();
        long start = Long.MAX_VALUE - SECOND / 2;
        // A queued previous window frame may finish after the boundary; no
        // encoded<=captured restriction in an asynchronous worker pipeline.
        Sample first = sample(start, 0, 1, 1, 50_000, 200_000_000, 250_000_000);
        Sample second = sample(start + SECOND, 0, 1, 1, 50_000, 200_000_000, 250_000_000);
        assertEquals(HIGH, p.update(HIGH, true, first));
        assertEquals(HD, p.update(HIGH, true, second));
        for (int i = 2; i <= 8; i++)
            assertEquals(HD, p.update(HIGH, true, good(start + i * SECOND)));
        assertEquals(HIGH, p.update(HIGH, true, good(start + 9 * SECOND)));
    }

    @Test void shortWindowsAtThresholdStillRespectWallClockCooldown() {
        var p = new AdaptiveQualityPolicy();
        // Nonoverlapping seconds; low pressure cannot release cap before 8s.
        tick(p, 1, true);
        tick(p, 2, true);
        for (long i = 3; i < 10; i++) assertEquals(HD, tick(p, i, false));
        assertEquals(HIGH, tick(p, 10, false));
    }

    @Test void settingsChangesAndSessionResetDiscardOldEvidence() {
        var p = new AdaptiveQualityPolicy();
        tick(p, 1, true);
        tick(p, 2, true);
        assertEquals(HD, p.effective());
        assertEquals(HIGH, p.update(HIGH, false, bad(3 * SECOND)));
        assertEquals(HIGH, p.update(HIGH, true, bad(4 * SECOND)));
        assertEquals(HIGH, tick(p, 5, true)); // stale sample from mode change discarded
        assertEquals(HD, tick(p, 6, true));
        assertEquals(BALANCED, p.update(BALANCED, true, bad(7 * SECOND)));
        assertEquals(BALANCED, p.update(BALANCED, true, bad(8 * SECOND)));
        assertEquals(LOW, p.update(BALANCED, true, bad(9 * SECOND)));
        p.reset();
        assertNull(p.effective());
        assertEquals(HIGH, p.update(HIGH, true, null));
        assertEquals(HIGH, tick(p, 1, true)); // independent source/clock epoch
    }

    @Test void deduplicatedClampedLadderNeverRaisesCustomComponentsOrSinksBelowBounds() {
        var random = new Random(4132);
        for (int i = 0; i < 1000; i++) {
            Profile ceiling = new Profile(320 + random.nextInt(1601), 180 + random.nextInt(901),
                    5 + random.nextInt(56), 40 + random.nextInt(56));
            var p = new AdaptiveQualityPolicy();
            Profile previous = p.update(ceiling, true, null);
            for (int s = 1; s <= 16; s++) {
                Profile next = p.update(ceiling, true, bad(s * SECOND));
                atMost(next, previous);
                atMost(next, ceiling);
                previous = next;
            }
            assertEquals(new Profile(Math.min(ceiling.width(), 320), Math.min(ceiling.height(), 180),
                    Math.min(ceiling.fps(), 8), Math.min(ceiling.quality(), 50)), p.effective());
            // Recovery one rung at a time, always bounded.
            for (int s = 17; s <= 75; s++) {
                Profile next = p.update(ceiling, true, good(s * SECOND));
                atMost(previous, next);
                atMost(next, ceiling);
                previous = next;
            }
            assertEquals(ceiling, p.effective());
        }
        var p = new AdaptiveQualityPolicy();
        var floor = new Profile(320, 180, 5, 40);
        for (int i = 1; i <= 20; i++) assertEquals(floor, p.update(floor, true, bad(i * SECOND)));
    }

    @Test void syntheticLongRunIsDeterministicWithNoOverflowAndBoundedTransitions() {
        var a = new AdaptiveQualityPolicy();
        var b = new AdaptiveQualityPolicy();
        var r = new Random(2026);
        Profile past = HIGH;
        long lastTransition = -100;
        int count = 0;
        for (int t = 1; t <= 100_000; t++) {
            // Deterministic bursty local overload, headroom or sparse idle.
            int epoch = t / 29 % 3;
            boolean pressure = epoch == 0 ? r.nextInt(10) != 0 : r.nextInt(10) == 0;
            Sample s = pressure ? bad(t * SECOND) : epoch == 2 ? good(t * SECOND)
                    : sample(t * SECOND, 0, 0, 0, 0, 0, 0);
            var one = a.update(HIGH, true, s);
            var two = b.update(HIGH, true, s);
            assertEquals(one, two);
            atMost(one, HIGH);
            if (!one.equals(past)) {
                assertTrue(t - lastTransition >= AdaptiveQualityPolicy.DOWN_COOLDOWN_NANOS / SECOND);
                lastTransition = t;
                count++;
                past = one;
            }
        }
        assertTrue(count > 100 && count < 50_000, "exercised actual transitions, bounded frequency");
        // All synthetic public fields can apply without arithmetic overflow.
        var p = new AdaptiveQualityPolicy();
        for (int t = 1; t <= 2; t++) p.update(HIGH, true, new Sample(t * SECOND, SECOND,
                Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE,
                (long) Integer.MAX_VALUE * 512 * 1024, Long.MAX_VALUE, Long.MAX_VALUE, BUDGET));
        assertEquals(HD, p.effective());
    }
}
