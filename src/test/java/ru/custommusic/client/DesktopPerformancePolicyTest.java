package ru.custommusic.client;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import java.util.List;
import ru.custommusic.client.DesktopPerformancePolicy.Bounds;
import ru.custommusic.client.DesktopPerformancePolicy.Poll;
import ru.custommusic.client.DesktopPerformancePolicy.AddressPoll;

final class DesktopPerformancePolicyTest {
    private static Bounds window(int x,int y,int w,int h){return new Bounds(x,y,w,h,false);}
    @Test void onlyFullyOpaqueCoveredContentIsSkipped(){
        var a=window(10,32,300,200);
        assertTrue(DesktopPerformancePolicy.covered(List.of(a,a),0,true));
        assertFalse(DesktopPerformancePolicy.covered(List.of(a,a),0,false));
        assertFalse(DesktopPerformancePolicy.covered(List.of(a,a),1,true));
        assertFalse(DesktopPerformancePolicy.covered(List.of(a,window(20,32,300,200)),0,true));
        assertFalse(DesktopPerformancePolicy.covered(List.of(a,new Bounds(10,32,300,200,true)),0,true));
        assertTrue(DesktopPerformancePolicy.covered(List.of(a,window(0,20,330,230)),0,true));
        // Two partial coverings don't prove a single opaque rectangle covers the content.
        assertFalse(DesktopPerformancePolicy.covered(List.of(a,window(8,30,154,204),window(158,30,154,204)),0,true));
    }
    @Test void normalModeAndInvalidGeometryNeverSkipVisibleContent(){
        assertFalse(DesktopPerformancePolicy.covered(List.of(window(0,0,4,10),window(0,0,30,30)),0,true));
        assertFalse(DesktopPerformancePolicy.covered(List.of(window(0,0,300,200),window(0,0,0,300)),0,true));
        assertFalse(DesktopPerformancePolicy.covered(List.of(window(Integer.MAX_VALUE-3,0,300,200),window(0,0,100,300)),0,true));
        assertFalse(DesktopPerformancePolicy.covered(List.of(new Bounds(0,0,300,300,true),window(0,0,400,400)),0,true));
    }
    @Test void capturePresentationAndDefaultCannotEnterQuietMode(){
        assertTrue(DesktopPerformancePolicy.quiet(true,true,false,false));
        assertFalse(DesktopPerformancePolicy.quiet(false,true,false,false));
        assertFalse(DesktopPerformancePolicy.quiet(true,false,false,false));
        assertFalse(DesktopPerformancePolicy.quiet(true,true,true,false));
        assertFalse(DesktopPerformancePolicy.quiet(true,true,false,true));
    }
    @Test void hiddenAddressPollingUsesFiveTimesFewerScheduledUpdates(){
        AddressPoll regular=new AddressPoll(),quiet=new AddressPoll();
        int normalCount=0,quietCount=0,skipped=0;
        for(int t=1;t<=1000;t++){
            if(regular.decide(t,true,false)==Poll.DRAW)normalCount++;
            switch(quiet.decide(t,true,true)){case DRAW->quietCount++;case SKIP->skipped++;default->{}}
        }
        assertEquals(100,normalCount);assertEquals(20,quietCount);assertEquals(80,skipped);
        assertEquals(100,regular.drawn());assertEquals(80,quiet.skipped());assertEquals(20,quiet.drawn());
    }
    @Test void exposureRestoresPromptPollingWithoutOverwritingFocusedAddress(){
        AddressPoll p=new AddressPoll();
        assertEquals(Poll.SKIP,p.decide(10,true,true));
        assertEquals(Poll.DRAW,p.decide(11,true,false));
        assertEquals(Poll.NONE,p.decide(12,true,false));
        assertEquals(Poll.SKIP,p.decide(20,true,true));
        assertEquals(Poll.NONE,p.decide(21,false,false)); // Focused/ineligible address.
        assertEquals(Poll.DRAW,p.decide(22,true,false));
        assertEquals(Poll.NONE,p.decide(23,true,false));
        assertEquals(Poll.DRAW,p.decide(30,true,false));
    }
}
