package ru.custommusic.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class PublicationInspectionTest {
 @TempDir Path root;
 final UUID alice=UUID.randomUUID(),bob=UUID.randomUUID();
 PublishedMediaStore.Item add(PublishedMediaStore s,UUID owner,String name,byte... bytes)throws IOException {
  return s.publish(owner,name,bytes.length,new ByteArrayInputStream(bytes));
 }
 @Test void duplicatesUseContentsNotSizeOrTitleAndNeverOtherOwners()throws Exception{
  var s=new PublishedMediaStore(root);add(s,alice,"a.webm",(byte)1,(byte)2);add(s,alice,"b.mp4",(byte)1,(byte)2);
  add(s,alice,"a.webm",(byte)2,(byte)1);add(s,bob,"private.webm",(byte)1,(byte)2);
  var rows=s.inspect(alice).matches();assertEquals(List.of("a.webm","b.mp4"),rows.stream().map(PublicationInspection.Match::title).sorted().toList());
  assertEquals(1,rows.getFirst().group());assertEquals(rows.getFirst().group(),rows.getLast().group());assertEquals(4,s.count());
  assertTrue(s.inspect(bob).matches().isEmpty());assertEquals(0,s.inspect(alice).unreadable());
 }
 @Test void existingCatalogStillWorksWithoutReuploadOrManifestEdits()throws Exception{
  var s=new PublishedMediaStore(root);add(s,alice,"a.webm",(byte)5);add(s,alice,"b.webm",(byte)5);
  var index=Files.readAllBytes(root.resolve("index.tsv"));var restored=new PublishedMediaStore(root);
  assertEquals(2,restored.inspect(alice).matches().size());assertArrayEquals(index,Files.readAllBytes(root.resolve("index.tsv")));assertEquals(2,restored.count());
 }
 @Test void missingAndSymlinkedCandidatesAreUnknownNotConfirmed()throws Exception{
  var s=new PublishedMediaStore(root);var a=add(s,alice,"a.webm",(byte)1);var b=add(s,alice,"b.webm",(byte)1);
  var c=add(s,alice,"c.webm",(byte)1);Files.delete(b.path(root));Files.delete(c.path(root));Files.createSymbolicLink(c.path(root),a.path(root));
  assertEquals(2,s.inspect(alice).unreadable());assertTrue(s.inspect(alice).matches().isEmpty());assertEquals(3,s.count());
 }
 @Test void reservationsArePrivateAndCapacityMatchesEnforcer()throws Exception{
  var s=new PublishedMediaStore(root);add(s,alice,"a.webm",(byte)3);add(s,bob,"own.webm",(byte)3,(byte)4);
  var started=new CountDownLatch(1);var release=new CountDownLatch(1);
  var slow=new ByteArrayInputStream(new byte[]{2,4}){
   @Override public synchronized int read(byte[] b,int off,int len){started.countDown();try{if(!release.await(10,TimeUnit.SECONDS))throw new IllegalStateException();}catch(InterruptedException ex){throw new RuntimeException(ex);}return super.read(b,off,len);}
  };
  var f=CompletableFuture.supplyAsync(()->{try{return s.publish(alice,"pending.webm",2,slow);}catch(IOException ex){throw new CompletionException(ex);}});
  try{assertTrue(started.await(10,TimeUnit.SECONDS));var u=s.usage(alice);assertEquals(1,u.used());assertEquals(2,u.reserved());assertEquals(1,u.files());assertEquals(1,u.pending());
   assertEquals(PublishedMediaStore.MAX_OWNER_BYTES-3,u.freeBytes());assertEquals(PublishedMediaStore.MAX_OWNER_FILES-2,u.freeFiles());assertEquals(0,s.usage(bob).reserved());}
  finally{release.countDown();f.get(10,TimeUnit.SECONDS);}
  assertEquals(3,s.usage(alice).used());assertEquals(0,s.usage(alice).pending());assertEquals(2,s.usage(bob).used());
 }
}
