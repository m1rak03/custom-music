package ru.custommusic;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.WireContinuity.*;
import java.util.*;
import org.junit.jupiter.api.Test;
class WireContinuityTest {
    static final Point ORIGIN = new Point(0,0,0);
    static Port cable(Family f, Face... faces) { int mask=0; for(var face:faces) mask|=1<<face.ordinal(); return new Port(f,mask); }
    static Result test(Map<Point,Port> world) { return trace(Face.EAST,p->world.getOrDefault(p,Port.EMPTY)); }
    @Test void emptyUnknownAndBackwardsAreNotContinuity() {
        assertEquals(State.NO_CABLE,test(Map.of()).state());
        assertEquals(State.UNKNOWN,test(Map.of(new Point(1,0,0),Port.UNSEEN)).state());
        var bad=test(Map.of(new Point(1,0,0),cable(Family.AUDIO,Face.EAST)));
        assertEquals(State.NO_CONTACT,bad.state());assertEquals(Family.AUDIO,bad.family());assertEquals(0,bad.segments());
    }
    @Test void followsOnlyReciprocalConnectionsOfOneCableFamily() {
        var start=cable(Family.MEDIA,Face.WEST,Face.EAST,Face.UP,Face.SOUTH);
        var world=Map.of(new Point(1,0,0),start,new Point(2,0,0),cable(Family.MEDIA,Face.WEST),
            new Point(1,1,0),cable(Family.AUDIO,Face.DOWN),new Point(1,0,1),cable(Family.MEDIA,Face.EAST));
        var observed=test(world); assertEquals(State.CONTACT,observed.state());assertEquals(Family.MEDIA,observed.family());
        assertEquals(2,observed.segments());assertFalse(observed.limited());assertFalse(observed.unseen());
    }
    @Test void visiblePhysicalLoopDoesNotCountOrReadAConductorTwice() {
        var all=cable(Family.AUDIO,Face.values()); var world=new HashMap<Point,Port>();
        for(var p:List.of(new Point(1,0,0),new Point(2,0,0),new Point(1,1,0),new Point(2,1,0)))world.put(p,all);
        Set<Point> reads=new HashSet<>(); var r=trace(Face.EAST,p->{assertTrue(reads.add(p));assertNotEquals(ORIGIN,p);return world.getOrDefault(p,Port.EMPTY);});
        assertEquals(4,r.segments());assertEquals(Family.AUDIO,r.family());
    }
    @Test void neverReadsOutsideRadiusNorOriginAndStopsAtBudget() {
        Set<Point> reads=new HashSet<>(); var all=cable(Family.MEDIA,Face.values());
        var r=trace(Face.EAST,p->{assertTrue(p.distance()<=RADIUS&&p.distance()>0);assertTrue(reads.add(p));return all;});
        assertTrue(r.limited());assertEquals(MAX_SEGMENTS,r.segments());assertTrue(reads.size()<=1+6*MAX_SEGMENTS);
    }
    @Test void edgeOfLoadedViewDoesNotPretendCableIsCut() {
        var world=new HashMap<Point,Port>();world.put(new Point(1,0,0),cable(Family.AUDIO,Face.EAST,Face.WEST));world.put(new Point(2,0,0),Port.UNSEEN);
        Result r=test(world);assertEquals(State.CONTACT,r.state());assertEquals(1,r.segments());assertTrue(r.unseen());assertFalse(r.limited());
        world.clear();for(int i=1;i<=RADIUS;i++)world.put(new Point(i,0,0),cable(Family.AUDIO,Face.WEST,Face.EAST));
        r=test(world);assertEquals(RADIUS,r.segments());assertTrue(r.limited());assertFalse(r.unseen());
    }
    @Test void changesAndRepairsAreObservedWithNoCachedPreviousTrace() {
        var world=new HashMap<Point,Port>();var part=cable(Family.MEDIA,Face.WEST,Face.EAST);
        for(int i=1;i<=3;i++)world.put(new Point(i,0,0),part);assertEquals(3,test(world).segments());
        world.remove(new Point(2,0,0));assertEquals(1,test(world).segments());
        world.put(new Point(2,0,0),part);assertEquals(3,test(world).segments());
    }
    @Test void sixSelectionsStartOnDifferentAdjacentFaces() {
        for(var face:Face.values()){var adj=ORIGIN.step(face);var r=trace(face,p->{assertEquals(adj,p);return cable(Family.MEDIA,face.opposite());});assertEquals(1,r.segments());}
    }
}
