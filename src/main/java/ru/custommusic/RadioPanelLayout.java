package ru.custommusic;

import java.util.List;

/**
 * Shared hit/render geometry for the full-cube radio model and its 32px front.
 * Pixel u runs left to right as seen facing the front, v runs top to bottom;
 * the top-panel depth runs from the front edge towards the back. These axes
 * rotate with the blockstate, not with the player's camera.
 */
public final class RadioPanelLayout {
    public static final double PIXELS = 32.0;
    private static final double PLANE_EPSILON = 1e-5;

    public enum Facing { NORTH, EAST, SOUTH, WEST }
    public enum Face { NORTH, EAST, SOUTH, WEST, UP, DOWN }
    public enum Action {
        GUI, INVALID, VOLUME_DOWN, VOLUME_UP, POWER, PRESET_PREVIOUS, PRESET_NEXT,
        PRESET_RECALL, PRESET_SAVE, DIAL, ANTENNA
    }
    /** Zero-based preset slot or virtual FM frequency; -1 when not applicable. */
    public record Hit(Action action, int slot, int frequency) {}
    public record Point(double x, double y, double z) {}

    /** Half-open pixel rectangle. Touching edges never select two controls. */
    public record Rect(double x0, double y0, double x1, double y1) {
        public Rect {
            if (!pixel(x0) || !pixel(y0) || !pixel(x1) || !pixel(y1) || x0 >= x1 || y0 >= y1)
                throw new IllegalArgumentException("Invalid radio panel rectangle");
        }
        public boolean contains(double u, double v) {
            return u >= x0 && u < x1 && v >= y0 && v < y1;
        }
        public double centerX() { return (x0 + x1) / 2; }
        public double centerY() { return (y0 + y1) / 2; }
    }

    public static final Rect VOLUME = new Rect(4, 12, 11, 19);
    public static final Rect POWER = new Rect(13, 13, 19, 18);
    public static final Rect TUNING = new Rect(21, 12, 28, 19);
    public static final Rect DIAL = new Rect(3, 4, 29, 10);
    public static final List<Rect> PRESETS = List.of(new Rect(3, 21, 9, 26),
            new Rect(10, 21, 16, 26), new Rect(17, 21, 23, 26), new Rect(24, 21, 30, 26));
    /** Low memory keys along the top-front rim, clear of the telescoping antenna. */
    public static final List<Rect> TOP_PRESETS = List.of(new Rect(3,3,9,9), new Rect(10,3,16,9),
            new Rect(17,3,23,9), new Rect(24,3,30,9));
    /** Top back-right corner, in front-view u and front-to-back depth pixels. */
    public static final Rect ANTENNA = new Rect(24, 24, 30, 30);

    private static final Hit INVALID = new Hit(Action.INVALID, -1, -1);
    private static final Hit GUI = new Hit(Action.GUI, -1, -1);

    private RadioPanelLayout() {}

    /**
     * Coordinates are relative to the selected block. Require the actual clicked
     * face's plane (within numerical raycast tolerance) and in-block coordinates
     * on its two tangential axes. Invalid data never becomes a GUI/control hit.
     * Valid unassigned areas and other faces retain the existing menu.
     */
    public static Hit hit(Facing facing, Face face, double x, double y, double z, boolean sneak) {
        if (facing == null || face == null || !onFace(face, x, y, z)) return INVALID;
        double u = u(facing, x, z) * PIXELS;
        if (face == Face.UP) {
            double d=depth(facing,x,z)*PIXELS;
            for (int i=0;i<TOP_PRESETS.size();i++)
                if (TOP_PRESETS.get(i).contains(u,d))
                    return new Hit(sneak ? Action.PRESET_SAVE : Action.PRESET_RECALL,i,-1);
            return !sneak && ANTENNA.contains(u, d)
                    ? action(Action.ANTENNA) : GUI;
        }
        if (!face.name().equals(facing.name())) return GUI;
        double v = (1 - y) * PIXELS;
        for (int i = 0; i < PRESETS.size(); i++) {
            if (PRESETS.get(i).contains(u, v))
                return new Hit(sneak ? Action.PRESET_SAVE : Action.PRESET_RECALL, i, -1);
        }
        if (sneak) return GUI;
        if (DIAL.contains(u, v)) return new Hit(Action.DIAL, -1, frequencyAt(u));
        if (POWER.contains(u, v)) return action(Action.POWER);
        if (VOLUME.contains(u, v))
            return action(u < VOLUME.centerX() ? Action.VOLUME_DOWN : Action.VOLUME_UP);
        if (TUNING.contains(u, v))
            return action(u < TUNING.centerX() ? Action.PRESET_PREVIOUS : Action.PRESET_NEXT);
        return GUI;
    }

    /** Project front artwork or a control point into block-local render coordinates. */
    public static Point front(Facing facing, double uPx, double vPx, double outward) {
        checkProjection(facing, uPx, vPx, outward);
        double u = uPx / PIXELS, y = 1 - vPx / PIXELS;
        return switch (facing) {
            case NORTH -> new Point(1 - u, y, -outward);
            case EAST -> new Point(1 + outward, y, 1 - u);
            case SOUTH -> new Point(u, y, 1 + outward);
            case WEST -> new Point(-outward, y, u);
        };
    }

    /** Project top artwork, including the antenna pivot, using the same front-view axes. */
    public static Point top(Facing facing, double uPx, double depthPx, double outward) {
        checkProjection(facing, uPx, depthPx, outward);
        double u = uPx / PIXELS, d = depthPx / PIXELS, y = 1 + outward;
        return switch (facing) {
            case NORTH -> new Point(1 - u, y, d);
            case EAST -> new Point(1 - d, y, 1 - u);
            case SOUTH -> new Point(u, y, 1 - d);
            case WEST -> new Point(d, y, u);
        };
    }

    /** This is the existing virtual radio scale, not a physical RF frequency. */
    public static double dialPixel(int frequency) {
        double fraction = (Math.clamp(frequency, RadioPresets.MIN_FREQUENCY, RadioPresets.MAX_FREQUENCY)
                - RadioPresets.MIN_FREQUENCY) / (double) (RadioPresets.MAX_FREQUENCY - RadioPresets.MIN_FREQUENCY);
        return DIAL.x0() + fraction * (DIAL.x1() - DIAL.x0());
    }

    public static int frequencyAt(double uPx) {
        if (!Double.isFinite(uPx)) throw new IllegalArgumentException("Invalid radio dial coordinate");
        double fraction = (Math.clamp(uPx, DIAL.x0(), DIAL.x1()) - DIAL.x0()) / (DIAL.x1() - DIAL.x0());
        return RadioPresets.MIN_FREQUENCY
                + (int) Math.round(fraction * (RadioPresets.MAX_FREQUENCY - RadioPresets.MIN_FREQUENCY));
    }

    private static Hit action(Action action) { return new Hit(action, -1, -1); }

    private static boolean pixel(double value) {
        return value >= 0 && value <= PIXELS && Double.isFinite(value);
    }

    private static boolean unit(double value) {
        return value >= 0 && value <= 1 && Double.isFinite(value);
    }

    private static void checkProjection(Facing facing, double u, double v, double outward) {
        if (facing == null || !pixel(u) || !pixel(v) || !unit(outward))
            throw new IllegalArgumentException("Invalid radio panel projection");
    }

    private static boolean plane(double value, double expected) {
        return Double.isFinite(value) && Math.abs(value - expected) <= PLANE_EPSILON;
    }

    private static boolean onFace(Face face, double x, double y, double z) {
        return switch (face) {
            case NORTH -> plane(z, 0) && unit(x) && unit(y);
            case EAST -> plane(x, 1) && unit(z) && unit(y);
            case SOUTH -> plane(z, 1) && unit(x) && unit(y);
            case WEST -> plane(x, 0) && unit(z) && unit(y);
            case UP -> plane(y, 1) && unit(x) && unit(z);
            case DOWN -> plane(y, 0) && unit(x) && unit(z);
        };
    }

    private static double u(Facing facing, double x, double z) {
        return switch (facing) {
            case NORTH -> 1 - x;
            case EAST -> 1 - z;
            case SOUTH -> x;
            case WEST -> z;
        };
    }

    private static double depth(Facing facing, double x, double z) {
        return switch (facing) {
            case NORTH -> z;
            case EAST -> 1 - x;
            case SOUTH -> 1 - z;
            case WEST -> x;
        };
    }
}
