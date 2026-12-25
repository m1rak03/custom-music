package ru.custommusic.network;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RouteSubscribersTest {
    private record Key(int id){
        static int hashes;
        @Override public int hashCode(){hashes++;return id;}
    }
    @Test void reroutingOneOutputDoesNotScanThousandsOfOtherSources(){
        var routes=new RouteSubscribers<Key>();
        int count=20_000;
        for(int i=0;i<count;i++)routes.assign(new Key(i),new Key(count+i));
        Key.hashes=0;
        routes.assign(new Key(0),new Key(count+1));
        int hashes=Key.hashes;
        assertTrue(hashes<32,"A single edit must not visit all independent source subscriptions: "+hashes);
        assertTrue(routes.outputs(new Key(count)).isEmpty());
        assertEquals(Set.of(new Key(0),new Key(1)),Set.copyOf(routes.outputs(new Key(count+1))));
        routes.assign(new Key(0),null);
        assertEquals(Set.of(new Key(1)),Set.copyOf(routes.outputs(new Key(count+1))));
        assertEquals(Set.of(new Key(count-1)),Set.copyOf(routes.outputs(new Key(2*count-1))));
    }
    @Test void repeatedRebindAndUnloadNeverLeaveStaleSubscribers(){
        var routes=new RouteSubscribers<Integer>();var expected=new HashMap<Integer,Integer>();var rnd=new Random(2121);
        for(int i=0;i<2000;i++){
            int output=rnd.nextInt(30),source=rnd.nextInt(10);
            Integer next=source==9?null:source;
            routes.assign(output,next);
            if(next==null)expected.remove(output);else expected.put(output,next);
            for(int s=0;s<9;s++){
                var expectedOutputs=new HashSet<Integer>();
                for(var e:expected.entrySet())if(e.getValue().equals(s))expectedOutputs.add(e.getKey());
                assertEquals(expectedOutputs,Set.copyOf(routes.outputs(s)));
            }
        }
        for(int output=0;output<30;output++)routes.assign(output,null);
        for(int s=0;s<9;s++)assertTrue(routes.outputs(s).isEmpty());
    }
}
