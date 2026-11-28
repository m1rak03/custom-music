package ru.custommusic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.media.PublishedMediaStore;
import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PublishedMediaStoreTest {
 @TempDir Path root;
 @Test void survivesRestartAndDoesNotPublishFilesImplicitly() throws Exception {
  var store=new PublishedMediaStore(root.resolve("published"));UUID owner=UUID.randomUUID();
  assertTrue(store.entries().isEmpty());
  byte[] contents=new byte[65536];new java.util.Random(7).nextBytes(contents);
  var item=store.publish(owner,"movie.mp4",contents.length,new ByteArrayInputStream(contents));
  assertEquals(1,store.count());assertArrayEquals(contents,Files.readAllBytes(item.path(store.directory())));
  assertTrue(store.entries().get(item.id()).allowed(UUID.randomUUID(),false));
  var reopened=new PublishedMediaStore(root.resolve("published"));
  assertEquals(1,reopened.count());assertEquals("movie.mp4",reopened.entries().get(item.id()).title());
 }
 @Test void rejectsIncompleteOversizedAndPathTraversalUploads() throws Exception {
  var store=new PublishedMediaStore(root.resolve("published"));UUID owner=UUID.randomUUID();
  assertThrows(IOException.class,()->store.publish(owner,"x.mp4",9,new ByteArrayInputStream(new byte[5])));
  assertThrows(IOException.class,()->store.publish(owner,"x.mp4",2,new ByteArrayInputStream(new byte[3])));
  assertThrows(IOException.class,()->store.publish(owner,"x.mp4",PublishedMediaStore.MAX_FILE+1,new ByteArrayInputStream(new byte[0])));
  assertThrows(IOException.class,()->store.publish(owner,"../sneaky.mp4",1,new ByteArrayInputStream(new byte[1])));
  assertThrows(IOException.class,()->store.publish(owner,"evil.exe",1,new ByteArrayInputStream(new byte[1])));
  assertEquals(0,store.count());assertTrue(store.entries().isEmpty());
  try(var files=Files.list(store.directory())){assertEquals(0,files.filter(p->p.getFileName().toString().endsWith(".part")).count());}
 }
 @Test void separatesOwnersAndAppliesEntryQuota() throws Exception {
  var store=new PublishedMediaStore(root.resolve("published"));
  UUID first=UUID.randomUUID(),second=UUID.randomUUID();
  for(int i=0;i<PublishedMediaStore.MAX_OWNER_FILES;i++)store.publish(first,"v"+i+".webm",1,new ByteArrayInputStream(new byte[]{1}));
  assertThrows(IOException.class,()->store.publish(first,"overflow.webm",1,new ByteArrayInputStream(new byte[]{1})));
  assertNotNull(store.publish(second,"another.webm",1,new ByteArrayInputStream(new byte[]{2})));
 }
}
