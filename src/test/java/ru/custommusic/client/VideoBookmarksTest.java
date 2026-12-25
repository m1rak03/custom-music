package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.Path;
import java.util.UUID;
import ru.custommusic.UnifiedMediaSearch.*;
import static org.junit.jupiter.api.Assertions.*;
class VideoBookmarksTest {
 @TempDir Path root;
 @Test void knownDurationAndVideoKindRequiredAndMarkersPersistWithoutSeeking()throws Exception{
  var video=new Ref(UUID.randomUUID(),Kind.VIDEO);var audio=new Ref(video.id(),Kind.AUDIO);
  Path p=root.resolve("profile.json");var s=new PersonalMediaCollections(p);
  assertNull(s.createBookmark(video,"Unknown",1000,0));assertNull(s.createBookmark(audio,"Audio",1000,2000));
  assertNull(s.createBookmark(video,"End",2000,2000));assertNull(s.createBookmark(video,"Negative",-1,2000));
  UUID id=s.createBookmark(video,"Scene",1000,2000);assertNotNull(id);assertTrue(s.save());assertTrue(java.nio.file.Files.readString(p).contains("\"version\":3"));assertEquals(0,s.position(video.id()));
  var reopened=new PersonalMediaCollections(p);
  assertEquals(id,reopened.bookmarks(video,2000).getFirst().id());assertEquals(1000,reopened.bookmarks(video,2000).getFirst().positionMs());
  assertTrue(reopened.bookmarks(video,1000).isEmpty());assertTrue(reopened.bookmarks(audio,2000).isEmpty());assertTrue(reopened.bookmarks(video,0).isEmpty());
  assertTrue(reopened.deleteBookmark(video,id));assertTrue(reopened.save());assertTrue(new PersonalMediaCollections(p).bookmarks(video,2000).isEmpty());
 }
 @Test void parseTimeBoundsAndSyntax(){
  assertEquals(90_000,VideoBookmarkTime.parse("1:30"));assertEquals(3661_000,VideoBookmarkTime.parse("1:01:01"));
  assertEquals(0,VideoBookmarkTime.parse("0"));assertEquals(-1,VideoBookmarkTime.parse("1:99"));assertEquals(-1,VideoBookmarkTime.parse("-1"));
  assertEquals(-1,VideoBookmarkTime.parse("99999999999999999"));assertEquals(-1,VideoBookmarkTime.parse("a:b"));
 }
 @Test void bookmarkAndSearchShareRequestThrottleAndNeverReuseNonce(){
  var clock=new MediaSearchScreen.QueryClock();assertEquals(1,clock.next(-1000));assertEquals(0,clock.next(0));assertEquals(2,clock.next(300_000_000L));assertEquals(0,clock.next(400_000_000L));assertEquals(3,clock.next(600_000_000L));
 }
 @Test void bookmarkLabelsAndCountsAreBounded(){
  var s=new PersonalMediaCollections(root.resolve("caps.json"));var ref=new Ref(UUID.randomUUID(),Kind.VIDEO);
  assertNull(s.createBookmark(ref,"contains/path",0,1000));assertNull(s.createBookmark(ref,"a".repeat(33),0,1000));
  for(int i=0;i<PersonalMediaCollections.MAX_PER_VIDEO;i++)assertNotNull(s.createBookmark(ref,"Mark "+i,i*1000,99999));
  assertNull(s.createBookmark(ref,"extra",0,99999));assertTrue(s.save());assertEquals(16,s.bookmarks(ref,99999).size());
 }
 @Test void incompleteVersionThreeDocumentIsNotSilentlyOverwritten()throws Exception{
  Path p=root.resolve("unknown.json");String old="{\"version\":3,\"tags\":[],\"smart\":[]}";
  java.nio.file.Files.writeString(p,old);var s=new PersonalMediaCollections(p);
  assertNotNull(s.create("attempt"));assertFalse(s.save());assertEquals(old,java.nio.file.Files.readString(p));
 }
}
