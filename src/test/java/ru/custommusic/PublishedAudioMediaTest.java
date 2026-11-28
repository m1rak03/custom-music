package ru.custommusic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.media.PublishedMediaStore;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Regressions: private upload must never become a video, and audio duration survives a reload. */
class PublishedAudioMediaTest {
 @TempDir Path root;
 @Test void mp3IsIsolatedFromVideoCatalogUntilValidated() throws Exception {
  var store=new PublishedMediaStore(root.resolve("published"));
  var owner=UUID.randomUUID();byte[] audio={1,2,3,4,5};
  var item=store.publish(owner,"track.mp3",audio.length,new ByteArrayInputStream(audio));
  assertEquals(1,store.count());
  assertTrue(store.entries().isEmpty(),"MP3 must not appear as a playable TV video");
  assertNull(store.audio(item.id()),"Unverified MP3 is not a playable source");
  store.verifiedAudio(item.id(),32150);
  assertEquals(32150,store.audio(item.id()).durationMs());
  var reopened=new PublishedMediaStore(root.resolve("published"));
  assertEquals(32150,reopened.audio(item.id()).durationMs());
  assertTrue(reopened.entries().isEmpty());
  assertFalse(reopened.unpublish(UUID.randomUUID(),item.id()));
  assertTrue(reopened.unpublish(owner,item.id()));
  assertNull(reopened.audio(item.id()));
  assertEquals(0,new PublishedMediaStore(root.resolve("published")).count());
 }
 @Test void mp3QuotaAndFileTypesAreStrict()throws Exception {
  var store=new PublishedMediaStore(root);UUID owner=UUID.randomUUID();
  assertEquals(".mp3",PublishedMediaStore.extension("Track.MP3"));
  assertEquals("",PublishedMediaStore.extension("../Track.mp3"));
  assertThrows(IOException.class,()->store.publish(owner,"too-big.mp3",PublishedMediaStore.MAX_MP3_FILE+1,new ByteArrayInputStream(new byte[0])));
  assertThrows(IOException.class,()->store.publish(owner,"short.mp3",5,new ByteArrayInputStream(new byte[]{1})));
  assertEquals(0,store.count());
 }
}
