package ru.custommusic.client;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class DesktopTaskbarLayoutTest {
    @Test void wideDesktopRetainsAllEightApplicationSlots() {
        var layout = DesktopTaskbarLayout.calculate(480, 8, 0);
        assertEquals(8, layout.count());
        assertEquals(0, layout.first());
        assertFalse(layout.paged());
        assertTrue(layout.end() <= 480-86);
    }

    @Test void narrowDesktopPagesWithoutOverlappingHistoryGuideOrCustomize() {
        int width = 320;
        var first = DesktopTaskbarLayout.calculate(width, 8, 0);
        assertTrue(first.count() > 0 && first.count() < 8);
        assertTrue(first.paged());
        assertTrue(first.start() >= 75);
        assertTrue(first.end() <= width-86);
        assertTrue(first.previousX() >= 75);
        assertTrue(first.nextX() >= first.end());
        assertTrue(first.nextX()+18 <= width-86);
        var last = DesktopTaskbarLayout.calculate(width, 8, 100);
        assertEquals(8, last.first() + last.count());
        assertTrue(last.page() > 0);
        assertFalse(last.hasNext());
    }

    @Test void emptyOrVeryNarrowAppBarNeverClaimsNegativeGeometry() {
        var empty = DesktopTaskbarLayout.calculate(320, 0, 0);
        assertEquals(0, empty.count());
        assertFalse(empty.paged());
        var tiny = DesktopTaskbarLayout.calculate(170, 8, 0);
        assertEquals(0, tiny.count());
        assertFalse(tiny.paged());
    }
}
