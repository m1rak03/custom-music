package ru.custommusic;

import ru.custommusic.client.BassFilter;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BassFilterTest {
    private double rms(int db, double hz) {
        BassFilter filter = new BassFilter(44100); filter.setGain(db);
        double energy = 0;
        for (int n = 0; n < 44100; n++) {
            double sample = filter.process(1000 * Math.sin(2 * Math.PI * hz * n / 44100));
            if (n >= 22050) energy += sample * sample;
        }
        return Math.sqrt(energy / 22050);
    }
    @Test void neutralPreservesSignal() { assertEquals(1, rms(0, 60) / rms(0, 3000), .01); }
    @Test void boostsBassWithoutBoostingTreble() {
        assertTrue(rms(12, 40) / rms(0, 40) > 3.8);
        assertEquals(1, rms(12, 3000) / rms(0, 3000), .02);
    }
    @Test void cutsBassWithoutCuttingTreble() {
        assertTrue(rms(-12, 40) / rms(0, 40) < .27);
        assertEquals(1, rms(-12, 3000) / rms(0, 3000), .02);
    }
    @Test void positiveAndNegativePeaksNeverWrap() {
        assertEquals(32767, BassFilter.pcm(90000));
        assertEquals(-32768, BassFilter.pcm(-90000));
    }
    @Test void filterStateIsIsolatedBetweenSources() {
        BassFilter first = new BassFilter(44100), second = new BassFilter(44100);
        first.setGain(12);
        for (int i = 0; i < 100; i++) first.process(2000);
        assertEquals(0, second.process(0), 1e-10);
    }
}
