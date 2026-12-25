package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class ResearchTreeNavigationTest {
    private static List<ResearchTreeNavigation.Entry> entries() {
        var rows=new ArrayList<ResearchTreeNavigation.Entry>();
        for(int level=0;level<5;level++) for(int i=0;i<8;i++) rows.add(new ResearchTreeNavigation.Entry("level"+level+"-"+i,level));
        return rows;
    }
    @Test void allFiveLevelsAndPrerequisiteRevealSelectCorrectPage() {
        var nav=new ResearchTreeNavigation(); nav.bind(entries());
        for(int level=1;level<5;level++){assertTrue(nav.chooseLevel(level));assertEquals("level"+level+"-0",nav.selected());assertEquals(6,nav.visible().size());}
        assertTrue(nav.reveal("level1-7"));assertEquals(1,nav.level());assertEquals(1,nav.page());assertEquals("level1-7",nav.selected());assertEquals(2,nav.visible().size());assertFalse(nav.reveal("not-present"));assertEquals("level1-7",nav.selected());
    }
    @Test void paginationNeverLeavesHiddenSelectionAndClampsEnds() {
        var nav=new ResearchTreeNavigation();nav.bind(entries());
        assertFalse(nav.movePage(-1));assertTrue(nav.movePage(1));assertEquals("level0-6",nav.selected());assertFalse(nav.movePage(1));assertTrue(nav.movePage(-1));assertEquals("level0-0",nav.selected());
        assertFalse(nav.chooseLevel(-1));assertFalse(nav.chooseLevel(5));assertEquals(0,nav.level());
    }
    @Test void refreshPreservesStableIdButRemovedEntryIsDropped() {
        var nav=new ResearchTreeNavigation();nav.bind(entries());nav.reveal("level2-7");nav.bind(entries());assertEquals("level2-7",nav.selected());
        nav.bind(List.of(new ResearchTreeNavigation.Entry("new",2)));assertEquals("new",nav.selected());assertEquals(0,nav.page());
        nav.bind(List.of());assertNull(nav.selected());assertTrue(nav.visible().isEmpty());assertFalse(nav.movePage(1));
    }
    @Test void duplicateOrOutOfRangeTreeDataRejectedBeforeSelectionChanges() {
        var nav=new ResearchTreeNavigation();nav.bind(entries());assertThrows(IllegalArgumentException.class,()->nav.bind(List.of(new ResearchTreeNavigation.Entry("a",0),new ResearchTreeNavigation.Entry("a",1))));assertEquals("level0-0",nav.selected());
        assertThrows(IllegalArgumentException.class,()->new ResearchTreeNavigation.Entry("a",5));
    }
    @Test void smallAndLargeGuiLayoutsKeepLogicalPanelWithinViewport() {
        for(int[] size:new int[][]{{1920,1080},{640,360},{320,240},{176,112}}){var l=ResearchTreeNavigation.Layout.fit(size[0],size[1]);assertTrue(l.scale()>0&&l.scale()<=1);assertTrue(l.left()*l.scale()>=0);assertTrue(l.top()*l.scale()>=0);assertTrue((l.left()+ResearchTreeNavigation.WIDTH)*l.scale()<=size[0]+1e-3);assertTrue((l.top()+ResearchTreeNavigation.HEIGHT)*l.scale()<=size[1]+1e-3);}
    }
    @Test void wheelUsesTheRenderedPaneAndNeverRoutesAcrossTheGapOrFooter(){
        for(int[] size:new int[][]{{1920,1080},{854,480},{640,360},{427,240},{320,180},{176,112}})
            for(int percent : new int[]{100,125,150,175,200}){
                var layout=ResearchTreeNavigation.Layout.fit(size[0],size[1],percent);
                for(int[] probe:new int[][]{{10,80,1},{150,237,1},{155,180,0},{160,118,2},{375,234,2},{100,249,0},{160,242,0},{382,90,0}}){
                    double x=(layout.left()+probe[0])*layout.scale(),y=(layout.top()+probe[1])*layout.scale();
                    assertEquals(ResearchTreeNavigation.Pane.values()[probe[2]],layout.paneAt(x,y));
                }
            }
    }
}
