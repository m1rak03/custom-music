package ru.custommusic.client;

/** RBJ low shelf, 180 Hz, slope 1. Stateful per source, no shared audio state. */
public final class BassFilter {
    private final double sampleRate;
    private double b0 = 1, b1, b2, a1, a2, z1, z2;
    private int gain = Integer.MIN_VALUE;
    public BassFilter(double sampleRate) { this.sampleRate = sampleRate; setGain(0); }
    public void setGain(int db) {
        db = Math.clamp(db, -12, 12);
        if (db == gain) return;
        gain = db;
        double a = Math.pow(10, db / 40.0), w = 2 * Math.PI * 180 / sampleRate;
        double c = Math.cos(w), alpha = Math.sin(w) / Math.sqrt(2);
        double beta = 2 * Math.sqrt(a) * alpha;
        double a0 = (a + 1) + (a - 1) * c + beta;
        b0 = a * ((a + 1) - (a - 1) * c + beta) / a0;
        b1 = 2 * a * ((a - 1) - (a + 1) * c) / a0;
        b2 = a * ((a + 1) - (a - 1) * c - beta) / a0;
        a1 = -2 * ((a - 1) + (a + 1) * c) / a0;
        a2 = ((a + 1) + (a - 1) * c - beta) / a0;
    }
    double magnitude(double omega) {
        return OutputEqualizer.magnitude(omega,b0,b1,b2,a1,a2);
    }
    public double process(double input) {
        double out = b0 * input + z1;
        z1 = b1 * input - a1 * out + z2;
        z2 = b2 * input - a2 * out;
        return out;
    }
    public static short pcm(double sample) {
        // Saturation rather than signed integer wraparound on bass peaks.
        return (short)Math.clamp(Math.round(sample), Short.MIN_VALUE, Short.MAX_VALUE);
    }
}
