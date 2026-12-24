package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.client.MediaNetworkMapLayout.*;

class MediaNetworkMapLayoutTest {
    @Test void emptyFlatAndVerticalMapsPreserveReadableDirections(){
        assertEquals(List.of(),project(List.of(),20,30,100,80));
        var flat=project(List.of(new Position(-10,5,-10),new Position(10,5,-10),new Position(10,5,10)),20,30,100,80);
        assertEquals(flat.get(0).y(),flat.get(1).y());assertTrue(flat.get(0).x()<flat.get(1).x());
        assertEquals(flat.get(1).x(),flat.get(2).x());assertTrue(flat.get(1).y()<flat.get(2).y());
        var vertical=project(List.of(new Position(0,-10,0),new Position(0,0,0),new Position(0,10,0)),20,30,100,80);
        assertEquals(vertical.get(0).x(),vertical.get(2).x());
        assertTrue(vertical.get(0).y()>vertical.get(1).y());assertTrue(vertical.get(1).y()>vertical.get(2).y());
    }

    @Test void mixedLevelsAdaptAndKeepDuplicatePositionsSelectableThroughIndex(){
        var nodes=List.of(new Position(0,0,0),new Position(0,10,0),new Position(10,0,0),new Position(0,0,10),new Position(0,0,0));
        var pixels=project(nodes,0,0,240,180);
        assertEquals(nodes.size(),pixels.size());assertEquals(pixels.get(0),pixels.get(4));
        assertEquals(4,new HashSet<>(pixels).size(),"Vertical node must not disappear on the top-down plane");
        var collision=pixels.get(0);
        assertEquals(0,nearest(pixels,collision.x(),collision.y(),0,i->true));
        assertEquals(4,nearest(pixels,collision.x(),collision.y(),0,i->i==4));
        assertEquals(-1,nearest(pixels,collision.x(),collision.y(),0,i->i==1));
    }

    @Test void deterministicProjectionRegardlessOfInputOrder(){
        var nodes=new ArrayList<Position>();
        for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++)nodes.add(new Position(x,y,z));
        var pixels=project(nodes,30,100,218,142);var mapping=new HashMap<Position,Pixel>();
        for(int i=0;i<nodes.size();i++)mapping.put(nodes.get(i),pixels.get(i));
        Collections.shuffle(nodes,new Random(42));var shuffled=project(nodes,30,100,218,142);
        for(int i=0;i<nodes.size();i++)assertEquals(mapping.get(nodes.get(i)),shuffled.get(i));
    }

    @Test void extremesAndTinyViewportsStayWithinIntegerCoordinates(){
        var nodes=List.of(new Position(Integer.MIN_VALUE,Integer.MAX_VALUE,Integer.MIN_VALUE),
            new Position(Integer.MAX_VALUE,Integer.MIN_VALUE,Integer.MAX_VALUE),new Position(0,0,0));
        for(int[] box:new int[][]{{0,0,1,1},{-15,-20,0,-10},{Integer.MAX_VALUE-2,Integer.MAX_VALUE-4,200,200},
                {Integer.MIN_VALUE,Integer.MIN_VALUE,Integer.MAX_VALUE,Integer.MAX_VALUE},{20,30,24,15}}){
            var pixels=project(nodes,box[0],box[1],box[2],box[3]);
            long maxX=Math.min(Integer.MAX_VALUE,(long)box[0]+Math.max(1,box[2])-1L);
            long maxY=Math.min(Integer.MAX_VALUE,(long)box[1]+Math.max(1,box[3])-1L);
            assertEquals(nodes.size(),pixels.size());
            for(var p:pixels){
                assertTrue(p.x()>=box[0]&&p.x()<=maxX);assertTrue(p.y()>=box[1]&&p.y()<=maxY);
            }
        }
    }

    @Test void hitTestingBoundedDeterministicAndRespectsFilter(){
        var markers=List.of(new Pixel(2,0),new Pixel(-2,0),new Pixel(0,4),new Pixel(0,0));
        assertEquals(3,nearest(markers,0,0,4,i->true));
        assertEquals(0,nearest(markers,0,0,2,i->i<2));
        assertEquals(1,nearest(markers,0,0,2,i->i==1));
        assertEquals(-1,nearest(markers,0,0,1,i->i<3));
        assertEquals(-1,nearest(markers,Double.NaN,0,10,i->true));
        assertEquals(-1,nearest(markers,0,Double.POSITIVE_INFINITY,10,i->true));
        assertEquals(-1,nearest(markers,0,0,-1,i->true));
        assertEquals(0,nearest(List.of(new Pixel(Integer.MAX_VALUE,0)),Integer.MAX_VALUE,0,0,i->true));
    }

    @Test void maximumSnapshotProjectionAndSelectionHaveHardNodeBounds(){
        var nodes=new ArrayList<Position>();
        for(int i=0;i<MAX_NODES;i++)nodes.add(new Position(i%16,(i/16)%4,i/4));
        var pixels=project(nodes,5,10,320,180);
        assertEquals(MAX_NODES,pixels.size());
        var calls=new AtomicInteger();nearest(pixels,160,90,1000,i->{calls.incrementAndGet();return i%3==0;});
        assertEquals(MAX_NODES,calls.get(),"Inspect each eligible marker once, not pairwise or world-scanning");
        nodes.add(new Position(999,0,0));
        assertThrows(IllegalArgumentException.class,()->project(nodes,5,10,320,180));
        var tooMany=new ArrayList<>(pixels);tooMany.add(new Pixel(0,0));
        assertThrows(IllegalArgumentException.class,()->nearest(tooMany,0,0,5,i->true));
    }
}
