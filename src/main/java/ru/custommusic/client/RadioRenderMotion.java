package ru.custommusic.client;

/** Presentation-only interpolation of committed radio state. One instance per visible radio. */
final class RadioRenderMotion {
    private static final double MAX_GAP = 20;
    private boolean initialized;
    private double lastTime, volume, tuning, rocker, antenna;
    private final double[] keys = new double[4];

    record Frame(double volume, double tuning, double rocker, double antenna,
                 boolean playing, int occupied, int selected, double key0, double key1,
                 double key2, double key3) {
        double key(int index) {
            return switch (index) {
                case 0 -> key0;
                case 1 -> key1;
                case 2 -> key2;
                case 3 -> key3;
                default -> throw new IndexOutOfBoundsException(index);
            };
        }
        boolean occupied(int index) { return index >= 0 && index < 4 && (occupied & (1 << index)) != 0; }
    }

    Frame update(double ticks, int volumePercent, int virtualFrequency, boolean playing,
                 boolean antennaExtended, int occupied, int selected) {
        occupied &= 0xf;
        if (selected < 0 || selected >= 4 || (occupied & (1 << selected)) == 0) selected = -1;
        double targetVolume = Math.clamp(volumePercent, 0, 100) / 100.0;
        double targetTuning = (Math.clamp(virtualFrequency, 875, 1080) - 875) / 205.0;
        double targetPower = playing ? 1 : 0;
        double targetAntenna = antennaExtended ? 1 : 0;
        double elapsed = ticks - lastTime;
        boolean snap = !initialized || !Double.isFinite(ticks) || elapsed < 0 || elapsed > MAX_GAP;
        if (snap) {
            volume = targetVolume;
            tuning = targetTuning;
            rocker = targetPower;
            antenna = targetAntenna;
            for (int i = 0; i < keys.length; i++) keys[i] = i == selected ? 1 : 0;
        } else {
            volume = move(volume, targetVolume, elapsed, 2.0);
            tuning = move(tuning, targetTuning, elapsed, 2.6);
            rocker = move(rocker, targetPower, elapsed, 1.4);
            antenna = move(antenna, targetAntenna, elapsed, 3.2);
            for (int i = 0; i < keys.length; i++) keys[i] = move(keys[i], i == selected ? 1 : 0, elapsed, 1.6);
        }
        initialized = Double.isFinite(ticks);
        lastTime = initialized ? ticks : 0;
        // LEDs and occupancy always show current authoritative state, not animation progress.
        return new Frame(volume, tuning, rocker, antenna, playing, occupied, selected,
                keys[0], keys[1], keys[2], keys[3]);
    }

    private static double move(double current, double target, double elapsed, double tau) {
        if (elapsed == 0) return current;
        double next = target + (current - target) * Math.exp(-elapsed / tau);
        return Math.abs(next - target) < .001 ? target : next;
    }
}
