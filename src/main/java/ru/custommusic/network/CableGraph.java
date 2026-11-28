package ru.custommusic.network;
import java.util.*;
import java.util.function.Function;

/** Incremental six-neighbour graph. Queries are cached; traversal is iterative and bounded. */
public final class CableGraph<N> {
    public enum Kind { CABLE, SOURCE, SPEAKER, RELAY }
    public record Component<N>(Set<N> nodes,boolean overflow) {}
    private final Map<N,Kind> nodes=new HashMap<>();
    private final Map<N,Component<N>> cache=new HashMap<>();
    private final Set<Component<N>> oversized=Collections.newSetFromMap(new IdentityHashMap<>());
    private final Function<N,Collection<N>> neighbours;
    private int cableLimit,deviceLimit;
    private long traversals;
    public CableGraph(Function<N,Collection<N>> neighbours,int cables,int devices){this.neighbours=neighbours;limits(cables,devices);}
    public void limits(int cables,int devices){if(cables<1||devices<1)throw new IllegalArgumentException();if(cableLimit==cables&&deviceLimit==devices)return;cableLimit=cables;deviceLimit=devices;cache.clear();oversized.clear();}
    public Set<N> allNodes(){return Set.copyOf(nodes.keySet());}
    public void invalidate(){cache.clear();oversized.clear();}
    public Kind kind(N node){return nodes.get(node);}
    public long traversals(){return traversals;}
    public Set<N> update(N node,Kind kind){
        if(nodes.get(node)==kind)return Set.of();
        Set<N> affected=new HashSet<>();affected.add(node);affected.addAll(neighbours.apply(node));
        Set<Component<N>> invalid=Collections.newSetFromMap(new IdentityHashMap<>());
        for(N at:affected){Component<N> old=cache.get(at);if(old!=null)invalid.add(old);}
        // Oversized components are cached only up to the bound, so any topology change invalidates them.
        invalid.addAll(oversized);oversized.clear();
        for(Component<N> c:invalid){affected.addAll(c.nodes);for(N at:c.nodes)cache.remove(at,c);}
        if(kind==null)nodes.remove(node);else nodes.put(node,kind);
        return affected;
    }
    public Component<N> component(N start){
        Component<N> hit=cache.get(start);if(hit!=null)return hit;
        if(!nodes.containsKey(start))return new Component<>(Set.of(),false);
        traversals++;Set<N> seen=new HashSet<>();ArrayDeque<N> queue=new ArrayDeque<>();seen.add(start);queue.add(start);
        int cables=0,devices=0;boolean overflow=false;
        while(!queue.isEmpty()){
            N at=queue.remove();Kind kind=nodes.get(at);
            if(kind==Kind.CABLE)cables++;else devices++;
            if(cables>cableLimit||devices>deviceLimit){overflow=true;break;}
            for(N next:neighbours.apply(at)){Kind other=nodes.get(next);if(other!=null&&(kind==Kind.CABLE||other==Kind.CABLE||kind==Kind.RELAY||other==Kind.RELAY)&&seen.add(next))queue.add(next);}
        }
        Component<N> result=new Component<>(Set.copyOf(seen),overflow);if(overflow)oversized.add(result);for(N at:seen)cache.put(at,result);return result;
    }
}
