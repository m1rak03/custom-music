package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CinemaMirrorClockTest{
 @Test void monotonicPerSurfaceRevision(){assertEquals(8,CinemaMirrorClock.next(-1,2,7));assertEquals(8,CinemaMirrorClock.next(2,2,8));assertEquals(9,CinemaMirrorClock.next(2,21,8));}
 @Test void oldCanonicalRevisionCannotRollBack(){assertEquals(-1,CinemaMirrorClock.next(21,20,8));assertEquals(-1,CinemaMirrorClock.next(-1,-1,8));assertEquals(-1,CinemaMirrorClock.next(3,4,Long.MAX_VALUE));}
}
