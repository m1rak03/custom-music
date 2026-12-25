package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MediaLibraryViewStateTest {
    private static final UUID DEVICE=UUID.randomUUID(),A=UUID.randomUUID(),B=UUID.randomUUID(),C=UUID.randomUUID();
    private static MediaLibraryViewState.Context context(){
        return new MediaLibraryViewState.Context(new Object(),new Object(),new Object(),new Object(),new Object(),DEVICE);
    }
    @Test void changingSearchOrFilterInvalidatesReplyImmediatelyEvenDuringDebounce(){
        var context=context();var state=new MediaLibraryViewState(context);
        var old=state.begin(0,null,10);
        state.invalidate();
        assertNull(state.accept(context,DEVICE,old.nonce()));
        var newest=state.begin(0,List.of(A),20);
        assertNull(state.accept(context,DEVICE,old.nonce()));
        assertEquals(newest,state.accept(context,DEVICE,newest.nonce()));
        assertNull(state.accept(context,DEVICE,newest.nonce()),"A duplicate response cannot replace accepted data");
    }
    @Test void distinctScreensAndWorldConnectionMenuDeviceCannotReuseNonce(){
        var ctx=context();var first=new MediaLibraryViewState(ctx);var second=new MediaLibraryViewState(ctx);
        var one=first.begin(0,null,2);var two=second.begin(0,null,2);
        assertNotEquals(one.nonce(),two.nonce());
        assertNull(second.accept(ctx,DEVICE,one.nonce()));
        assertNull(second.accept(context(),DEVICE,two.nonce()));
        assertNull(second.accept(new MediaLibraryViewState.Context(ctx.level(),new Object(),ctx.player(),ctx.menu(),ctx.display(),DEVICE),DEVICE,two.nonce()));
        assertNull(second.accept(new MediaLibraryViewState.Context(ctx.level(),ctx.connection(),ctx.player(),new Object(),ctx.display(),DEVICE),DEVICE,two.nonce()));
        assertNull(second.accept(new MediaLibraryViewState.Context(ctx.level(),ctx.connection(),ctx.player(),ctx.menu(),new Object(),DEVICE),DEVICE,two.nonce()));
        assertNull(second.accept(ctx,UUID.randomUUID(),two.nonce()));
        assertEquals(two,second.accept(ctx,DEVICE,two.nonce()));
    }
    @Test void nullAllAndEmptyPersonalFilterAreNeverInterchangeable(){
        var state=new MediaLibraryViewState(context());
        assertNull(MediaLibraryViewState.filter(null));
        assertEquals(List.of(),MediaLibraryViewState.filter(List.of()));
        assertEquals(MediaLibraryViewState.filter(List.of(A,B)),MediaLibraryViewState.filter(List.of(B,A,A)));
        var empty=state.begin(0,List.of(),0);
        assertTrue(MediaLibraryViewState.validPage(empty,0,0,List.of()));
        assertFalse(MediaLibraryViewState.validPage(empty,0,1,List.of(A)));
        var selected=state.begin(0,List.of(A,B),1);
        assertTrue(MediaLibraryViewState.validPage(selected,0,1,List.of(B)));
        assertFalse(MediaLibraryViewState.validPage(selected,0,1,List.of(C)));
        assertFalse(MediaLibraryViewState.validPage(selected,0,2,List.of(A,A)));
        assertFalse(MediaLibraryViewState.validPage(selected,0,3,List.of(A,B,C)));
    }
    @Test void shrinkAndPageGeometryUseExactServerOffsetAndBoundaries(){
        var state=new MediaLibraryViewState(context());
        var request=state.begin(16,null,0);
        assertTrue(MediaLibraryViewState.validPage(request,7,7,List.of()));
        assertEquals(0,MediaLibraryViewState.lastPage(7));
        assertEquals(8,MediaLibraryViewState.lastPage(9));
        assertEquals(2040,MediaLibraryViewState.lastPage(2048));
        assertFalse(MediaLibraryViewState.validPage(request,0,7,List.of(A)));
        assertFalse(MediaLibraryViewState.validPage(request,16,2049,List.of()));
        assertFalse(MediaLibraryViewState.validPage(request,16,17,List.of()));
    }
    @Test void timeoutAndRetryDoNotAcceptOldReply(){
        var ctx=context();var state=new MediaLibraryViewState(ctx);
        var first=state.begin(8,null,100);
        assertFalse(state.timedOut(6099));assertTrue(state.timedOut(6100));
        state.invalidate();assertFalse(state.waiting());
        var retry=state.begin(8,null,6101);
        assertNull(state.accept(ctx,DEVICE,first.nonce()));assertEquals(retry,state.accept(ctx,DEVICE,retry.nonce()));
    }
    @Test void acceptedMetadataRequiresBoundedRevalidation(){
        assertFalse(MediaLibraryViewState.pageExpired(100,8099));
        assertTrue(MediaLibraryViewState.pageExpired(100,8100));
    }
    @Test void allEightRowsAndFooterFitSmallAndWideViewports(){
        for(int[] size:new int[][]{{320,180},{280,280},{480,270},{690,400},{1920,1080}}){
            var l=MediaLibraryViewState.Layout.fit(size[0],size[1]);
            assertTrue(l.x()>=0&&l.x()+l.contentWidth()<=l.width());
            assertTrue(l.rowY(7)+18<l.statusY());
            assertTrue(l.statusY()+27<l.footerY());
            assertTrue(l.footerY()+20<=l.height());
            assertTrue(l.width()*l.scale()<=size[0]+1&&l.height()*l.scale()<=size[1]+1);
            assertTrue(l.contentWidth()>=476,"action columns remain positive");
        }
    }
}
