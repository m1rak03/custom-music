package ru.custommusic;

import java.util.*;

/** Server-thread registry for video viewing leases. Per-viewer/device revocation is centralized here. */
final class VideoWatchRegistry<L,P> {
 static final long TTL_MS=10_000;
 record Watch<P>(P pos,long seen){}
 @FunctionalInterface interface Revocation<L>{void revoke(L level,UUID device,UUID viewer);}
 private final Map<L,Map<UUID,Map<UUID,Watch<P>>>> levels=new IdentityHashMap<>();
 private final Revocation<L> revocation;
 VideoWatchRegistry(Revocation<L> revocation){this.revocation=Objects.requireNonNull(revocation);}

 /** Called only after the actual display and player have passed the server's view checks. */
 boolean admit(L level,UUID device,UUID viewer,P pos,long now,int limit){
  if(limit<1)return false;
  // A viewer occupies only one dimension. Expired watches must not consume its limit.
  for(var old:List.copyOf(levels.keySet()))for(var id:devices(old)){
   var watch=watch(old,id,viewer);
   if(watch!=null&&(old!=level||now-watch.seen()>TTL_MS||id.equals(device)&&!watch.pos().equals(pos)))remove(old,id,viewer);
  }
  var groups=levels.get(level);
  if(groups!=null&&!groups.getOrDefault(device,Map.of()).containsKey(viewer)
      &&groups.values().stream().filter(g->g.containsKey(viewer)).count()>=limit)return false;
  levels.computeIfAbsent(level,k->new HashMap<>()).computeIfAbsent(device,k->new HashMap<>())
      .put(viewer,new Watch<>(pos,now));
  return true;
 }

 /** Control/state replies do not renew a watch or admit a viewer; only WATCH does. */
 boolean authorized(L level,UUID device,UUID viewer,P pos,long now){
  var watch=watch(level,device,viewer);
  if(watch==null)return false;
  if(now-watch.seen()>TTL_MS){remove(level,device,viewer);return false;}
  return watch.pos().equals(pos);
 }
 private Watch<P> watch(L level,UUID device,UUID viewer){var groups=levels.get(level);if(groups==null)return null;var viewers=groups.get(device);return viewers==null?null:viewers.get(viewer);}
 Map<UUID,Watch<P>> viewers(L level,UUID device){var groups=levels.get(level);if(groups==null)return Map.of();var viewers=groups.get(device);return viewers==null?Map.of():Map.copyOf(viewers);}
 Set<UUID> devices(L level){var groups=levels.get(level);return groups==null?Set.of():Set.copyOf(groups.keySet());}
 boolean leave(L level,UUID device,UUID viewer,P pos){var watch=watch(level,device,viewer);return watch!=null&&watch.pos().equals(pos)&&remove(level,device,viewer);}
 boolean remove(L level,UUID device,UUID viewer){
  var groups=levels.get(level);if(groups==null)return false;
  var viewers=groups.get(device);if(viewers==null||viewers.remove(viewer)==null)return false;
  if(viewers.isEmpty())groups.remove(device);if(groups.isEmpty())levels.remove(level);
  revocation.revoke(level,device,viewer);return true;
 }
 void removeDevice(L level,UUID device){for(var viewer:viewers(level,device).keySet())remove(level,device,viewer);}
 void removeUser(UUID viewer){for(var level:List.copyOf(levels.keySet()))for(var device:devices(level))remove(level,device,viewer);}
 void removeLevel(L level){for(var device:devices(level))removeDevice(level,device);}
 void clear(){for(var level:List.copyOf(levels.keySet()))removeLevel(level);}
}
