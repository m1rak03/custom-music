package ru.custommusic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import ru.custommusic.media.*;

/** Tests the real standalone HTTP transport, with no Minecraft client. */
class MediaPublicationHttpTest {
 @TempDir Path root;
 @Test void uploadCanBeWatchedByOtherPlayersAndSurvivesRestart() throws Exception {
  var store=new PublishedMediaStore(root.resolve("published"));
  UUID owner=UUID.randomUUID(),viewer=UUID.randomUUID();
  var settings=new MediaStreamServer.Settings("127.0.0.1",0,"http://127.0.0.1:0",4,2,8*1024*1024,false);
  byte[] bytes=new byte[1024];new Random(10).nextBytes(bytes);
  var http=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
  try(var service=new MediaStreamServer(settings,Map.of(),null,System::currentTimeMillis,store)) {
   String lease=service.uploadLease(owner,"recording.mp4",bytes.length);
   assertTrue(lease.contains("/upload/"));
   assertEquals("",service.uploadLease(owner,"unsafe.exe",bytes.length));
   var upload=http.send(HttpRequest.newBuilder(URI.create(lease)).PUT(HttpRequest.BodyPublishers.ofByteArray(bytes)).build(),HttpResponse.BodyHandlers.ofString());
   assertEquals(201,upload.statusCode());
   UUID asset=MediaCatalog.asset(upload.body());assertNotNull(asset);
   assertEquals(403,http.send(HttpRequest.newBuilder(URI.create(lease)).PUT(HttpRequest.BodyPublishers.ofByteArray(bytes)).build(),HttpResponse.BodyHandlers.discarding()).statusCode());
   var viewUrl=service.grant(asset,viewer,UUID.randomUUID(),false);
   assertFalse(viewUrl.isBlank());
   var response=http.send(HttpRequest.newBuilder(URI.create(viewUrl)).header("Range","bytes=0-127").GET().build(),HttpResponse.BodyHandlers.ofByteArray());
   assertEquals(206,response.statusCode());assertArrayEquals(Arrays.copyOf(bytes,128),response.body());
   String rejected=service.uploadLease(owner,"broken.mp4",bytes.length);
   assertEquals(413,http.send(HttpRequest.newBuilder(URI.create(rejected)).PUT(HttpRequest.BodyPublishers.ofByteArray(new byte[]{1})).build(),HttpResponse.BodyHandlers.discarding()).statusCode());
  }
  var reopened=new PublishedMediaStore(root.resolve("published"));assertEquals(1,reopened.count());
 }
 @Test void invalidMp3IsNotPublishedOrExposedAsVideo() throws Exception {
  var store=new PublishedMediaStore(root.resolve("published"));UUID owner=UUID.randomUUID();
  var settings=new MediaStreamServer.Settings("127.0.0.1",0,"http://127.0.0.1:0",4,2,8*1024*1024,false);
  try(var service=new MediaStreamServer(settings,Map.of(),null,System::currentTimeMillis,store)){
   byte[] fake=new byte[8192];new Random(13).nextBytes(fake);
   String lease=service.uploadLease(owner,"not-a-real-song.mp3",fake.length);
   assertFalse(lease.isBlank());
   var response=HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(lease))
       .PUT(HttpRequest.BodyPublishers.ofByteArray(fake)).build(),HttpResponse.BodyHandlers.discarding());
   assertNotEquals(201,response.statusCode());
   assertTrue(service.owned(owner).isEmpty());
   assertTrue(service.catalog().isEmpty());
   assertEquals("",service.uploadLease(owner,"huge.mp3",PublishedMediaStore.MAX_MP3_FILE+1));
  }
 }
 @Test void revokeBeforeUploadRejectsTheToken() throws Exception {
  var store=new PublishedMediaStore(root.resolve("published"));UUID owner=UUID.randomUUID();
  var settings=new MediaStreamServer.Settings("127.0.0.1",0,"http://127.0.0.1:0",4,2,8*1024*1024,false);
  try(var service=new MediaStreamServer(settings,Map.of(),null,System::currentTimeMillis,store)){
   String url=service.uploadLease(owner,"v.webm",1);
   service.revokeUploads(owner);
   assertEquals(403,HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(url)).PUT(HttpRequest.BodyPublishers.ofByteArray(new byte[]{1})).build(),HttpResponse.BodyHandlers.discarding()).statusCode());
   assertTrue(service.catalog().isEmpty());
  }
 }
}
