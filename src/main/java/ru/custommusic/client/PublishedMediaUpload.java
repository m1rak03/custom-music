package ru.custommusic.client;

import java.io.IOException;
import java.net.*;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.Flow;
import ru.custommusic.media.MediaCatalog;

/** Stream an explicitly selected local file and accept only a small publication receipt. */
public final class PublishedMediaUpload {
 private static final Duration DEADLINE=Duration.ofMinutes(15);
 private static final int MAX_REPLY=64;
 private PublishedMediaUpload(){}

 public static final class Transfer {
  private final CompletableFuture<String> result=new CompletableFuture<>();
  public CompletableFuture<String> result(){return result;}
  public void cancel(){if(!result.isDone())result.cancel(true);}
 }

 public static Transfer start(Path path,String url,Executor executor){
  return start(path,url,executor,DEADLINE);
 }

 // The absolute deadline includes executor queue time, connection and the full reply body.
 static Transfer start(Path path,String url,Executor executor,Duration timeout){
  if(timeout.isZero()||timeout.isNegative())throw new IllegalArgumentException("Invalid upload timeout");
  Transfer transfer=new Transfer();
  transfer.result.orTimeout(timeout.toNanos(),TimeUnit.NANOSECONDS);
  try{executor.execute(()->begin(path,url,timeout,transfer.result));}
  catch(RuntimeException failure){transfer.result.completeExceptionally(failure);}
  return transfer;
 }

 private static void begin(Path path,String url,Duration timeout,CompletableFuture<String> result){
  if(result.isDone())return;
  try{
   URI target=URI.create(url);
   String scheme=target.getScheme();
   if(target.getHost()==null||target.getUserInfo()!=null||target.getFragment()!=null||target.getRawQuery()!=null
       ||target.getRawPath()==null||!target.getRawPath().matches("/upload/[0-9a-f]{64}"))
    throw new IllegalArgumentException("Invalid upload endpoint");
   if(!"https".equalsIgnoreCase(scheme)&&!("http".equalsIgnoreCase(scheme)&&InetAddress.getByName(target.getHost()).isLoopbackAddress()))
    throw new IllegalArgumentException("HTTPS is required for remote publication");
   if(!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(path))throw new IllegalArgumentException("File missing");
   HttpRequest req=HttpRequest.newBuilder(target).timeout(timeout).header("Content-Type","application/octet-stream")
    .PUT(HttpRequest.BodyPublishers.ofFile(path)).build();
   if(result.isDone())return;
   HttpClient client=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).build();
   try{
    if(result.isDone()){client.shutdownNow();return;}
    var exchange=client.sendAsync(req,info->new Receipt(info.statusCode()));
    // Timing out or cancelling a dependent stage does not cancel HTTP by itself.
    // Cancel the actual exchange and release this one-transfer HTTP client on every exit.
    result.whenComplete((value,error)->{
     if(error!=null){exchange.cancel(true);client.shutdownNow();}
     else client.shutdown();
    });
    exchange.whenComplete((response,error)->{
     if(error!=null)result.completeExceptionally(error);
     else if(MediaCatalog.asset(response.body())==null)result.completeExceptionally(new IOException("Invalid upload receipt"));
     else result.complete(response.body());
    });
   }catch(RuntimeException failure){client.shutdownNow();throw failure;}
  }catch(Exception failure){result.completeExceptionally(failure);}
 }

 /** Cancel/abort when the first unexpected byte arrives, not after draining a hostile reply. */
 private static final class Receipt implements HttpResponse.BodySubscriber<String>{
  private final int status;
  private final CompletableFuture<String> body=new CompletableFuture<>();
  private final byte[] bytes=new byte[MAX_REPLY];
  private int count;
  private Flow.Subscription upstream;
  Receipt(int status){this.status=status;}
  @Override public CompletionStage<String> getBody(){return body;}
  @Override public void onSubscribe(Flow.Subscription subscription){
   if(upstream!=null){subscription.cancel();return;}
   upstream=subscription;
   if(status!=201){fail(new IOException("Upload HTTP "+status));return;}
   subscription.request(1);
  }
  @Override public void onNext(List<ByteBuffer> buffers){
   if(body.isDone())return;
   for(ByteBuffer buffer:buffers){
    int size=buffer.remaining();
    if(size>bytes.length-count){fail(new IOException("Oversized upload receipt"));return;}
    buffer.get(bytes,count,size);count+=size;
   }
   upstream.request(1);
  }
  private void fail(IOException error){body.completeExceptionally(error);upstream.cancel();}
  @Override public void onError(Throwable error){body.completeExceptionally(error);}
  @Override public void onComplete(){body.complete(new String(bytes,0,count,StandardCharsets.US_ASCII));}
 }

 /** Retained for callers that need a blocking operation on a worker thread. */
 public static String send(Path path,String url)throws Exception{
  Transfer transfer=start(path,url,ForkJoinPool.commonPool());
  try{return transfer.result.get();}
  catch(InterruptedException interrupted){transfer.cancel();Thread.currentThread().interrupt();throw interrupted;}
  catch(ExecutionException failure){
   Throwable cause=failure.getCause();
   while(cause instanceof CompletionException&&cause.getCause()!=null)cause=cause.getCause();
   if(cause instanceof Exception exception)throw exception;
   throw failure;
  }
 }
}
