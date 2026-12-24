package ru.custommusic.client;

import java.util.Objects;
import java.util.UUID;

/** Pure metadata gate and sampler. Never opens media, sends a command, or changes playback. */
final class MediaResumeTracker {
 static final long REMEMBER_INTERVAL_MS=5_000;
 static final long DECODER_TTL_MS=2_000;
 static final long WATCH_TTL_MS=1_500;
 private static final long MIN_POSITION_MS=1_000;
 private static final long SYNC_TOLERANCE_MS=2_500;
 private static final long END_TOLERANCE_MS=250;

 record DecoderSample(String generation,long appliedRevision,double seconds,double duration,
                      boolean paused,boolean ended,boolean seeking,int ready,int error,long observedAt){}
 record Candidate(UUID device,UUID asset,UUID session,long position,boolean completed,double distanceSquared){}

 /** Admit a logical library UUID only after the caller has checked world/device/view permission. */
 static Candidate eligible(UUID device,UUID asset,UUID session,long revision,boolean playing,boolean paused,
                           boolean loop,long expected,long seen,long now,double distanceSquared,DecoderSample decoder){
  if(device==null||asset==null||asset.equals(new UUID(0,0))||session==null||(!playing&&!paused)||decoder==null
      ||playing&&paused||revision!=decoder.appliedRevision()||!session.toString().equals(decoder.generation())
      ||!fresh(seen,now,WATCH_TTL_MS)||!fresh(decoder.observedAt(),now,DECODER_TTL_MS)
      ||decoder.ready()<2||decoder.ready()>4||decoder.error()!=0||decoder.seeking()||!Double.isFinite(distanceSquared)
      ||distanceSquared<0||distanceSquared>128d*128||expected<0||expected>PersonalMediaCollections.MAX_POSITION)return null;
  double seconds=decoder.seconds(),duration=decoder.duration();
  if(!Double.isFinite(seconds)||seconds<0||seconds>PersonalMediaCollections.MAX_POSITION/1000d
      ||!Double.isFinite(duration)||duration<0||duration>PersonalMediaCollections.MAX_POSITION/1000d)return null;
  long position=Math.round(seconds*1000),length=Math.round(duration*1000);
  if(Math.abs(position-expected)>SYNC_TOLERANCE_MS||length>0&&position>length+END_TOLERANCE_MS)return null;
  if(decoder.ended()){
   // A stopped/looping/replaced decoder or an unknown duration is not proof of completion.
   boolean complete=playing&&!loop&&decoder.paused()&&length>0
       &&Math.abs(position-length)<=END_TOLERANCE_MS&&expected>=length-END_TOLERANCE_MS;
   return complete?new Candidate(device,asset,session,position,true,distanceSquared):null;
  }
  if(decoder.paused()!=paused||position<MIN_POSITION_MS)return null;
  return new Candidate(device,asset,session,position,false,distanceSquared);
 }

 private static boolean fresh(long at,long now,long maxAge){long age=now-at;return age>=0&&age<=maxAge;}
 /** Exactly one recently observed valid display owns the sample; tie-breaking is stable, not HashMap order. */
 static Candidate nearer(Candidate a,Candidate b){
  if(a==null)return b;if(b==null)return a;
  int distance=Double.compare(a.distanceSquared(),b.distanceSquared());
  return distance<0||distance==0&&a.device().compareTo(b.device())<=0?a:b;
 }

 private PersonalMediaCollections store;
 private Candidate last;
 private long lastSavedPosition,lastRememberedAt;

 /** Remember bounded checkpoints, retaining the most recent valid position in memory for a close/outage. */
 PersonalMediaCollections observe(PersonalMediaCollections target,Candidate candidate,long now){
  PersonalMediaCollections previous=null;
  if(store!=target||!same(last,candidate)){
   previous=close();
   if(target==null||candidate==null)return previous;
   store=target;lastRememberedAt=now;lastSavedPosition=-1;
  }
  if(candidate.completed()){
   if(last==null||!last.completed())store.clearPosition(candidate.asset());
   lastSavedPosition=-1;last=candidate;
   return previous;
  }
  // Avoid immediately resurrecting an ended entry when delayed telemetry of the same session arrives.
  if(last!=null&&last.completed()&&candidate.position()>=last.position()-SYNC_TOLERANCE_MS)return previous;
  if(lastSavedPosition<0||now-lastRememberedAt>=REMEMBER_INTERVAL_MS){
   if(candidate.position()!=lastSavedPosition)store.remember(candidate.asset(),candidate.position());
   lastSavedPosition=candidate.position();lastRememberedAt=now;
  }
  last=candidate;
  return previous;
 }

 private static boolean same(Candidate a,Candidate b){
  return a!=null&&b!=null&&Objects.equals(a.device(),b.device())&&Objects.equals(a.asset(),b.asset())&&Objects.equals(a.session(),b.session());
 }

 /** Never synthesize a reset/zero on stop, loss, disconnect or a decoder closing. */
 PersonalMediaCollections close(){
  var previous=store;
  if(store!=null&&last!=null&&!last.completed()&&last.position()!=lastSavedPosition)store.remember(last.asset(),last.position());
  store=null;last=null;lastSavedPosition=-1;lastRememberedAt=0;
  return previous;
 }
}
