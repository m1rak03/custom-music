package ru.custommusic;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.RadioPanelLayout.*;

class RadioPanelLayoutTest {
    private static Hit hit(Facing facing, double u, double v, boolean sneak) {
        var p = front(facing, u, v, 0);
        return RadioPanelLayout.hit(facing, Face.valueOf(facing.name()), p.x(), p.y(), p.z(), sneak);
    }

    private static Hit topHit(Facing facing, double u, double d, boolean sneak) {
        var p = top(facing, u, d, 0);
        return RadioPanelLayout.hit(facing, Face.UP, p.x(), p.y(), p.z(), sneak);
    }

    private static void action(Action expected, Hit hit) {
        assertEquals(expected, hit.action());
        assertEquals(-1, hit.slot());
        assertEquals(-1, hit.frequency());
    }

    @Test void frontAndTopProjectionMatchIndependentModelRotationCoordinates() {
        // Vanilla orientable NORTH has its front at z=0. Viewer-relative
        // horizontal direction is -X; blockstate east/south/west rotate by
        // 90/180/270 degrees respectively. Pixel u=8,v=12 -> u=.25,y=.625.
        assertEquals(new Point(.75, .625, -.125), front(Facing.NORTH, 8, 12, .125));
        assertEquals(new Point(1.125, .625, .75), front(Facing.EAST, 8, 12, .125));
        assertEquals(new Point(.25, .625, 1.125), front(Facing.SOUTH, 8, 12, .125));
        assertEquals(new Point(-.125, .625, .25), front(Facing.WEST, 8, 12, .125));
        assertEquals(new Point(.75, 1.125, .875), top(Facing.NORTH, 8, 28, .125));
        assertEquals(new Point(.125, 1.125, .75), top(Facing.EAST, 8, 28, .125));
        assertEquals(new Point(.25, 1.125, .125), top(Facing.SOUTH, 8, 28, .125));
        assertEquals(new Point(.875, 1.125, .25), top(Facing.WEST, 8, 28, .125));
        // Independent expected world axes for left/right action, without
        // using the projection helper to generate the hit.
        action(Action.VOLUME_DOWN, RadioPanelLayout.hit(Facing.NORTH, Face.NORTH, 27/32.0, 17/32.0, 0, false));
        action(Action.VOLUME_DOWN, RadioPanelLayout.hit(Facing.EAST, Face.EAST, 1, 17/32.0, 27/32.0, false));
        action(Action.VOLUME_DOWN, RadioPanelLayout.hit(Facing.SOUTH, Face.SOUTH, 5/32.0, 17/32.0, 1, false));
        action(Action.VOLUME_DOWN, RadioPanelLayout.hit(Facing.WEST, Face.WEST, 0, 17/32.0, 5/32.0, false));
    }

    @Test void everyControlAndSneakGestureRotatesWithBlockFront() {
        for (Facing f : Facing.values()) {
            action(Action.VOLUME_DOWN, hit(f, 5, 15, false));
            action(Action.VOLUME_UP, hit(f, 10, 15, false));
            action(Action.POWER, hit(f, 16, 15, false));
            action(Action.PRESET_PREVIOUS, hit(f, 22, 16, false));
            action(Action.PRESET_NEXT, hit(f, 27, 16, false));
            for (double[] point : new double[][]{{5,15},{10,15},{16,15},{22,16},{27,16},{16,7}})
                action(Action.GUI, hit(f, point[0], point[1], true));
            var dial = hit(f, 16, 7, false);
            assertEquals(new Hit(Action.DIAL, -1, 978), dial);
            assertEquals(RadioPresets.COUNT, PRESETS.size());
            for (int i = 0; i < PRESETS.size(); i++) {
                var rect = PRESETS.get(i);
                assertEquals(new Hit(Action.PRESET_RECALL, i, -1), hit(f, rect.centerX(), rect.centerY(), false));
                assertEquals(new Hit(Action.PRESET_SAVE, i, -1), hit(f, rect.centerX(), rect.centerY(), true));
            }
            action(Action.ANTENNA, topHit(f, 27, 27, false));
            action(Action.GUI, topHit(f, 27, 27, true));
        }
    }

    @Test void exactPanelEdgesAndKnobMidpointsHaveSingleDeterministicMeaning() {
        double epsilon = 1.0 / 1024;
        for (Facing f : Facing.values()) {
            action(Action.GUI, hit(f, 4-epsilon, 12, false));
            action(Action.VOLUME_DOWN, hit(f, 4, 12, false));
            action(Action.VOLUME_DOWN, hit(f, 7.5-epsilon, 15, false));
            action(Action.VOLUME_UP, hit(f, 7.5, 15, false));
            action(Action.VOLUME_UP, hit(f, 11-epsilon, 19-epsilon, false));
            action(Action.GUI, hit(f, 11, 15, false));
            action(Action.GUI, hit(f, 5, 19, false));
            action(Action.POWER, hit(f, 13, 13, false));
            action(Action.GUI, hit(f, 19, 13, false));
            action(Action.GUI, hit(f, 13, 18, false));
            action(Action.PRESET_PREVIOUS, hit(f, 24.5-epsilon, 16, false));
            action(Action.PRESET_NEXT, hit(f, 24.5, 16, false));
            action(Action.GUI, hit(f, 28, 16, false));
            assertEquals(new Hit(Action.DIAL, -1, 875), hit(f, 3, 4, false));
            assertEquals(new Hit(Action.DIAL, -1, 1080), hit(f, 29-epsilon, 10-epsilon, false));
            action(Action.GUI, hit(f, 29, 7, false));
            action(Action.GUI, hit(f, 3, 10, false));
            for (int i = 0; i < PRESETS.size(); i++) {
                var p = PRESETS.get(i);
                assertEquals(new Hit(Action.PRESET_RECALL, i, -1), hit(f, p.x0(), p.y0(), false));
                assertEquals(new Hit(Action.PRESET_SAVE, i, -1), hit(f, p.x1()-epsilon, p.y1()-epsilon, true));
                action(Action.GUI, hit(f, p.x1(), p.centerY(), false));
                action(Action.GUI, hit(f, p.centerX(), p.y1(), false));
            }
            action(Action.ANTENNA, topHit(f, 24, 24, false));
            action(Action.ANTENNA, topHit(f, 30-epsilon, 30-epsilon, false));
            action(Action.GUI, topHit(f, 30, 27, false));
            action(Action.GUI, topHit(f, 27, 30, false));
            action(Action.GUI, topHit(f, 24-epsilon, 27, false));
        }
        assertThrows(UnsupportedOperationException.class, () -> PRESETS.clear());
    }

    @Test void validUnassignedAndOtherFacesDoNotActivateFrontControls() {
        for (Facing f : Facing.values()) {
            for (Face face : Face.values()) {
                Point p = switch (face) {
                    case NORTH -> new Point(.5,.5,0);
                    case EAST -> new Point(1,.5,.5);
                    case SOUTH -> new Point(.5,.5,1);
                    case WEST -> new Point(0,.5,.5);
                    case UP -> new Point(.5,1,.5);
                    case DOWN -> new Point(.5,0,.5);
                };
                if (f.name().equals(face.name())) action(Action.POWER,
                        RadioPanelLayout.hit(f, face, p.x(), p.y(), p.z(), false));
                else action(Action.GUI, RadioPanelLayout.hit(f, face, p.x(), p.y(), p.z(), false));
                action(Action.GUI, RadioPanelLayout.hit(f, face, p.x(), p.y(), p.z(), true));
            }
            action(Action.GUI, hit(f, 0, 0, false));
            action(Action.GUI, hit(f, 32, 32, false));
            action(Action.GUI, hit(f, 15, 30, false));
        }
    }

    @Test void invalidGeometryCannotTriggerAControlOrFallbackMenu() {
        for (Facing f : Facing.values()) {
            Face face = Face.valueOf(f.name());
            Point p = front(f, 16, 15, 0);
            for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1000, -1000}) {
                action(Action.INVALID, RadioPanelLayout.hit(f, face, bad, p.y(), p.z(), false));
                action(Action.INVALID, RadioPanelLayout.hit(f, face, p.x(), bad, p.z(), false));
                action(Action.INVALID, RadioPanelLayout.hit(f, face, p.x(), p.y(), bad, true));
            }
            action(Action.INVALID, RadioPanelLayout.hit(f, face, .5,.5,.5, false));
            action(Action.INVALID, RadioPanelLayout.hit(f, face, p.x(), 1+1e-8, p.z(), false));
            // Numeric tolerance applies to the actual normal axis, not the
            // tangential axes or an unrelated face at an interior depth.
            Point nearPlane = front(f, 16, 15, 1e-6);
            action(Action.POWER, RadioPanelLayout.hit(f, face, nearPlane.x(), nearPlane.y(), nearPlane.z(), false));
            Point farPlane = front(f, 16, 15, 1e-3);
            action(Action.INVALID, RadioPanelLayout.hit(f, face, farPlane.x(), farPlane.y(), farPlane.z(), false));
            action(Action.INVALID, RadioPanelLayout.hit(f, Face.UP, .85, .95, .85, false));
        }
        action(Action.INVALID, RadioPanelLayout.hit(null, Face.NORTH, .5,.5,0,false));
        action(Action.INVALID, RadioPanelLayout.hit(Facing.NORTH, null, .5,.5,0,false));
        assertThrows(IllegalArgumentException.class, () -> front(Facing.NORTH, Double.NaN, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> front(Facing.NORTH, 33, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> top(Facing.WEST, 1,1,-1));
        assertThrows(IllegalArgumentException.class, () -> new Rect(0,0,Double.NaN,1));
        assertThrows(IllegalArgumentException.class, () -> new Rect(4,4,4,5));
    }

    @Test void virtualFrequencyMathClampsAndRoundTripsEveryMark() {
        assertEquals(3, dialPixel(Integer.MIN_VALUE));
        assertEquals(29, dialPixel(Integer.MAX_VALUE));
        assertEquals(875, frequencyAt(-Double.MAX_VALUE));
        assertEquals(1080, frequencyAt(Double.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> frequencyAt(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> frequencyAt(Double.POSITIVE_INFINITY));
        for (int f = 875; f <= 1080; f++) {
            double pixel = dialPixel(f);
            assertEquals(f, frequencyAt(pixel));
            if (f > 875) assertTrue(pixel > dialPixel(f - 1));
        }
    }

    @Test void exhaustiveHalfPixelGridHasSameClassificationOnAllRotations() {
        // Independent zone oracle tests half-open boundaries and ensures no
        // valid face point becomes an invalid action or ambiguous activation.
        for (int x = 0; x <= 64; x++) for (int y = 0; y <= 64; y++) {
            double u = x / 2.0, v = y / 2.0;
            Hit expect = expected(u,v,false), expectSneak = expected(u,v,true);
            for (Facing f : Facing.values()) {
                assertEquals(expect, hit(f,u,v,false), f+" "+u+","+v);
                assertEquals(expectSneak, hit(f,u,v,true), f+" shift "+u+","+v);
                Action topExpected = u >= 24 && u < 30 && v >= 24 && v < 30 ? Action.ANTENNA : Action.GUI;
                int slot = -1;
                for (int i=0;i<4;i++) if (u>=3+7*i && u<9+7*i && v>=3 && v<9) slot=i;
                if (slot>=0) {
                    assertEquals(new Hit(Action.PRESET_RECALL,slot,-1),topHit(f,u,v,false));
                    assertEquals(new Hit(Action.PRESET_SAVE,slot,-1),topHit(f,u,v,true));
                } else {
                    action(topExpected, topHit(f,u,v,false));
                    action(Action.GUI, topHit(f,u,v,true));
                }
            }
        }
    }

    private static Hit expected(double u, double v, boolean sneak) {
        if (v >= 21 && v < 26) {
            for (int slot = 0; slot < 4; slot++) {
                int start = 3 + slot * 7;
                if (u >= start && u < start + 6)
                    return new Hit(sneak ? Action.PRESET_SAVE : Action.PRESET_RECALL, slot, -1);
            }
        }
        if (!sneak) {
            if (u >= 3 && u < 29 && v >= 4 && v < 10)
                return new Hit(Action.DIAL, -1, 875 + (int)Math.round((u-3)*205/26));
            if (v >= 12 && v < 19 && u >= 4 && u < 11)
                return new Hit(u < 7.5 ? Action.VOLUME_DOWN : Action.VOLUME_UP,-1,-1);
            if (v >= 13 && v < 18 && u >= 13 && u < 19) return new Hit(Action.POWER,-1,-1);
            if (v >= 12 && v < 19 && u >= 21 && u < 28)
                return new Hit(u < 24.5 ? Action.PRESET_PREVIOUS : Action.PRESET_NEXT,-1,-1);
        }
        return new Hit(Action.GUI,-1,-1);
    }
}
