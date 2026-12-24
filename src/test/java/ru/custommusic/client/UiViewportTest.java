package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class UiViewportTest {
    @Test void scaleCanEnlargeButNeverClipMinimumViewport(){
        var expanded=UiViewport.fit(960,540,360,240,200);
        assertEquals(2f,expanded.scale());assertEquals(480,expanded.width());assertEquals(270,expanded.height());
        var limited=UiViewport.fit(320,180,360,240,200);
        assertEquals(.75f,limited.scale());assertTrue(limited.width()>=360);assertTrue(limited.height()>=240);
        assertEquals(75,limited.percent());
    }
    @Test void defaultRetainsLegacyFit(){
        for(int[] size:new int[][]{{1920,1080},{960,540},{640,360},{320,240},{176,112}}){
            var l=UiViewport.fit(size[0],size[1],360,300,100);
            assertEquals(Math.min(1f,Math.min(size[0]/360f,size[1]/300f)),l.scale());
        }
    }
    @Test void allPresetsAndTinyScreensRemainInsideAndMapInput(){
        for(int[] size:new int[][]{{1920,1080},{854,480},{640,360},{320,180},{176,112},{1,1}})
            for(int pct=100;pct<=200;pct+=25){
                var l=UiViewport.fit(size[0],size[1],320,220,pct);
                assertTrue(l.scale()>0&&l.scale()<=pct/100f);
                assertTrue(l.width()>=320&&l.height()>=220);
                assertTrue(l.width()*l.scale()<=size[0]+.01f);
                assertTrue(l.height()*l.scale()<=size[1]+.01f);
                assertEquals(137.5,l.logical(137.5*l.scale()),1e-5);
                assertEquals(-4.25,l.logical(-4.25*l.scale()),1e-5);
            }
    }
    @Test void draftResetCancelAndPersistOnlyByExplicitChoice(){
        var draft=new UiScaleDraft(150);
        assertEquals(150,draft.requested());assertFalse(draft.dirty());
        draft.step(1);assertEquals(175,draft.requested());assertTrue(draft.dirty());assertEquals(150,draft.saved());
        draft.reset();assertEquals(100,draft.requested());assertEquals(150,draft.saved());
        draft.cancel();assertEquals(150,draft.requested());assertFalse(draft.dirty());
        for(int i=0;i<10;i++)draft.step(1);assertEquals(200,draft.requested());
        draft.applied();assertEquals(200,draft.saved());assertFalse(draft.dirty());
        for(int i=0;i<10;i++)draft.step(-1);assertEquals(100,draft.requested());
        assertEquals(100,new UiScaleDraft(Integer.MIN_VALUE).requested());
        assertEquals(200,new UiScaleDraft(Integer.MAX_VALUE).requested());
    }
    @Test void realExistingLayoutsUseThePreference(){
        assertEquals(2f,MediaQualityOptions.Layout.fit(1200,800,200).scale());
        assertEquals(1.5f,MediaLibraryViewState.Layout.fit(1200,800,150).scale());
        assertEquals(2f,ResearchTreeNavigation.Layout.fit(1200,800,200).scale());
        assertEquals(1.5f,NamedOutputGroupViewState.Layout.fit(1200,800,150).scale());
        for(int[] size:new int[][]{{320,180},{480,320},{800,600},{1200,800}}){
            var groups=NamedOutputGroupViewState.Layout.fit(size[0],size[1],200);
            assertTrue(groups.footerY()+20<groups.height());assertTrue(groups.rowY(groups.rows()-1)+18<=groups.pagesY());
            assertTrue(groups.width()*groups.scale()<=size[0]+.01f);
            var library=MediaLibraryViewState.Layout.fit(size[0],size[1],175);
            assertTrue(library.rowY(7)+18<library.footerY());
            var quality=MediaQualityOptions.Layout.fit(size[0],size[1],175);
            assertTrue(quality.height()>=300&&quality.content()>=336);
            var research=ResearchTreeNavigation.Layout.fit(size[0],size[1],175);
            assertTrue((research.left()+ResearchTreeNavigation.WIDTH)*research.scale()<=size[0]+.01f);
        }
    }
    @Test void scalableListPagesLeaveFooterAndNeverOverlap(){
        for(int[] size:new int[][]{{1920,1080},{640,360},{320,180},{176,112}}){
            var list=UiViewport.fit(size[0],size[1],320,220,200);
            int pageRows=list.rows(60,27,23,21,10);
            assertTrue(pageRows>=1&&pageRows<=10);
            assertTrue(60+(pageRows-1)*23+21<=list.height()-27);
            int guideRows=list.rows(105,54,20,18,40);
            assertTrue(guideRows>=1);
            assertTrue(105+(guideRows-1)*20+18<=list.height()-54);
        }
    }
}
