package ru.custommusic.client;

import java.util.*;
import java.util.function.BooleanSupplier;

/** One local routing decision: only already-observed, compatible PCM can displace an already-playing legacy source.
 * Identity of the actual output object and exact current route matter. A reservation is made before channel allocation,
 * so a preferred source can take over a channel occupied by the previous source rather than deadlocking at the cap.
 * Readiness uses the existing decoder's PCM freshness window (no new artificial timer).
 * Main-thread only; never opens a player, starts a source, resolves media or alters gain settings. */
final class SpeakerMediaClaims<K,S>{
 record Route(UUID device,long position){Route{Objects.requireNonNull(device);}}
 private record ClaimSet<S>(IdentityHashMap<S,Route> outputs,BooleanSupplier live){}
 private final Map<K,ClaimSet<S>> producers=new HashMap<>();
 static boolean mediaWins(boolean preferred,boolean legacyPlaying,boolean pcmReady){
  return pcmReady&&(preferred||!legacyPlaying);
 }
 void replace(K producer,Map<S,Route> candidates,BooleanSupplier live){
  if(candidates.isEmpty()){clear(producer);return;}
  producers.put(Objects.requireNonNull(producer),new ClaimSet<>(new IdentityHashMap<>(candidates),Objects.requireNonNull(live)));
 }
 void clear(K producer){producers.remove(producer);}
 void withdraw(S exact){for(var it=producers.values().iterator();it.hasNext();){var c=it.next();c.outputs.remove(exact);if(c.outputs.isEmpty())it.remove();}}
 boolean owns(K producer,S exact,Route route){
  var c=producers.get(producer);return route!=null&&c!=null&&route.equals(c.outputs.get(exact))&&c.live.getAsBoolean();
 }
 boolean ready(S exact,Route route){
  if(route==null)return false;
  for(var c:producers.values())if(route.equals(c.outputs.get(exact))&&c.live.getAsBoolean())return true;
  return false;
 }
}
