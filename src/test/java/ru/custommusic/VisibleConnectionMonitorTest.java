package ru.custommusic;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import ru.custommusic.VisibleConnectionMonitor.*;

final class VisibleConnectionMonitorTest {
    private static Reading r(int cables,int routes,boolean partial){return new Reading(cables,4,3,routes,4,8,partial);}
    @Test void budgetMeansStrictlyAboveTheActualLimitNotAtIt(){
        assertEquals(Condition.CLEAR,r(4,2,false).load());assertEquals(Condition.OVER,r(5,2,false).load());
        assertEquals(Condition.UNKNOWN,r(4,2,true).load());assertEquals(Condition.OVER,r(5,2,true).load());
        assertEquals(Condition.UNKNOWN,new Reading(2,3,3,2,0,0,false).load());
    }
    @Test void overloadNeedsTwoObservationsAndRecoversOnlyAfterTwo(){
        var m=new VisibleConnectionMonitor();assertEquals(0,m.observe(r(5,2,false),1000,true));
        assertEquals(VisibleConnectionMonitor.OVERLOAD,m.observe(r(5,2,false),2500,true));
        assertEquals(0,m.observe(r(5,2,false),4000,true));assertEquals(0,m.observe(r(4,2,false),12000,true));
        assertEquals(VisibleConnectionMonitor.LOAD_RECOVERED,m.observe(r(4,2,false),13500,true));
    }
    @Test void routeLossCountsOnlyCompleteComparableSamples(){
        var m=new VisibleConnectionMonitor();assertEquals(0,m.observe(r(2,3,false),0,true));
        assertEquals(0,m.observe(r(2,1,false),1000,true));assertEquals(VisibleConnectionMonitor.FEWER_ROUTES,m.observe(r(2,1,false),2500,true));
        assertEquals(0,m.observe(r(2,3,false),11000,true));assertEquals(VisibleConnectionMonitor.ROUTES_RECOVERED,m.observe(r(2,3,false),12500,true));
        m.observe(r(2,3,true),16000,true);assertEquals(0,m.observe(r(2,1,false),18000,true));assertEquals(0,m.observe(r(2,1,false),19500,true));
    }
    @Test void duplicateFastObservationsTimeoutMuteAndNewContextDoNotLeakAlerts(){
        var m=new VisibleConnectionMonitor();m.observe(r(6,1,false),1000,true);
        assertEquals(0,m.observe(r(6,1,false),1001,true));assertEquals(0,m.observe(r(6,1,false),3000,false));
        assertEquals(0,m.observe(r(6,1,false),5000,true));m.reset();m.observe(r(2,3,false),6000,true);
        assertEquals(0,m.observe(r(2,1,false),46000,true));assertEquals(0,m.observe(r(2,1,false),48000,true));
    }
    @Test void combinedSignalsDoNotSuppressEachOtherAndUnknownIsNotRecovered(){
        var m=new VisibleConnectionMonitor();m.observe(r(2,3,false),0,true);m.observe(r(6,1,false),1500,true);
        assertEquals(VisibleConnectionMonitor.FEWER_ROUTES|VisibleConnectionMonitor.OVERLOAD,m.observe(r(6,1,false),3000,true));
        assertEquals(0,m.observe(r(2,1,true),12000,true));assertEquals(0,m.observe(r(2,1,true),14000,true));
    }
    @Test void rejectsFabricatedCounts(){assertThrows(IllegalArgumentException.class,()->new Reading(0,1,2,2,4,8,false));}
}
