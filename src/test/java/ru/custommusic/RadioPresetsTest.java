package ru.custommusic;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Comparator;
import java.util.Random;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.RadioPresets.*;

class RadioPresetsTest {
    private static Station station(int slot, int frequency) {
        // Synthetic URI metadata only. No DNS, network, real audio or playback.
        return new Station("https://example.invalid/s" + slot, "Preset " + slot, frequency);
    }

    @Test void stationMetadataValidationPreservesLegacyBlankNameAndRejectsBadBounds() {
        assertNotNull(validated("https://example.invalid/r", "", 875));
        // Encoded path bytes are not a query/fragment; the policy explicitly
        // does not claim to detect secret or signed path segments.
        assertNotNull(validated("https://example.invalid/r%3Fsynthetic%23", "path metadata", 900));
        assertNotNull(validated("HTTPS://example.invalid:65535/stream", "Радио", 1080));
        assertNotNull(validated("http://example.invalid/r", "a".repeat(128), 900));
        assertNotNull(validated("https://example.invalid/" + "a".repeat(232), "name", 900));
        assertNotNull(validated("https://203.0.113.5/r", "synthetic literal", 900));
        assertNotNull(validated("https://[2001:db8::1]/r", "synthetic IPv6", 900));
        assertNull(validated(null,"name",900));
        assertNull(validated("https://example.invalid/r",null,900));
        assertNull(validated("https://example.invalid/r","a".repeat(129),900));
        assertNull(validated("https://example.invalid/r","bad\nname",900));
        assertNull(validated("https://example.invalid/r","bad\u0000name",900));
        assertNull(validated("https://example.invalid/r","name",874));
        assertNull(validated("https://example.invalid/r","name",1081));
        assertNull(validated("https://example.invalid/" + "a".repeat(300),"name",900));
        assertThrows(IllegalArgumentException.class, () -> new Station("file:///private", "invalid", 900));
    }

    @Test void obviousLocalOrMalformedMetadataCannotBeSavedWithoutDoingDns() {
        for (String invalid : new String[]{"", " https://example.invalid/r", "https://example.invalid/r ",
                "https://example.invalid/r\n", "ftp://example.invalid/r",
                "https://example.invalid/r?token=synthetic", "https://example.invalid/r?",
                "https://example.invalid/r#synthetic", "https://example.invalid/r#", "javascript:alert(1)",
                "https:/nohost", "https://", "https://user:pass@example.invalid/r",
                "https://example.invalid:0/r", "https://example.invalid:65536/r", "https://example.invalid:abc/r",
                "http://localhost/r", "http://LOCALHOST./r", "http://foo.localhost/r", "http://foo.LOCAL./r",
                "http://127.0.0.1/r", "http://127.0.0.1./r", "http://127.1/r", "http://2130706433/r",
                "http://010.0.0.1/r", "http://0.0.0.0/r", "http://10.1.2.3/r", "http://172.31.0.1/r",
                "http://192.168.0.1/r", "http://100.64.0.1/r", "http://169.254.0.1/r", "http://224.0.0.1/r",
                "http://192.0.0.1/r", "http://198.18.0.1/r", "http://[::1]/r", "http://[::]/r",
                "http://[fc00::1]/r", "http://[fe80::1]/r", "http://[::ffff:127.0.0.1]/r",
                "http://[2001:db8::1%25eth0]/r"}) {
            assertNull(validated(invalid,"synthetic",950), invalid);
        }
    }

    @Test void nullWrongSizedOrEmptyPresetArraysAreBoundedNoOps() {
        for (Station[] slots : Arrays.asList(null,new Station[0],new Station[3],new Station[5],new Station[COUNT])) {
            assertEquals(0, mask(slots));
            assertEquals(-1, nearest(slots,950));
            assertEquals(-1, next(slots,-1,950,1));
            assertEquals(-1, next(slots,-1,950,-1));
        }
        Station[] slots = {station(0,875),null,null,station(3,1080)};
        for (int direction : new int[]{Integer.MIN_VALUE, -2, 0, 2, Integer.MAX_VALUE})
            assertEquals(-1,next(slots,0,900,direction));
    }

    @Test void occupancyMaskAndSelectedSlotCyclingExhaustAllFourSlotLayouts() {
        for (int m = 0; m < (1 << COUNT); m++) {
            Station[] slots = new Station[COUNT];
            for (int i = 0; i < COUNT; i++) if ((m & 1 << i) != 0) slots[i] = station(i, 875 + i*50);
            Station[] before = slots.clone();
            assertEquals(m,mask(slots));
            for (int i = 0; i < COUNT; i++) {
                if (slots[i] == null) continue;
                for (int direction : new int[]{-1,1}) {
                    int expected = i;
                    for (int step = 1; step <= COUNT; step++) {
                        int candidate = Math.floorMod(i+step*direction,COUNT);
                        if (slots[candidate] != null) { expected = candidate; break; }
                    }
                    assertEquals(expected,next(slots,i,950,direction));
                }
            }
            assertArrayEquals(before,slots);
        }
    }

    @Test void dialNearestUsesVirtualFrequencyNotSlotOrderAndStableTies() {
        Station[] slots = {station(0,1000),null,station(2,900),station(3,1000)};
        assertEquals(2,nearest(slots,875));
        assertEquals(0,nearest(slots,950)); // equal 50-step distances => lower slot
        assertEquals(0,nearest(slots,1000)); // equal virtual freq => lower slot
        assertEquals(0,nearest(slots,Integer.MAX_VALUE));
        assertEquals(2,nearest(slots,Integer.MIN_VALUE));
    }

    @Test void unselectedKnobChoosesStrictDirectionThenWrapsAcrossFrequencies() {
        Station[] slots = {station(0,1000),station(1,875),station(2,1000),station(3,1080)};
        assertEquals(0,next(slots,-1,950,1));
        assertEquals(1,next(slots,-1,950,-1));
        assertEquals(3,next(slots,-1,1000,1)); // strict, same marks excluded
        assertEquals(1,next(slots,-1,1000,-1));
        assertEquals(1,next(slots,-1,1080,1)); // wrap low
        assertEquals(3,next(slots,-1,875,-1)); // wrap high
        assertEquals(3,next(slots,Integer.MAX_VALUE,Integer.MIN_VALUE,-1));
        assertEquals(1,next(slots,Integer.MIN_VALUE,Integer.MAX_VALUE,1));
        Station[] same = {null,station(1,1000),null,station(3,1000)};
        assertEquals(1,next(same,-1,1000,1));
        assertEquals(1,next(same,-1,1000,-1));
        assertEquals(3,next(same,1,1000,1)); // selected slot cycles physically
    }

    @Test void deterministicAdversarialFrequencySelectionAndNoMutation() {
        var random = new Random(1907);
        for (int iteration = 0; iteration < 10_000; iteration++) {
            Station[] slots = new Station[COUNT];
            for (int i = 0; i < COUNT; i++) if (random.nextBoolean()) slots[i] = station(i,875+random.nextInt(206));
            Station[] before = slots.clone();
            int raw = iteration % 17 == 0 ? Integer.MIN_VALUE : iteration % 19 == 0 ? Integer.MAX_VALUE : 800+random.nextInt(350);
            int frequency = Math.clamp(raw,MIN_FREQUENCY,MAX_FREQUENCY);
            var occupied = IntStream.range(0,COUNT).filter(i->slots[i]!=null).boxed().toList();
            int nearest = occupied.stream().min(Comparator.<Integer>comparingInt(i->Math.abs(slots[i].frequency()-frequency))
                    .thenComparingInt(i->i)).orElse(-1);
            assertEquals(nearest,RadioPresets.nearest(slots,raw));
            for (int direction : new int[]{-1,1}) {
                int expected = occupied.stream().filter(i->(slots[i].frequency()-frequency)*direction>0)
                        .min(Comparator.<Integer>comparingInt(i->(slots[i].frequency()-frequency)*direction)
                                .thenComparingInt(i->i)).orElseGet(()->occupied.stream()
                                .min(Comparator.<Integer>comparingInt(i->slots[i].frequency()*direction)
                                        .thenComparingInt(i->i)).orElse(-1));
                assertEquals(expected,next(slots,-1,raw,direction));
            }
            assertArrayEquals(before,slots);
        }
    }
}
