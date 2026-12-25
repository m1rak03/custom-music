package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NativeDialogViewportTest {
    private static double bound(int logical,float scale){return logical*(double)scale;}
    @Test void ownedHeadsetBrowserAndDesktopEditorsFitAcrossFivePhysicalSizes(){
        int[][] mins={{320,230},{336,190},{320,190},{320,220},{360,270},{460,282},{390,284},{346,264},{332,190},{300,240},{360,210},{360,240},{620,430},{440,250}};
        for(int[] s:new int[][]{{1600,900},{854,480},{640,360},{320,180},{176,112}})for(int pct=100;pct<=200;pct+=25)for(int[] m:mins){
            var v=UiViewport.fit(s[0],s[1],m[0],m[1],pct);
            assertTrue(v.width()>=m[0]&&v.height()>=m[1]);
            assertTrue(bound(v.width(),v.scale())<=s[0]+.1&&bound(v.height(),v.scale())<=s[1]+.1);
            // center and edge roundtrip used for buttons and embedded normalized CEF input
            for(double fraction:new double[]{0,.25,.5,.75,.99})assertEquals(fraction*v.width(),v.logical(fraction*v.width()*v.scale()),.0001);
        }
    }
    @Test void headsetRowsAndBrowserPointerStayInTheirLogicalRegions(){
        for(int[] s:new int[][]{{1600,900},{854,480},{640,360},{320,180},{176,112}})for(int pct=100;pct<=200;pct+=25){
            var headphones=UiViewport.fit(s[0],s[1],320,230,pct);
            int y=Math.max(32,headphones.height()/2-84),dy=Math.max(20,Math.min(26,(headphones.height()-82)/5));
            assertTrue(y+4*dy+20<headphones.height()-29);
            var browser=UiViewport.fit(s[0],s[1],360,270,pct);
            int viewportW=browser.width()-16,viewportH=browser.height()-92;
            int x=8,y0=59;
            for(double u:new double[]{.05,.5,.95})for(double v:new double[]{.05,.5,.95}){
                assertEquals(u,(browser.logical((x+u*viewportW)*browser.scale())-x)/viewportW,.0001);
                assertEquals(v,(browser.logical((y0+v*viewportH)*browser.scale())-y0)/viewportH,.0001);
            }
        }
    }
}
