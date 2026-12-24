package ru.custommusic;

import java.util.*;
/** Bounded personal, one-controller admission book. Entries are immutable selection receipts. */
final class CinemaTicketBook {
 static final int MAX=16,PENDING=1,GUEST=2,HOST=3;
 record Entry(UUID actor,int code,int state,UUID token){
  Entry{Objects.requireNonNull(actor);if(code<1||code>30000||state<PENDING||state>HOST||(state==PENDING)!=(token==null))throw new IllegalArgumentException("Bad ticket");}
 }
 private final Map<UUID,Entry> rows=new HashMap<>();
 Entry find(UUID actor){return rows.get(actor);}
 List<Entry> entries(){return rows.values().stream().sorted(Comparator.comparingInt(Entry::code)).toList();}
 Entry request(UUID actor){
  var current=find(actor);if(current!=null)return current;if(actor==null||rows.size()>=MAX)return null;
  int code=java.util.concurrent.ThreadLocalRandom.current().nextInt(1,30001);
  var used=new HashSet<Integer>();for(var e:rows.values())used.add(e.code());
  while(used.contains(code))code=code==30000?1:code+1;
  var row=new Entry(actor,code,PENDING,null);rows.put(actor,row);return row;
 }
 Entry change(Entry receipt,int role){
  if(receipt==null||find(receipt.actor())!=receipt||receipt.state()!=PENDING||(role!=GUEST&&role!=HOST))return null;
  var row=new Entry(receipt.actor(),receipt.code(),role,UUID.randomUUID());rows.put(row.actor(),row);return row;
 }
 boolean revoke(Entry receipt){return receipt!=null&&find(receipt.actor())==receipt&&rows.remove(receipt.actor(),receipt);}
 boolean restore(Entry row){
  if(rows.size()>=MAX||rows.containsKey(row.actor())||rows.values().stream().anyMatch(r->r.code()==row.code()||(row.token()!=null&&row.token().equals(r.token()))))return false;
  rows.put(row.actor(),row);return true;
 }
}
