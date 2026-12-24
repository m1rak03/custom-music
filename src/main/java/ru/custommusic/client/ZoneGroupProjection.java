package ru.custommusic.client;

import java.util.*;

/** Intersection of already admitted visible speaker handles and the user's named groups.
 * An unresolved handle never produces an entity lookup or a new listener output. */
final class ZoneGroupProjection {
    record Selection<K>(Set<K> available,Set<K> focused){}
    private ZoneGroupProjection(){}
    static <K> Selection<K> resolve(Map<Integer,K> visible,List<List<Integer>> groups,int index){
        if(visible==null||groups==null||visible.size()>256||groups.size()>16||index<0||index>=groups.size())return null;
        Set<K> available=Collections.newSetFromMap(new IdentityHashMap<>()),focused=Collections.newSetFromMap(new IdentityHashMap<>());
        for(int i=0;i<groups.size();i++){
            var row=groups.get(i);if(row==null||row.size()>16)return null;
            for(Integer handle:row){if(handle==null||handle<=0)continue;K output=visible.get(handle);if(output==null)continue;
                available.add(output);if(i==index)focused.add(output);
            }
        }
        return focused.isEmpty()?null:new Selection<>(Collections.unmodifiableSet(available),Collections.unmodifiableSet(focused));
    }
}
