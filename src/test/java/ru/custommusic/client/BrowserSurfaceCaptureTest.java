package ru.custommusic.client;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Tests the actual cache replacement path without constructing GL or CEF resources. */
class BrowserSurfaceCaptureTest {
    private static final class Target {
        int closes;
        void close(){assertEquals(0,closes++,"Retired target must never be closed twice");}
    }
    @Test void failedResizeDoesNotRetainDisposedTargetAndNextCaptureCanRetry(){
        Map<String,Target> cache=new HashMap<>();Target old=new Target();cache.put("wall",old);
        assertThrows(IllegalStateException.class,()->BrowserSurfaceCapture.replaceTarget(cache,"wall",()->{
            throw new IllegalStateException("synthetic allocation failure");
        },Target::close));
        assertEquals(1,old.closes);assertFalse(cache.containsKey("wall"));
        var fresh=BrowserSurfaceCapture.replaceTarget(cache,"wall",Target::new,Target::close);
        assertSame(fresh,cache.get("wall"));assertEquals(1,old.closes);assertEquals(0,fresh.closes);
        var another=BrowserSurfaceCapture.replaceTarget(cache,"wall",Target::new,Target::close);
        assertSame(another,cache.get("wall"));assertEquals(1,fresh.closes);
    }
}
