package ru.custommusic.client;

import java.nio.file.*;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic identity/metadata only: no Minecraft instance, media, network, or user profile. */
final class MediaCollectionProfileTest {
 @TempDir Path root;
 private static final UUID PLAYER=new UUID(1,2),OTHER_PLAYER=new UUID(1,3);
 private static final UUID ASSET=new UUID(4,5),OTHER_ASSET=new UUID(4,6),DEVICE=new UUID(5,7),OTHER_DEVICE=new UUID(5,8),SESSION=new UUID(6,9);
 private static final long NOW=10_000,REVISION=17;

 @Test void remoteIdentityNormalizesHostAndDefaultPortWithoutConflatingPeers(){
  String key=MediaCollectionIdentity.remote("Test.Example:25565",PLAYER);
  assertNotNull(key);assertTrue(key.matches("[0-9a-f]{64}"));
  assertEquals(key,MediaCollectionIdentity.remote("test.example.",PLAYER));
  assertNotEquals(key,MediaCollectionIdentity.remote("test.example:25566",PLAYER));
  assertNotEquals(key,MediaCollectionIdentity.remote("other.example",PLAYER));
  assertNotEquals(key,MediaCollectionIdentity.remote("test.example",OTHER_PLAYER));
  assertEquals(MediaCollectionIdentity.remote("[2001:db8::1]:25565",PLAYER),MediaCollectionIdentity.remote("2001:0db8:0:0:0:0:0:1",PLAYER));
  assertNotEquals(MediaCollectionIdentity.remote("[2001:db8::1]:25565",PLAYER),MediaCollectionIdentity.remote("[2001:db8::1]:25566",PLAYER));
  assertEquals(MediaCollectionIdentity.remote("bücher.example",PLAYER),MediaCollectionIdentity.remote("xn--bcher-kva.example",PLAYER));
  for(String invalid:new String[]{"", " ", "https://example.test", "name@host.example", "host.example:0", "host.example:65536", "[::1", "host.example:abc", "host /file"})
   assertNull(MediaCollectionIdentity.remote(invalid,PLAYER),invalid);
  assertNull(MediaCollectionIdentity.remote("test.example",null));
  assertNull(MediaCollectionIdentity.remote("test.example",new UUID(0,0)));
 }

 @Test void integratedIdentityUsesWorldRootAndPlayerNotDimension(){
  Path worldA=root.resolve("World A"),worldB=root.resolve("World B");
  String a=MediaCollectionIdentity.local(worldA,PLAYER);
  assertNotNull(a);assertEquals(a,MediaCollectionIdentity.local(worldA.resolve(".").normalize(),PLAYER));
  assertNotEquals(a,MediaCollectionIdentity.local(worldB,PLAYER));
  assertNotEquals(a,MediaCollectionIdentity.local(worldA,OTHER_PLAYER));
  assertNotEquals(a,MediaCollectionIdentity.remote("world-a.example",PLAYER));
  assertNull(MediaCollectionIdentity.local(Path.of("relative"),PLAYER));
  assertNull(MediaCollectionIdentity.local(null,PLAYER));
 }

 @Test void durableStoresAreIsolatedAndNoIdentityNeverCreatesAFile()throws Exception{
  Path directory=root.resolve("profiles");
  var scopes=new MediaCollectionScope(directory);
  assertNull(scopes.select(null,0));assertNull(scopes.select("../invalid",0));scopes.tick(20_000);
  assertFalse(Files.exists(directory));
  String a=MediaCollectionIdentity.local(root.resolve("worldA"),PLAYER),b=MediaCollectionIdentity.local(root.resolve("worldB"),PLAYER);
  var first=scopes.select(a,0);assertNotNull(first);
  assertSame(first,scopes.select(a,100)); // same scope across dimension/transient re-entry
  first.remember(ASSET,20_000);
  assertFalse(Files.exists(directory));scopes.tick(9_999);assertFalse(Files.exists(directory));
  scopes.tick(10_000);Path fileA=directory.resolve(a+".json");assertTrue(Files.isRegularFile(fileA));
  assertFalse(first.dirty());
  first.remember(OTHER_ASSET,33_000);
  var second=scopes.select(b,10_001);assertNotSame(first,second);
  assertEquals(0,second.position(ASSET));assertEquals(33_000,new PersonalMediaCollections(fileA).position(OTHER_ASSET));
  second.remember(ASSET,45_000);scopes.select(null,10_002);
  assertEquals(20_000,scopes.select(a,10_003).position(ASSET));
  assertEquals(45_000,scopes.select(b,10_004).position(ASSET));
  assertFalse(Files.readString(fileA).contains("worldA"));assertFalse(Files.readString(fileA).contains(PLAYER.toString()));
 }

 private static MediaResumeTracker.DecoderSample sample(double position,double duration,boolean paused,boolean ended,boolean seeking,int ready,int error,long at,long revision,UUID generation){
  return new MediaResumeTracker.DecoderSample(generation.toString(),revision,position,duration,paused,ended,seeking,ready,error,at);
 }
 private static MediaResumeTracker.Candidate valid(double seconds,boolean paused){
  return MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,!paused,paused,false,Math.round(seconds*1000),NOW,NOW,25,
   sample(seconds,100,paused,false,false,3,0,NOW,REVISION,SESSION));
 }
 private static MediaResumeTracker.Candidate at(long position){
  return new MediaResumeTracker.Candidate(DEVICE,ASSET,SESSION,position,false,25);
 }

 @Test void onlyFreshSynchronizedLogicalLibraryDecoderCanBeRecorded(){
  assertNotNull(valid(12,false));assertNotNull(valid(12,true));assertNull(valid(0,false));
  var good=sample(12,100,false,false,false,3,0,NOW,REVISION,SESSION);
  assertNull(MediaResumeTracker.eligible(DEVICE,null,SESSION,REVISION,true,false,false,12_000,NOW,NOW,25,good));
  assertNull(MediaResumeTracker.eligible(DEVICE,new UUID(0,0),SESSION,REVISION,true,false,false,12_000,NOW,NOW,25,good));
  assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,false,false,false,12_000,NOW,NOW,25,good));
  assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,true,false,false,12_000,NOW-2000,NOW,25,good));
  assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,true,false,false,12_000,NOW,NOW,129d*129,good));
  for(var bad:new MediaResumeTracker.DecoderSample[]{
    sample(Double.NaN,100,false,false,false,3,0,NOW,REVISION,SESSION),sample(12,Double.POSITIVE_INFINITY,false,false,false,3,0,NOW,REVISION,SESSION),
    sample(1,100,false,false,false,3,0,NOW,REVISION,SESSION),sample(12,100,false,false,true,3,0,NOW,REVISION,SESSION),
    sample(12,100,false,false,false,1,0,NOW,REVISION,SESSION),sample(12,100,false,false,false,3,4,NOW,REVISION,SESSION),
    sample(12,100,false,false,false,3,0,NOW-2100,REVISION,SESSION),sample(12,100,false,false,false,3,0,NOW,REVISION-1,SESSION),
    sample(12,100,false,false,false,3,0,NOW,REVISION,new UUID(99,99)),sample(12,100,true,false,false,3,0,NOW,REVISION,SESSION)
   })assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,true,false,false,12_000,NOW,NOW,25,bad),bad.toString());
 }

 @Test void actualEndedFlagAndMatchingNonLoopTimelineRequiredForCompletion(){
  var ended=sample(100,100,true,true,false,3,0,NOW,REVISION,SESSION);
  var done=MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,true,false,false,100_000,NOW,NOW,25,ended);
  assertNotNull(done);assertTrue(done.completed());
  assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,true,false,true,100_000,NOW,NOW,25,ended));
  assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,false,true,false,100_000,NOW,NOW,25,ended));
  assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,true,false,false,99_000,NOW,NOW,25,ended));
  var merelyPaused=sample(100,100,true,false,false,3,0,NOW,REVISION,SESSION);
  assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,true,false,false,100_000,NOW,NOW,25,merelyPaused));
  var unknown=sample(100,0,true,true,false,3,0,NOW,REVISION,SESSION);
  assertNull(MediaResumeTracker.eligible(DEVICE,ASSET,SESSION,REVISION,true,false,false,100_000,NOW,NOW,25,unknown));
 }

 @Test void sampleEveryFiveSecondsAndRetainLastValidPositionOnLoss(){
  var profile=new PersonalMediaCollections(root.resolve("profile.json"));
  var tracker=new MediaResumeTracker();
  tracker.observe(profile,at(10_000),0);assertEquals(10_000,profile.position(ASSET));
  tracker.observe(profile,at(13_000),3000);assertEquals(10_000,profile.position(ASSET));
  tracker.observe(profile,at(15_000),5000);assertEquals(15_000,profile.position(ASSET));
  tracker.observe(profile,at(16_000),6000);assertEquals(15_000,profile.position(ASSET));
  assertSame(profile,tracker.observe(null,null,6001));
  assertEquals(16_000,profile.position(ASSET));assertNull(tracker.close());
  assertFalse(Files.exists(root.resolve("profile.json")),"sampler does not itself write disk");
 }

 @Test void actualCompletionClearsButAmbiguousResetAndNewScopeNeverOverwriteOldAsset(){
  var a=new PersonalMediaCollections(root.resolve("A.json"));var b=new PersonalMediaCollections(root.resolve("B.json"));
  var tracker=new MediaResumeTracker();tracker.observe(a,at(50_000),NOW);
  assertSame(a,tracker.observe(b,at(12_000),NOW+1));
  assertEquals(50_000,a.position(ASSET));assertEquals(12_000,b.position(ASSET));
  assertSame(b,tracker.observe(null,null,NOW+2));assertEquals(12_000,b.position(ASSET));
  tracker.observe(a,at(95_000),NOW+3);
  var completed=new MediaResumeTracker.Candidate(DEVICE,ASSET,SESSION,100_000,true,25);
  tracker.observe(a,completed,NOW+4);assertEquals(0,a.position(ASSET));
  tracker.observe(a,at(99_000),NOW+5);tracker.close();
  assertEquals(0,a.position(ASSET),"late near-end sample must not resurrect completed entry");
  assertEquals(12_000,b.position(ASSET));
 }

 @Test void deterministicNearestSelectionAndNoWriteAfterExplicitClearAtSamePausedPoint(){
  var a=at(20_000);var b=new MediaResumeTracker.Candidate(OTHER_DEVICE,OTHER_ASSET,SESSION,70_000,false,4);
  assertSame(b,MediaResumeTracker.nearer(a,b));assertSame(b,MediaResumeTracker.nearer(b,a));
  var tie=new MediaResumeTracker.Candidate(OTHER_DEVICE,OTHER_ASSET,SESSION,30_000,false,25);
  assertSame(a,MediaResumeTracker.nearer(a,tie));assertSame(a,MediaResumeTracker.nearer(tie,a));
  var profile=new PersonalMediaCollections(root.resolve("profile.json"));
  var tracker=new MediaResumeTracker();tracker.observe(profile,a,0);profile.clearPosition(ASSET);
  tracker.observe(profile,a,6000);tracker.close();assertEquals(0,profile.position(ASSET));
 }
}
