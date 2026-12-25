package ru.custommusic.network;

import java.util.*;

/** One reverse entry per routed output. Local source edits never walk unrelated networks. */
final class RouteSubscribers<N> {
    private final Map<N,N> byOutput=new HashMap<>();
    private final Map<N,Set<N>> bySource=new HashMap<>();

    void assign(N output,N source){
        var old=byOutput.get(output);
        if(Objects.equals(old,source))return;
        if(old!=null){
            var outputs=bySource.get(old);
            outputs.remove(output);
            if(outputs.isEmpty())bySource.remove(old);
        }
        if(source==null)byOutput.remove(output);
        else{
            byOutput.put(output,source);
            bySource.computeIfAbsent(source,k->new HashSet<>()).add(output);
        }
    }
    /** Called only by server-thread reconciliation, not shared with a packet or another thread. */
    Collection<N> outputs(N source){
        var outputs=bySource.get(source);
        return outputs==null?Set.of():Collections.unmodifiableSet(outputs);
    }
}
