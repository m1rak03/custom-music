package ru.custommusic.client;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** All endpoints bind loopback and exchange synthetic bytes, never media or outside services. */
class PublishedMediaUploadTest {
 @TempDir Path root;
 private static final byte[] FILE={1,2,3,4,5};
 private static final String RECEIPT="library:00000000-0000-0000-0000-000000000001";
 private static final String PATH="/upload/"+"a".repeat(64);
 private Path fixture()throws IOException{return Files.write(root.resolve("synthetic.bin"),FILE);}
 @FunctionalInterface interface Handler {void handle(HttpExchange exchange)throws Exception;}
 private static final class Server implements AutoCloseable{
  final HttpServer server;
  final ExecutorService workers=Executors.newVirtualThreadPerTaskExecutor();
  final CompletableFuture<Throwable> unexpected=new CompletableFuture<>();
  Server(Handler handler)throws IOException{
   server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
   server.setExecutor(workers);
   server.createContext("/",x->{try(x){handler.handle(x);}catch(Exception|AssertionError error){unexpected.complete(error);}});
   server.start();
  }
  String url(){return "http://127.0.0.1:"+server.getAddress().getPort()+PATH;}
  @Override public void close(){server.stop(0);workers.shutdownNow();}
 }
 private static byte[] ascii(String value){return value.getBytes(StandardCharsets.US_ASCII);}
 private static void respond(HttpExchange x,int status,byte[] bytes)throws IOException{
  x.sendResponseHeaders(status,bytes.length);
  try(var out=x.getResponseBody()){out.write(bytes);}
 }
 private static Throwable failure(CompletableFuture<?> result)throws Exception{
  Throwable ex=assertThrows(ExecutionException.class,()->result.get(5,TimeUnit.SECONDS)).getCause();
  while(ex instanceof CompletionException&&ex.getCause()!=null)ex=ex.getCause();
  return ex;
 }
 private static PublishedMediaUpload.Transfer begin(Path file,Server server){
  return PublishedMediaUpload.start(file,server.url(),Runnable::run,Duration.ofSeconds(10));
 }

 @Test void exactFilePutAndCanonicalReceiptRemainSupported()throws Exception{
  try(var server=new Server(x->{
   assertEquals("PUT",x.getRequestMethod());
   assertEquals(PATH,x.getRequestURI().getRawPath());
   assertEquals("application/octet-stream",x.getRequestHeaders().getFirst("Content-Type"));
   assertEquals(Integer.toString(FILE.length),x.getRequestHeaders().getFirst("Content-Length"));
   assertArrayEquals(FILE,x.getRequestBody().readAllBytes());
   respond(x,201,ascii(RECEIPT));
  })){
   assertEquals(RECEIPT,begin(fixture(),server).result().get(5,TimeUnit.SECONDS));
   assertFalse(server.unexpected.isDone());
  }
 }

 @Test void oversizedChunkedReceiptIsRejectedWithoutWaitingForServerEof()throws Exception{
  var firstChunk=new CountDownLatch(1);var release=new CountDownLatch(1);
  try(var server=new Server(x->{
   x.getRequestBody().readAllBytes();x.sendResponseHeaders(201,0);
   try(var out=x.getResponseBody()){
    out.write(new byte[65]);out.flush();firstChunk.countDown();
    release.await(10,TimeUnit.SECONDS);
   }
  })){
   var transfer=begin(fixture(),server);
   assertTrue(firstChunk.await(5,TimeUnit.SECONDS));
   try{
    var error=failure(transfer.result());
    assertInstanceOf(IOException.class,error);
    assertTrue(error.getMessage().contains("Oversized upload receipt"),error.toString());
    assertEquals(1L,release.getCount(),"server response is deliberately still open");
   }finally{release.countDown();}
  }
 }

 @Test void non201FailsAtHeadersAndNeverDrainsOrRedirects()throws Exception{
  var release=new CountDownLatch(1);var redirectRequests=new java.util.concurrent.atomic.AtomicInteger();
  try(var server=new Server(x->{
   if(x.getRequestURI().getPath().equals("/other")){redirectRequests.incrementAndGet();respond(x,201,ascii(RECEIPT));return;}
   x.getRequestBody().readAllBytes();x.getResponseHeaders().set("Location","/other");x.sendResponseHeaders(302,0);
   try(var out=x.getResponseBody()){out.flush();release.await(10,TimeUnit.SECONDS);}
  })){
   try{
    var error=failure(begin(fixture(),server).result());
    assertInstanceOf(IOException.class,error);
    assertTrue(error.getMessage().contains("Upload HTTP 302"),error.toString());
    assertEquals(0,redirectRequests.get());
   }finally{release.countDown();}
  }
 }

 @Test void validLengthButMalformedReceiptFails()throws Exception{
  try(var server=new Server(x->{x.getRequestBody().readAllBytes();respond(x,201,ascii("library:not-a-uuid"));})){
   var error=failure(begin(fixture(),server).result());
   assertInstanceOf(IOException.class,error);
   assertEquals("Invalid upload receipt",error.getMessage());
  }
 }

 @Test void fullReplyDeadlineIncludesAStalledBody()throws Exception{
  var partial=new CountDownLatch(1);var release=new CountDownLatch(1);
  try(var server=new Server(x->{
   x.getRequestBody().readAllBytes();x.sendResponseHeaders(201,0);
   try(var out=x.getResponseBody()){out.write(ascii("library:"));out.flush();partial.countDown();release.await(10,TimeUnit.SECONDS);}
  })){
   var transfer=PublishedMediaUpload.start(fixture(),server.url(),Runnable::run,Duration.ofSeconds(2));
   try{
    assertTrue(partial.await(5,TimeUnit.SECONDS),"server sent headers and a partial body");
    var error=failure(transfer.result());
    assertTrue(error instanceof TimeoutException||error instanceof java.net.http.HttpTimeoutException,error.toString());
    assertEquals(1L,release.getCount(),"deadline is enforced while the reply remains open");
   }finally{release.countDown();}
  }
 }

 @Test void cancellingClosesActualHttpExchange()throws Exception{
  // A raw loopback peer deliberately sends no response. The actual accepted socket must close,
  // not merely the UI-facing CompletableFuture.
  try(var listener=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){
   listener.setSoTimeout(5000);
   var requestReceived=new CountDownLatch(1);
   var eof=new CompletableFuture<Integer>();
   Thread peer=Thread.startVirtualThread(()->{
    try(var socket=listener.accept()){
     socket.setSoTimeout(5000);var in=socket.getInputStream();var headers=new ByteArrayOutputStream();
     int end=0;
     while(end!=4&&headers.size()<8192){
      int b=in.read();if(b<0)throw new EOFException("headers");headers.write(b);
      end=switch(end){case 0->b=='\r'?1:0;case 1->b=='\n'?2:0;case 2->b=='\r'?3:0;default->b=='\n'?4:0;};
     }
     if(end!=4)throw new IOException("headers not terminated");
     assertArrayEquals(FILE,in.readNBytes(FILE.length));requestReceived.countDown();
     try{eof.complete(in.read());}catch(SocketException reset){eof.complete(-1);}
    }catch(Throwable ex){eof.completeExceptionally(ex);}
   });
   var transfer=PublishedMediaUpload.start(fixture(),"http://127.0.0.1:"+listener.getLocalPort()+PATH,Runnable::run);
   try{
    assertTrue(requestReceived.await(5,TimeUnit.SECONDS));
    transfer.cancel();
    assertTrue(transfer.result().isCancelled());
    assertEquals(-1,eof.get(5,TimeUnit.SECONDS));
   }finally{transfer.cancel();peer.join(6000);}
  }
 }

 @Test void cancellingBeforeWorkerStartsCannotInitiateAnUpload()throws Exception{
  var contacted=new CountDownLatch(1);
  try(var server=new Server(x->{contacted.countDown();x.getRequestBody().readAllBytes();respond(x,201,ascii(RECEIPT));})){
   var queued=new AtomicReference<Runnable>();
   var transfer=PublishedMediaUpload.start(fixture(),server.url(),queued::set);
   transfer.cancel();
   assertNotNull(queued.get());
   queued.get().run();
   assertTrue(transfer.result().isCancelled());
   assertFalse(contacted.await(500,TimeUnit.MILLISECONDS),"cancelled queued upload must not reach server");
  }
 }
}
