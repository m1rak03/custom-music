package ru.custommusic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.media.PublishedMediaStore;
import java.io.ByteArrayInputStream;
import java.nio.file.*;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class PublishedMediaUnpublishTest {
 @TempDir Path folder;
 @Test void ownerOnlyAndPersistsDeletion() throws Exception {
  UUID owner=UUID.randomUUID(), stranger=UUID.randomUUID();
  PublishedMediaStore store=new PublishedMediaStore(folder);
  byte[] bytes={4,5,6,7};var first=store.publish(owner,"first.mp4",bytes.length,new ByteArrayInputStream(bytes));
  var second=store.publish(owner,"second.webm",bytes.length,new ByteArrayInputStream(bytes));
  assertEquals(2,store.owned(owner).size());
  assertTrue(store.owned(stranger).isEmpty());
  assertFalse(store.unpublish(stranger,first.id()));
  assertEquals(2,store.count());assertTrue(Files.exists(first.path(store.directory())));
  assertTrue(store.unpublish(owner,first.id()));
  assertFalse(store.unpublish(owner,first.id()));
  assertFalse(Files.exists(first.path(store.directory())));
  assertTrue(store.entries().containsKey(second.id()));
  PublishedMediaStore reopened=new PublishedMediaStore(folder);
  assertEquals(1,reopened.count());assertEquals(second.id(),reopened.owned(owner).getFirst().id());
 }
}
