package ru.custommusic;
import java.util.*;
import java.util.function.Function;

/** One server-thread registry; all actor keys are exact connection/player identities, not account UUIDs.
 * Event content and speaker projections are supplied by the production ACL resolver. */
final class AnnouncementConsentBook<A,E,S> {
 static final int MAX_EVENTS=4,MAX_LISTENERS=8,MAX_TICKS=600,OFFER_TICKS=100;
 record Event<A,E>(A host,UUID id,E scope,long start,long end){boolean live(long now){return now>=start&&now<end;}}
 record Offer<A,E,S>(UUID token,Event<A,E> event,S projection,long created){boolean live(long now){return now>=created&&now-created<OFFER_TICKS&&event.live(now);}}
 record Listener<A,E,S>(A actor,UUID lease,Event<A,E> event,S projection){}
 private final Map<A,Event<A,E>> events=new IdentityHashMap<>();
 private final Map<A,List<Offer<A,E,S>>> offers=new IdentityHashMap<>(); // pruned by expiry and player lifecycle
 private final Map<A,Listener<A,E,S>> listeners=new IdentityHashMap<>();
 Event<A,E> open(A host,E scope,long now,int duration){
  if(host==null||scope==null||duration<1||duration>MAX_TICKS||now<0||now>Long.MAX_VALUE-duration||events.containsKey(host)||events.size()>=MAX_EVENTS)return null;
  var event=new Event<>(host,UUID.randomUUID(),scope,now,now+duration);events.put(host,event);return event;
 }
 List<Event<A,E>> events(){return List.copyOf(events.values());}
 Event<A,E> event(A host){return events.get(host);}
 List<Listener<A,E,S>> listeners(){return List.copyOf(listeners.values());}
 Listener<A,E,S> listener(A p){return listeners.get(p);}
 int count(Event<A,E> e){return (int)listeners.values().stream().filter(v->v.event==e).count();}
 List<Offer<A,E,S>> offer(A p,long now,Function<Event<A,E>,S> resolve){
  // Replace any earlier pending list. No grants happen during a query.
  offers.remove(p);if(p==null||listeners.containsKey(p))return List.of();var result=new ArrayList<Offer<A,E,S>>();
  for(var event:List.copyOf(events.values())){
   if(p==event.host||!event.live(now)||count(event)>=MAX_LISTENERS)continue;
   S scope=resolve.apply(event);if(scope!=null&&events.get(event.host)==event)result.add(new Offer<>(UUID.randomUUID(),event,scope,now));
  }
  var copy=List.copyOf(result);if(!copy.isEmpty())offers.put(p,copy);return copy;
 }
 Listener<A,E,S> join(A p,UUID token,long now,Function<Event<A,E>,S> resolve){
  var pending=offers.remove(p);if(p==null||token==null||pending==null||listeners.containsKey(p))return null;
  var offer=pending.stream().filter(v->v.token.equals(token)).findFirst().orElse(null);
  if(offer==null||!offer.live(now)||events.get(offer.event.host)!=offer.event||p==offer.event.host||count(offer.event)>=MAX_LISTENERS)return null;
  S current=resolve.apply(offer.event);if(current==null||!current.equals(offer.projection)||events.get(offer.event.host)!=offer.event)return null;
  var guest=new Listener<>(p,UUID.randomUUID(),offer.event,current);listeners.put(p,guest);return guest;
 }
 Listener<A,E,S> leave(A p){offers.remove(p);return listeners.remove(p);}
 List<Listener<A,E,S>> close(A host){
  var event=events.remove(host);if(event==null)return List.of();
  offers.entrySet().removeIf(row->row.getValue().stream().anyMatch(o->o.event==event));
  var removed=new ArrayList<Listener<A,E,S>>();for(var v:listeners.values())if(v.event==event)removed.add(v);
  for(var v:removed)listeners.remove(v.actor);return List.copyOf(removed);
 }
 void forget(A p){leave(p);close(p);}
 void pruneOffers(long now){offers.entrySet().removeIf(row->row.getValue().stream().noneMatch(o->o.live(now)));}
}
