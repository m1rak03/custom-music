package ru.custommusic.client;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Objects;

/** A single active scope, plus bounded unsaved old models if disk writes temporarily fail. Main-thread only. */
final class MediaCollectionScope {
 static final long SAVE_INTERVAL_MS=10_000;
 private static final int RETAIN_FAILED=4;
 private static final System.Logger LOG=System.getLogger("CustomMusic personal collections");
 private final Path directory;
 private String key;
 private PersonalMediaCollections active;
 private long lastFlush;
 private final LinkedHashMap<String,PersonalMediaCollections> unsaved=new LinkedHashMap<>();

 MediaCollectionScope(Path directory){this.directory=Objects.requireNonNull(directory);}
 String activeKey(){return active==null?null:key;}
 PersonalMediaCollections active(){return active;}
 PersonalMediaCollections select(String next,long now){
  if(next!=null&&!next.matches("[0-9a-f]{64}"))next=null;
  if(Objects.equals(key,next))return active;
  if(active!=null&&!flush(active)){
   unsaved.put(key,active);
   if(unsaved.size()>RETAIN_FAILED){
    unsaved.pollFirstEntry();
    LOG.log(System.Logger.Level.WARNING,"An unsaved personal media scope was evicted after repeated write failures");
   }
  }
  key=next;active=null;lastFlush=now;
  if(next!=null){
   active=unsaved.remove(next);
   if(active==null)active=new PersonalMediaCollections(directory.resolve(next+".json"));
  }
  return active;
 }
 void tick(long now){
  if(active==null||now-lastFlush<SAVE_INTERVAL_MS)return;
  lastFlush=now;flush(active);
  unsaved.entrySet().removeIf(entry->flush(entry.getValue()));
 }
 void flushActive(){flush(active);}
 /** Capture on watch loss without writing for every frame/device transition. Lifecycle callers can force a flush. */
 void observationEnded(PersonalMediaCollections known,long now){
  if(known==null)return;
  if(known!=active){flush(known);return;}
  if(now-lastFlush>=2_000){lastFlush=now;flush(known);}
 }
 static boolean flush(PersonalMediaCollections store){
  if(store==null||!store.dirty())return true;
  if(store.save())return true;
  LOG.log(System.Logger.Level.WARNING,"Could not save personal media collections; retaining dirty state when possible");
  return false;
 }
}
