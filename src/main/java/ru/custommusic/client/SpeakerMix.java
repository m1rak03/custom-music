package ru.custommusic.client;

/** Per-listener speaker gains before the Minecraft records volume slider. */
final class SpeakerMix {
    private SpeakerMix() {}

    static float gain(double distance, double range, int volumePercent) {
        if (range <= 0 || distance >= range || volumePercent <= 0) return 0;
        double x = Math.max(0, distance) / range;
        // A broad listening area with a smooth fade at the edge.
        double falloff = 1 - x * x * x;
        return (float)(Math.min(100, volumePercent) * .01 * falloff);
    }

    static float scale(double totalGain) {
        return (float)(1 / Math.max(1, totalGain));
    }
}
