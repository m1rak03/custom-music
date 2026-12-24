package ru.custommusic;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
final class HostTrafficMeterTest {
    @Test void onlyLocallyAcceptedJpegsAreCountedAndNormalizedToActualWindow(){
        var m=new HostTrafficMeter();m.sample(100,5000);m.completed(1000,true);m.completed(1000,false);
        m.sample(2_000_000_100L,4000);var s=m.read(2_000_000_110L);
        assertEquals(500,s.bytesPerSecond());assertEquals(4000,s.budgetBytesPerSecond());assertEquals(1,s.accepted());assertEquals(1,s.rejected());
    }
    @Test void noEvidenceBeforeValidWindowAfterStallResetOrClose(){
        var m=new HostTrafficMeter();assertNull(m.read(0));m.sample(0,100);assertNull(m.read(1));
        m.sample(1_000_000_000L,100);assertNotNull(m.read(1_000_000_000L));assertNull(m.read(8_000_000_000L));
        m.sample(10_000_000_000L,100);assertNull(m.read(10_000_000_000L));m.clear();assertNull(m.read(0));
    }
    @Test void manualAndAutoHostExposeOnlyTheirOwnFreshGeneration(){
        var c=new WebWallQualityController();var profile=new AdaptiveQualityPolicy.Profile(640,360,10,70);
        var a=c.capture(profile,false,0,4096,false);assertNotNull(a);
        c.completed(a,0,1,1,2048,true);c.capture(profile,false,1_000_000_000L,4096,false);
        assertEquals(2048,c.localTraffic(1_000_000_000L).bytesPerSecond());
        c.capture(profile,true,2_000_000_000L,4096,false);assertNull(c.localTraffic(2_000_000_000L));
        c.completed(a,0,2,1,2048,true);c.capture(profile,true,3_000_000_000L,4096,false);
        assertEquals(0,c.localTraffic(3_000_000_000L).bytesPerSecond());c.close();assertNull(c.localTraffic(3_000_000_000L));
    }
}
