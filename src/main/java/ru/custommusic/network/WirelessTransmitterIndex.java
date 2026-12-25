package ru.custommusic.network;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

/** Tick-local partition of the already-loaded transmitter snapshot by exact network identity.
 * Multiple transmitters on one network remain distinct; no world lookup or graph mutation. */
final class WirelessTransmitterIndex<T> {
    private final Map<UUID,List<T>> byNetwork;
    private WirelessTransmitterIndex(Map<UUID,List<T>> byNetwork){this.byNetwork=byNetwork;}
    static <T> WirelessTransmitterIndex<T> build(Iterable<T> devices,Predicate<T> isTransmitter,Function<T,UUID> network){
        var groups=new HashMap<UUID,List<T>>();
        for(T d:devices)if(d!=null&&isTransmitter.test(d)){
            UUID id=network.apply(d);
            if(id!=null)groups.computeIfAbsent(id,k->new ArrayList<>()).add(d);
        }
        return new WirelessTransmitterIndex<>(groups);
    }
    List<T> matching(UUID bound){return bound==null?List.of():byNetwork.getOrDefault(bound,List.of());}
    int networkCount(){return byNetwork.size();}
}
