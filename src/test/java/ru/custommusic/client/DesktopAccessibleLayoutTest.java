package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class DesktopAccessibleLayoutTest {
    @Test void everyWindowKindAndAllScaledInputsRemainInBounds(){
        for(int[] s:new int[][]{{1600,900},{854,480},{640,360},{320,180},{176,112}})
          for(int pct=100;pct<=200;pct+=25){
            var v=DesktopViewportPolicy.fit(s[0],s[1],pct);
            assertTrue(v.width()>=500&&v.height()>=400);
            for(var k:DesktopViewportPolicy.Kind.values()){
                var b=DesktopViewportPolicy.clamp(v,k,-500,9000,12000,1);
                assertTrue(b.x()>=4&&b.y()>=32&&b.x()+b.width()<=v.width()-4&&b.y()+b.height()<=v.height()-26);
                assertEquals(b.x()+30,v.logical((b.x()+30)*v.scale()),.0001);
                assertEquals(b.y()+20,v.logical((b.y()+20)*v.scale()),.0001);
                if(k==DesktopViewportPolicy.Kind.FILES){
                    assertTrue(b.height()>=300);
                    assertEquals(6,DesktopViewportPolicy.publishedRows(b.height()));
                    assertTrue(205+18*DesktopViewportPolicy.fileRows(b.height())<=b.height()-4,"Status stays above the clipped window footer");
                }
            }
          }
    }
    @Test void focusTracksLiveControlIdentityAndNeverActivatesAReplacedIndex(){
        var focus=new DesktopKeyboardFocus();var w=new Object();
        var a=new DesktopKeyboardFocus.Key(w,0,0,10,10,"A");var b=new DesktopKeyboardFocus.Key(w,10,0,10,10,"B");
        assertEquals(a,focus.move(List.of(a,b),1));assertEquals(b,focus.move(List.of(a,b),1));
        assertNull(focus.current(List.of(a)));assertEquals(b,focus.move(List.of(a,b),-1));
        assertNull(focus.current(List.of(b,b)));assertNull(focus.move(List.of(),1));
    }
}
