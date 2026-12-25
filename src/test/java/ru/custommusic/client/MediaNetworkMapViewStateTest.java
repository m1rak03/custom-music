package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MediaNetworkMapViewStateTest {
    private static final UUID DEVICE=UUID.randomUUID();
    private static MediaNetworkMapViewState.Scope scope(){
        return new MediaNetworkMapViewState.Scope(new Object(),new Object(),new Object(),new Object(),new Object(),new Object(),"anchor",DEVICE,17);
    }
    @Test void onlyExactActiveDesktopLevelConnectionMenuAnchorAndNonceCanAccept(){
        var scope=scope();var view=new MediaNetworkMapViewState(scope);
        var first=view.begin(0);view.invalidate();var second=view.begin(1);
        assertFalse(view.accept(scope,"anchor",DEVICE,17,first.nonce(),20));
        assertFalse(view.accept(scope(),"anchor",DEVICE,17,second.nonce(),20));
        assertFalse(view.accept(new MediaNetworkMapViewState.Scope(scope.level(),scope.connection(),scope.player(),new Object(),scope.desktop(),scope.anchor(),"anchor",DEVICE,17),"anchor",DEVICE,17,second.nonce(),20));
        assertFalse(view.accept(new MediaNetworkMapViewState.Scope(scope.level(),scope.connection(),scope.player(),scope.menu(),scope.desktop(),new Object(),"anchor",DEVICE,17),"anchor",DEVICE,17,second.nonce(),20));
        assertFalse(view.accept(scope,"replacement",DEVICE,17,second.nonce(),20));
        assertFalse(view.accept(scope,"anchor",UUID.randomUUID(),17,second.nonce(),20));
        assertFalse(view.accept(scope,"anchor",DEVICE,18,second.nonce(),20));
        assertTrue(view.accept(scope,"anchor",DEVICE,17,second.nonce(),20));
        assertFalse(view.accept(scope,"anchor",DEVICE,17,second.nonce(),20));
    }
    @Test void reopeningSameAnchorGetsUniqueNonce(){
        var scope=scope();var one=new MediaNetworkMapViewState(scope);var two=new MediaNetworkMapViewState(scope);
        var a=one.begin(10);var b=two.begin(10);
        assertNotEquals(a.nonce(),b.nonce());
        assertFalse(two.accept(scope,"anchor",DEVICE,17,a.nonce(),20));assertTrue(two.accept(scope,"anchor",DEVICE,17,b.nonce(),20));
    }
    @Test void lateMatchingResponseIsRejectedBeforeAnyTimeoutTick(){
        var scope=scope();var view=new MediaNetworkMapViewState(scope);
        var late=view.begin(100);
        assertFalse(view.accept(scope,"anchor",DEVICE,17,late.nonce(),6100),"Deadline applies at packet callback");
        assertTrue(view.timedOut(6100));view.invalidate();
        var retry=view.begin(6101);
        assertFalse(view.accept(scope,"anchor",DEVICE,17,late.nonce(),6102));
        assertTrue(view.accept(scope,"anchor",DEVICE,17,retry.nonce(),12100),"Last instant before deadline is accepted");
    }
    @Test void refreshRateTimeoutAndExpiryAreBounded(){
        var throttle=new MediaNetworkMapViewState.Throttle();
        assertTrue(throttle.acquire(100));assertFalse(throttle.acquire(1199));assertTrue(throttle.acquire(1200));
        var view=new MediaNetworkMapViewState(scope());view.begin(100);
        assertFalse(view.timedOut(6099));assertTrue(view.timedOut(6100));view.invalidate();assertFalse(view.waiting());
        assertFalse(MediaNetworkMapViewState.expired(100,8099));assertTrue(MediaNetworkMapViewState.expired(100,8100));
    }
    @Test void topologyRequiresConnectedPhysicalCableEdgesAndUniqueRelativeNodes(){
        var origin=new MediaNetworkMapViewState.NodeKey(0,0,0,"COMPUTER");
        var cable=new MediaNetworkMapViewState.NodeKey(1,0,0,"CABLE");
        var display=new MediaNetworkMapViewState.NodeKey(2,0,0,"DISPLAY");
        var nodes=List.of(origin,cable,display);var edges=List.of(new MediaNetworkMapViewState.Link(0,1),new MediaNetworkMapViewState.Link(1,2));
        assertTrue(MediaNetworkMapViewState.validTopology(nodes,edges));
        assertTrue(MediaNetworkMapViewState.validTopology(List.of(origin),List.of()));
        assertFalse(MediaNetworkMapViewState.validTopology(nodes,List.of(edges.getFirst())));
        assertFalse(MediaNetworkMapViewState.validTopology(nodes,List.of(new MediaNetworkMapViewState.Link(0,2))));
        assertFalse(MediaNetworkMapViewState.validTopology(nodes,List.of(new MediaNetworkMapViewState.Link(0,3))));
        assertFalse(MediaNetworkMapViewState.validTopology(nodes,List.of(edges.getFirst(),edges.getFirst())));
        assertFalse(MediaNetworkMapViewState.validTopology(List.of(origin,new MediaNetworkMapViewState.NodeKey(0,0,0,"CABLE")),List.of()));
        assertFalse(MediaNetworkMapViewState.validTopology(List.of(origin,new MediaNetworkMapViewState.NodeKey(Integer.MIN_VALUE,0,0,"CABLE")),List.of()));
        assertFalse(MediaNetworkMapViewState.validTopology(List.of(cable,origin),List.of(edges.getFirst())));
        assertFalse(MediaNetworkMapViewState.validTopology(List.of(origin,new MediaNetworkMapViewState.NodeKey(1,0,0,"DISPLAY")),List.of(edges.getFirst())));
    }
    @Test void maximumBoundAndPageCount(){
        var nodes=new ArrayList<MediaNetworkMapViewState.NodeKey>();var edges=new ArrayList<MediaNetworkMapViewState.Link>();
        nodes.add(new MediaNetworkMapViewState.NodeKey(0,0,0,"COMPUTER"));
        int prior=0;
        for(int i=1;i<256;i++){
            int y=i/32,x=i%32;
            // Snake across adjacent rows to produce a valid bounded connected graph.
            if(y%2!=0)x=31-x;
            nodes.add(new MediaNetworkMapViewState.NodeKey(x,y,0,"CABLE"));edges.add(new MediaNetworkMapViewState.Link(prior,i));prior=i;
        }
        assertTrue(MediaNetworkMapViewState.validTopology(nodes,edges));
        nodes.add(new MediaNetworkMapViewState.NodeKey(0,9,0,"CABLE"));
        assertFalse(MediaNetworkMapViewState.validTopology(nodes,edges));
        assertEquals(36,MediaNetworkMapViewState.lastPage(256,7));assertEquals(0,MediaNetworkMapViewState.lastPage(0,7));
    }
    @Test void scaledSmallAndWideScreensKeepGraphListDetailsPaginationSeparate(){
        for(int[] dims:new int[][]{{280,180},{320,240},{640,360},{690,400},{1920,1080}}){
            var l=MediaNetworkMapViewState.Layout.fit(dims[0],dims[1]);
            assertTrue(l.x()>=0&&l.x()+l.content()<=l.width());
            assertTrue(l.listX()+l.listWidth()==l.x()+l.content());
            assertTrue(l.graphWidth()>0&&l.listWidth()>0);
            assertTrue(l.rowY(6)+18<l.paginationY());
            assertTrue(l.paginationY()+18<l.panelsBottom());
            assertTrue(l.panelsBottom()<l.detailsY());
            assertTrue(l.detailsY()+72<l.footerY());
            assertTrue(l.footerY()+20<=l.height());
            assertTrue(l.width()*l.scale()<=dims[0]+1&&l.height()*l.scale()<=dims[1]+1);
        }
    }
}
