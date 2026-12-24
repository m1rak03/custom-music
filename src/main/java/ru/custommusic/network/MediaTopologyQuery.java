package ru.custommusic.network;

import java.util.*;
import java.util.function.Function;

/** Read-only, bounded projection of a six-neighbour graph onto the viewer's visible nodes. */
public final class MediaTopologyQuery {
    public static final int MAX_NODES=256,MAX_EDGES=768;
    public record Link(int from,int to){}
    public record Result<N>(List<N> nodes,List<Link> edges,boolean truncated) {
        public Result {nodes=List.copyOf(nodes);edges=List.copyOf(edges);}
    }
    private MediaTopologyQuery(){}
    private static boolean linked(CableGraph.Kind a,CableGraph.Kind b){
        return a==CableGraph.Kind.CABLE||b==CableGraph.Kind.CABLE||a==CableGraph.Kind.RELAY||b==CableGraph.Kind.RELAY;
    }
    /** Only a nonnull visible kind can be inspected or traversed. Hidden, unloaded and out-of-scope
     * positions are indistinguishable; they never set truncated. Neighbours are at most six
     * cardinal positions. Non-selected visible nodes at a cap are never expanded. */
    public static <N> Result<N> collect(N anchor,Function<N,CableGraph.Kind> visibleKind,
            Function<N,? extends Collection<N>> neighbours,Comparator<N> order,int maxNodes,int maxEdges){
        if(maxNodes<1||maxNodes>MAX_NODES||maxEdges<0||maxEdges>MAX_EDGES)throw new IllegalArgumentException("Invalid topology budget");
        var kinds=new HashMap<N,CableGraph.Kind>();
        var first=visibleKind.apply(anchor);if(first==null)return new Result<>(List.of(),List.of(),false);
        kinds.put(anchor,first);
        var nodes=new ArrayList<N>();var indexes=new HashMap<N,Integer>();nodes.add(anchor);indexes.put(anchor,0);
        var edges=new LinkedHashSet<Link>();boolean truncated=false;
        for(int i=0;i<nodes.size();i++){
            N at=nodes.get(i);var adjacent=neighbours.apply(at);
            if(adjacent.size()>6)throw new IllegalArgumentException("Non-cardinal topology neighbours");
            var sorted=new ArrayList<N>(new LinkedHashSet<>(adjacent));sorted.sort(order);
            for(N next:sorted){
                if(at.equals(next))continue;
                if(!kinds.containsKey(next))kinds.put(next,visibleKind.apply(next));
                var other=kinds.get(next);if(other==null||!linked(kinds.get(at),other))continue;
                Integer j=indexes.get(next);
                if(j==null){
                    if(nodes.size()>=maxNodes||edges.size()>=maxEdges){truncated=true;continue;}
                    j=nodes.size();nodes.add(next);indexes.put(next,j);
                }
                var edge=new Link(Math.min(i,j),Math.max(i,j));
                if(edges.contains(edge))continue;
                if(edges.size()>=maxEdges){truncated=true;continue;}
                edges.add(edge);
            }
        }
        return new Result<>(nodes,new ArrayList<>(edges),truncated);
    }
}
