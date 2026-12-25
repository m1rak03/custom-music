package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeInventoryViewportTest {
    @Test void allNativeSlotCentersAndOutsideCoordinatesMatchTheRenderedTransform(){
        for(int[] s:new int[][]{{1600,900},{854,480},{440,260},{320,180},{176,112}})
          for(int[] p:new int[][]{{310,240},{244,240},{294,220},{282,224},{262,208},{232,148},{300,252}})
            for(int pct=100;pct<=200;pct+=25){
                var g=ControlPanelGeometry.fitNative(s[0],s[1],p[0],p[1],pct);
                assertTrue(g.left()>=0&&g.top()>=0);
                assertTrue((g.left()+p[0])*g.scale()<=s[0]+.01);
                assertTrue((g.top()+p[1])*g.scale()<=s[1]+.01);
                for(int row=0;row<5;row++)for(int col=0;col<9;col++){
                    double x=g.left()+74+18*col+8,y=g.top()+159+18*row+8;
                    if(y>=g.top()+p[1])continue;
                    assertEquals(x,g.logical(x*g.scale()),.0001);
                    assertEquals(y,g.logical(y*g.scale()),.0001);
                }
                assertEquals(g.left()-2,g.logical((g.left()-2.)*g.scale()),.0001);
            }
    }
    @Test void scaleOptInOnlyForModOwnedInventories(){
        assertEquals(2f,ControlPanelGeometry.fitNative(1600,900,310,240,200).scale());
        assertEquals(1f,ControlPanelGeometry.fit(320,180,310,240,200,true).scale());
        var normal=ControlPanelGeometry.fitNative(854,480,310,240,100);
        assertEquals(1f,normal.scale());assertEquals((854-310)/2,normal.left());assertEquals((480-240)/2,normal.top());
    }
}
