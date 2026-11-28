package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SurfaceRegistryTest {
    @Test void switchingTabsReleasesNativeSurfaceOwnership() {
        var registry = new SurfaceRegistry<Object, Object>();
        Object videoSession = new Object();
        for (int i = 0; i < 500; i++) {
            Object nativeBrowser = new Object();
            registry.bind(nativeBrowser, videoSession);
            assertSame(videoSession, registry.owner(nativeBrowser));
            registry.unbind(nativeBrowser); // BrowserScreen.releaseSurface()
            assertNull(registry.owner(nativeBrowser));
            assertEquals(0, registry.size());
        }
    }
    @Test void closingOneSessionDoesNotRemoveOtherSurfaces() {
        var registry = new SurfaceRegistry<Object, Object>();
        Object a = new Object(), b = new Object();
        Object aTab1 = new Object(), aTab2 = new Object(), bTab = new Object();
        registry.bind(aTab1, a);
        registry.bind(aTab2, a);
        registry.bind(bTab, b);
        registry.unbindOwner(a); // VideoSessions.close()
        assertNull(registry.owner(aTab1));
        assertNull(registry.owner(aTab2));
        assertSame(b, registry.owner(bTab));
        assertEquals(1, registry.size());
    }
}
