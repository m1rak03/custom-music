package ru.custommusic.client;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Regression of the user's visible recipe list, including delayed server selection replies. */
class EngineeringRecipeViewTest {
    private static List<Integer> recipes(int n){return IntStream.range(0,n).boxed().toList();}

    @Test void pagingNeverOffersTheHiddenPreviousRecipeForCrafting(){
        var v=new EngineeringRecipeView();v.bind(recipes(95));
        assertEquals(-1,v.chooseVisible(0));assertEquals(0,v.displayedIndex(0));assertEquals(19,v.pageCount());
        v.movePage(1);
        assertEquals(-1,v.displayedIndex(0));
        assertEquals(5,v.chooseVisible(0));
        assertEquals(-1,v.displayedIndex(0));
        v.movePage(-1);
        // Deliberately return before the server's previous reply has arrived. Still
        // request index 0 so the later server response to index 5 cannot retarget the UI.
        assertEquals(0,v.chooseVisible(0));
        assertEquals(-1,v.displayedIndex(5));assertEquals(0,v.displayedIndex(0));
        v.movePage(1);assertEquals(5,v.chooseVisible(0));assertEquals(5,v.displayedIndex(5));
    }

    @Test void filteringAndResizingCannotRetainOffPageSelection(){
        var v=new EngineeringRecipeView();v.bind(recipes(15));v.movePage(1);v.movePage(1);assertEquals(-1,v.chooseVisible(13));
        assertEquals(13,v.displayedIndex(13));
        v.firstPage();v.bind(recipes(15));
        assertEquals(0,v.chooseVisible(13));assertEquals(-1,v.displayedIndex(13));
        assertEquals(0,v.displayedIndex(0));
        v.bind(List.of(4,7,9));assertEquals(4,v.chooseVisible(0));assertEquals(-1,v.displayedIndex(0));
        assertEquals(4,v.displayedIndex(4));
    }

    @Test void aPendingSelectionHidesOldCostsAndRejectsOutOfPageIndexes(){
        var v=new EngineeringRecipeView();v.bind(recipes(7));v.chooseVisible(0);
        assertFalse(v.request(6));assertEquals(0,v.displayedIndex(0));
        assertTrue(v.request(2));assertEquals(-1,v.displayedIndex(0));
        assertTrue(v.request(4));assertEquals(-1,v.displayedIndex(2));assertEquals(4,v.displayedIndex(4));
        v.movePage(1);assertEquals(5,v.chooseVisible(4));assertEquals(-1,v.displayedIndex(4));
        assertEquals(-1,v.row(2));assertEquals(5,v.displayedIndex(5));
    }

    @Test void emptyAndLastPageClampsAndCounterFitsBetweenArrows(){
        var v=new EngineeringRecipeView();v.bind(recipes(95));for(int i=0;i<25;i++)v.movePage(1);
        assertEquals(18,v.page());assertEquals("19/19",v.counter());assertFalse(v.hasNext());
        assertEquals(90,v.chooseVisible(0));assertEquals(90,v.displayedIndex(90));
        // Five glyphs (default digit/slash advances at most six GUI pixels each).
        assertTrue(v.counter().length()*6<=EngineeringRecipeView.COUNTER_WIDTH);
        int left=EngineeringRecipeView.COUNTER_CENTER-EngineeringRecipeView.COUNTER_WIDTH/2;
        int right=EngineeringRecipeView.COUNTER_CENTER+EngineeringRecipeView.COUNTER_WIDTH/2;
        assertTrue(left>EngineeringRecipeView.PREV_X+EngineeringRecipeView.ARROW_WIDTH);
        assertTrue(right<EngineeringRecipeView.NEXT_X);
        v.bind(List.of());assertEquals("1/1",v.counter());assertEquals(-1,v.chooseVisible(90));assertEquals(-1,v.displayedIndex(90));
        assertFalse(v.request(90));assertFalse(v.hasNext());assertFalse(v.hasPrevious());
    }
}
