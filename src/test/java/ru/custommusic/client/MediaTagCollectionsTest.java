package ru.custommusic.client;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.UnifiedMediaSearch.*;
import static org.junit.jupiter.api.Assertions.*;
class MediaTagCollectionsTest{
 @TempDir Path dir;
 private Ref video(UUID id){return new Ref(id,Kind.VIDEO);}
 private Ref sound(UUID id){return new Ref(id,Kind.AUDIO);}
 @Test void upgradesOldVideoCollectionAndKeepsAudioTypeSeparation()throws Exception{
  Path file=dir.resolve("p.json");var legacy=new PersonalMediaCollections(file);var c=legacy.create("Mix");UUID id=UUID.randomUUID();
  legacy.add(c,id);assertTrue(legacy.save());
  assertTrue(Files.readString(file).contains("\"version\":1"));
  var store=new PersonalMediaCollections(file);assertTrue(store.addMedia(c,sound(id)));assertTrue(store.save());
  var restored=new PersonalMediaCollections(file);assertEquals(List.of(id),restored.items(c));assertEquals(Set.of(video(id),sound(id)),Set.copyOf(restored.mediaItems(c)));
  assertTrue(restored.removeMedia(c,sound(id)));assertEquals(List.of(id),restored.items(c));
  assertTrue(Files.readString(file).contains("\"version\":2"));
 }
 @Test void smartRulesUseAllNormalizedTagsAndUpdateAutomaticallyWithoutGrantingAccess()throws Exception{
  Path file=dir.resolve("p.json");var s=new PersonalMediaCollections(file);Ref a=sound(UUID.randomUUID()),b=video(UUID.randomUUID());
  assertTrue(s.setTag(a," ROCK ",true));assertTrue(s.setTag(a,"Live",true));assertTrue(s.setTag(b,"rock",true));
  UUID group=s.createSmart("Concert", "rock, LIVE");assertNotNull(group);
  assertEquals(List.of(a),s.smartItems(group));assertEquals(List.of(a),s.taggedItems("live,rock"));assertTrue(s.taggedItems("").isEmpty());assertTrue(s.setTag(b,"live",true));assertEquals(Set.of(a,b),Set.copyOf(s.smartItems(group)));
  assertTrue(s.setTag(a,"rock",false));assertEquals(List.of(b),s.smartItems(group));assertTrue(s.save());
  var r=new PersonalMediaCollections(file);assertEquals(List.of(b),r.smartItems(group));assertEquals(List.of("live"),r.tags(a));assertEquals(List.of("rock","live"),r.smartCollections().getFirst().tags());
  assertTrue(r.deleteSmart(group));assertEquals(List.of("rock","live"),r.tags(b));
  var other=new PersonalMediaCollections(dir.resolve("other.json"));assertTrue(other.smartCollections().isEmpty()&&other.tags(b).isEmpty());
 }
 @Test void boundsAndMalformedTagsDoNotMutate(){
  var s=new PersonalMediaCollections(dir.resolve("p.json"));var r=video(UUID.randomUUID());var c=s.create("Mix");
  for(int i=0;i<31;i++)assertTrue(s.add(c,UUID.randomUUID()));
  assertTrue(s.addMedia(c,r));assertFalse(s.addMedia(c,sound(UUID.randomUUID())));
  assertFalse(s.setTag(r,"../../private",true));assertFalse(s.setTag(r,"x\n",true));
  assertNull(s.createSmart("broken","rock,,live"));
  for(String tag:List.of("a","b","c","d"))assertTrue(s.setTag(r,tag,true));assertFalse(s.setTag(r,"e",true));
 }
 @Test void fullyPopulatedExtendedModelPersistsWithinBound()throws Exception{
  Path file=dir.resolve("max.json");var s=new PersonalMediaCollections(file);
  for(int i=0;i<PersonalMediaCollections.MAX_COLLECTIONS;i++){
   UUID c=s.create("😀".repeat(38)+String.format("%02d",i));assertNotNull(c);
   for(int j=0;j<PersonalMediaCollections.MAX_ITEMS;j++)assertTrue(s.addMedia(c,new Ref(new UUID(1,i*32+j),j%2==0?Kind.AUDIO:Kind.VIDEO)));
  }
  for(int i=0;i<PersonalMediaCollections.MAX_TAGGED;i++){
   var r=sound(new UUID(2,i));for(String t:List.of("😀".repeat(15)+"a","😀".repeat(15)+"b","😀".repeat(15)+"c","😀".repeat(15)+"d"))assertTrue(s.setTag(r,t,true));
  }
  for(int i=0;i<PersonalMediaCollections.MAX_SMART;i++)assertNotNull(s.createSmart("🎵".repeat(38)+String.format("%02d",i),"😀".repeat(15)+"a"));
  for(int i=0;i<PersonalMediaCollections.MAX_FAVORITES;i++)assertTrue(s.setFavorite(new UUID(3,i),true));
  for(int i=0;i<PersonalMediaCollections.MAX_RESUME_ITEMS;i++)s.remember(new UUID(4,i),1000L);
  assertFalse(s.setTag(sound(new UUID(2,999)),"limit",true));assertTrue(s.save());assertTrue(Files.size(file)<128*1024);
  var r=new PersonalMediaCollections(file);assertEquals(16,r.collections().size());assertEquals(16,r.smartCollections().size());assertEquals(64,r.smartItems(r.smartCollections().getFirst().id()).size());
 }
}
