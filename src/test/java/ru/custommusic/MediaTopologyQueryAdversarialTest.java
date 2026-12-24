package ru.custommusic;

import org.junit.jupiter.api.Test;
import ru.custommusic.network.CableGraph;
import ru.custommusic.network.MediaTopologyQuery;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.*;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.network.CableGraph.Kind.*;

/** Pure bounded topology regressions; the provider is synthetic visible data,
 * never a Minecraft level or world/chunk loader. */
class MediaTopologyQueryAdversarialTest {
    record P(int x,int y,int z) {
        List<P> adjacent(){
            return List.of(new P(x-1,y,z),new P(x+1,y,z),new P(x,y-1,z),new P(x,y+1,z),new P(x,y,z-1),new P(x,y,z+1));
        }
        boolean nextTo(P p){return Math.abs((long)x-p.x)+Math.abs((long)y-p.y)+Math.abs((long)z-p.z)==1;}
    }
    static final Comparator<P> ORDER=Comparator.comparingInt(P::x).thenComparingInt(P::y).thenComparingInt(P::z);
    static final P ROOT=new P(0,0,0);
    private static MediaTopologyQuery.Result<P> collect(P anchor,Map<P,CableGraph.Kind> visible,int maxNodes,int maxEdges){
        return MediaTopologyQuery.collect(anchor,visible::get,P::adjacent,ORDER,maxNodes,maxEdges);
    }

    @Test void staleOrUnauthorizedAnchorDoesNotEvenAskForNeighbours(){
        var calls=new AtomicInteger();
        var result=MediaTopologyQuery.collect(ROOT,p->{calls.incrementAndGet();return null;},
            p->{throw new AssertionError("Hidden anchor expanded");},ORDER,256,768);
        assertEquals(1,calls.get());assertTrue(result.nodes().isEmpty());assertTrue(result.edges().isEmpty());assertFalse(result.truncated());
    }

    @Test void hiddenBridgeAndDisconnectedAssetsDoNotLeakOrRaiseTruncation(){
        P cable=new P(1,0,0),hidden=new P(2,0,0),otherCable=new P(3,0,0),remoteSpeaker=new P(4,0,0);
        Map<P,CableGraph.Kind> visible=Map.of(ROOT,SOURCE,cable,CABLE,otherCable,CABLE,remoteSpeaker,SPEAKER);
        var inspected=new HashMap<P,Integer>();var expanded=new HashSet<P>();
        var result=MediaTopologyQuery.collect(ROOT,p->{inspected.merge(p,1,Integer::sum);return visible.get(p);},
            p->{expanded.add(p);return p.adjacent();},ORDER,2,1);
        assertEquals(List.of(ROOT,cable),result.nodes());
        assertEquals(List.of(new MediaTopologyQuery.Link(0,1)),result.edges());
        assertFalse(result.truncated(),"A hidden node or a hidden branch is not a cap event");
        assertEquals(Set.of(ROOT,cable),expanded);assertTrue(inspected.containsKey(hidden));
        assertFalse(inspected.containsKey(otherCable));assertFalse(inspected.containsKey(remoteSpeaker));
        assertTrue(inspected.values().stream().allMatch(n->n==1),"Classify each candidate at most once, including hidden");
    }

    @Test void preservesCableAndRelayLinkRuleWithoutAdjacentDeviceBypass(){
        P speaker=new P(1,0,0),relay=new P(0,1,0),speaker2=new P(0,2,0);
        var isolated=collect(ROOT,Map.of(ROOT,SOURCE,speaker,SPEAKER),1,0);
        assertEquals(List.of(ROOT),isolated.nodes());assertFalse(isolated.truncated());
        var network=collect(ROOT,Map.of(ROOT,SOURCE,speaker,SPEAKER,relay,RELAY,speaker2,SPEAKER),4,6);
        assertEquals(List.of(ROOT,relay,speaker2),network.nodes());
        assertEquals(List.of(new MediaTopologyQuery.Link(0,1),new MediaTopologyQuery.Link(1,2)),network.edges());
        assertFalse(network.truncated());
    }

    @Test void loopsSelfReferencesAndRepeatedNeighboursYieldOnlyCanonicalEdges(){
        P a=new P(1,0,0),b=new P(0,1,0),c=new P(1,1,0);
        var visible=Map.of(ROOT,CABLE,a,CABLE,b,CABLE,c,CABLE);
        Function<P,List<P>> provider=p->{
            // At most six entries; include duplicates/self and physical cardinal edges.
            if(p.equals(ROOT))return List.of(ROOT,a,a,b,b);
            if(p.equals(a))return List.of(a,ROOT,ROOT,c);
            if(p.equals(b))return List.of(c,ROOT,ROOT);
            return List.of(a,b,c);
        };
        var inspected=new HashMap<P,Integer>();
        var result=MediaTopologyQuery.collect(ROOT,p->{inspected.merge(p,1,Integer::sum);return visible.get(p);},provider,ORDER,4,4);
        assertEquals(4,new HashSet<>(result.nodes()).size());assertEquals(4,result.edges().size());assertFalse(result.truncated());
        assertEquals(result.edges().size(),new HashSet<>(result.edges()).size());
        assertTrue(inspected.values().stream().allMatch(n->n==1));
        for(var edge:result.edges()){
            assertTrue(edge.from()<edge.to());assertTrue(result.nodes().get(edge.from()).nextTo(result.nodes().get(edge.to())));
        }
        assertThrows(UnsupportedOperationException.class,()->result.nodes().clear());
        assertThrows(UnsupportedOperationException.class,()->result.edges().clear());
    }

    @Test void edgeBudgetNeverReturnsOrphanNodesAndSignalsOnlyVisibleExcess(){
        P a=new P(1,0,0),b=new P(0,1,0),c=new P(1,1,0);
        var visible=Map.of(ROOT,CABLE,a,CABLE,b,CABLE,c,CABLE);
        var zero=collect(ROOT,visible,4,0);
        assertEquals(List.of(ROOT),zero.nodes());assertTrue(zero.edges().isEmpty());assertTrue(zero.truncated());
        var capped=collect(ROOT,visible,4,3);
        assertEquals(4,capped.nodes().size());assertEquals(3,capped.edges().size());assertTrue(capped.truncated());
        assertConnected(capped);
        var exact=collect(ROOT,visible,4,4);
        assertEquals(4,exact.edges().size());assertFalse(exact.truncated());
    }

    @Test void shuffledProviderOrderDoesNotChangeNodeIndexesOrEdges(){
        var visible=new HashMap<P,CableGraph.Kind>();
        for(int x=-3;x<=3;x++)for(int y=-2;y<=2;y++)for(int z=-3;z<=3;z++)visible.put(new P(x,y,z),CABLE);
        var expected=collect(ROOT,visible,128,384);
        for(int seed=0;seed<25;seed++){
            var random=new Random(seed);
            var actual=MediaTopologyQuery.collect(ROOT,visible::get,p->{var list=new ArrayList<>(p.adjacent());Collections.shuffle(list,random);return list;},ORDER,128,384);
            assertEquals(expected,actual);assertEquals(ROOT,actual.nodes().getFirst());
        }
        assertTrue(expected.truncated());assertConnected(expected);
    }

    @Test void hugeLazyComponentDoesNotExceedProviderBudget(){
        // Infinite conceptual six-neighbour cable grid. A traversal without
        // caps would not terminate; do not materialize or scan it.
        var inspected=new HashMap<P,Integer>();var expanded=new HashMap<P,Integer>();
        var result=MediaTopologyQuery.collect(ROOT,p->{inspected.merge(p,1,Integer::sum);return CABLE;},
            p->{expanded.merge(p,1,Integer::sum);return p.adjacent();},ORDER,
            MediaTopologyQuery.MAX_NODES,MediaTopologyQuery.MAX_EDGES);
        assertEquals(MediaTopologyQuery.MAX_NODES,result.nodes().size());
        assertTrue(result.edges().size()<=MediaTopologyQuery.MAX_EDGES);
        assertTrue(result.truncated());assertConnected(result);
        assertEquals(MediaTopologyQuery.MAX_NODES,expanded.size());
        assertTrue(expanded.values().stream().allMatch(n->n==1));
        assertTrue(inspected.size()<=1+6*MediaTopologyQuery.MAX_NODES);
        assertTrue(inspected.values().stream().allMatch(n->n==1));
        for(var edge:result.edges())assertTrue(result.nodes().get(edge.from()).nextTo(result.nodes().get(edge.to())));
    }

    @Test void invalidBudgetsAndNonCardinalProviderFailBeforeExpanding(){
        var inspected=new AtomicInteger();
        var invisible=(Function<P,CableGraph.Kind>)p->{inspected.incrementAndGet();return CABLE;};
        assertThrows(IllegalArgumentException.class,()->MediaTopologyQuery.collect(ROOT,invisible,P::adjacent,ORDER,0,1));
        assertThrows(IllegalArgumentException.class,()->MediaTopologyQuery.collect(ROOT,invisible,P::adjacent,ORDER,257,1));
        assertThrows(IllegalArgumentException.class,()->MediaTopologyQuery.collect(ROOT,invisible,P::adjacent,ORDER,256,-1));
        assertThrows(IllegalArgumentException.class,()->MediaTopologyQuery.collect(ROOT,invisible,P::adjacent,ORDER,256,769));
        assertEquals(0,inspected.get());
        assertThrows(IllegalArgumentException.class,()->MediaTopologyQuery.collect(ROOT,invisible,p->{
            var many=new ArrayList<>(p.adjacent());many.add(new P(99,99,99));return many;
        },ORDER,256,768));
        assertEquals(1,inspected.get(),"Reject over-six provider entries before inspecting them");
    }

    private static void assertConnected(MediaTopologyQuery.Result<P> result){
        var set=new HashSet<Integer>();set.add(0);
        boolean changed;
        do{
            changed=false;
            for(var edge:result.edges())if(set.contains(edge.from())||set.contains(edge.to())){
                changed|=set.add(edge.from());changed|=set.add(edge.to());
            }
        }while(changed);
        assertEquals(result.nodes().size(),set.size(),"All snapshot nodes connected to anchor");
    }
}
