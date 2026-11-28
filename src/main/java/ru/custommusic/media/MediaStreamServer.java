package ru.custommusic.media;

import com.sun.net.httpserver.*;
import javax.net.ssl.*;
import java.security.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.LockSupport;
import java.util.function.LongSupplier;

/** Bounded HTTP Range file transport. No decoder, Minecraft classes or player paths. */
public final class MediaStreamServer implements AutoCloseable {
 public record Settings(String bind,int port,String publicBase,int maxStreams,int maxPerViewer,long bytesPerSecond,boolean reverseProxy){
  public Settings{if(port<0||port>65535||maxStreams<1||maxStreams>64||maxPerViewer<1||maxPerViewer>maxStreams||bytesPerSecond<65536||bytesPerSecond>268435456)throw new IllegalArgumentException("Invalid media limits");}
 }
 private record Key(UUID asset,UUID viewer,UUID device){}
 private static final class Grant {final Key key;final String token;volatile long expires;Grant(Key k,String t,long expiry){key=k;token=t;expires=expiry;}}
 private static final class Transfer {final Grant grant;volatile long progress;Transfer(Grant grant,long now){this.grant=grant;progress=now;}}
 private final Settings settings;private final PublishedMediaStore published;private final HttpServer server;private final ThreadPoolExecutor workers;private final ScheduledExecutorService maintenance;
 private record UploadGrant(UUID player,String title,long size,long expires,AtomicBoolean used,AtomicBoolean cancelled) {}
 private final ConcurrentMap<String,UploadGrant> uploads=new ConcurrentHashMap<>();
 private final Set<UploadGrant> activeUploads=ConcurrentHashMap.newKeySet();
 private final Semaphore uploadSlots=new Semaphore(2);
 private final ConcurrentMap<String,Grant> tokens=new ConcurrentHashMap<>();private final Map<Key,Grant> grants=new HashMap<>();private final ConcurrentMap<HttpExchange,Transfer> active=new ConcurrentHashMap<>();private final ConcurrentMap<UUID,AtomicInteger> perViewer=new ConcurrentHashMap<>();private final Semaphore streams;private final LongSupplier clock;private final SecureRandom random=new SecureRandom();
 private volatile Map<UUID,MediaCatalog.Entry> catalog;private volatile boolean closed;private final String base;private long budgetAt=System.nanoTime();private double budget=65536;
 public MediaStreamServer(Settings settings,Map<UUID,MediaCatalog.Entry> catalog,SSLContext tls,LongSupplier clock)throws IOException{this(settings,catalog,tls,clock,null);}
 public MediaStreamServer(Settings settings,Map<UUID,MediaCatalog.Entry> catalog,SSLContext tls,LongSupplier clock,PublishedMediaStore published)throws IOException{
  this.settings=settings;this.published=published;this.catalog=combine(catalog);this.clock=clock;InetAddress bind=InetAddress.getByName(settings.bind);URI advertised=URI.create(settings.publicBase);boolean secure="https".equalsIgnoreCase(advertised.getScheme());if(advertised.getHost()==null||advertised.getUserInfo()!=null||advertised.getRawQuery()!=null||advertised.getFragment()!=null||!(advertised.getPath().isEmpty()||advertised.getPath().equals("/")))throw new IOException("Invalid public media origin");
  if(!secure&&(!"http".equalsIgnoreCase(advertised.getScheme())||!bind.isLoopbackAddress()||!InetAddress.getByName(advertised.getHost()).isLoopbackAddress()))throw new IOException("External media requires HTTPS");
  if(secure&&tls==null&&(!settings.reverseProxy||!bind.isLoopbackAddress()))throw new IOException("TLS or a loopback HTTPS reverse proxy is required");if(!secure&&tls!=null)throw new IOException("TLS/base URL mismatch");
  if(tls!=null){var https=HttpsServer.create(new InetSocketAddress(bind,settings.port),16);https.setHttpsConfigurator(new HttpsConfigurator(tls));server=https;}else server=HttpServer.create(new InetSocketAddress(bind,settings.port),16);
  String raw=settings.publicBase.replaceAll("/+$","");if(advertised.getPort()==0)raw=raw.replace(":0",":"+server.getAddress().getPort());base=raw;
  streams=new Semaphore(settings.maxStreams);workers=new ThreadPoolExecutor(Math.min(72,settings.maxStreams+8),Math.min(72,settings.maxStreams+8),30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(32),r->{var t=new Thread(r,"custommusic-media-http");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());
  workers.allowCoreThreadTimeOut(true);maintenance=Executors.newSingleThreadScheduledExecutor(r->{var t=new Thread(r,"custommusic-media-leases");t.setDaemon(true);return t;});server.setExecutor(workers);server.createContext("/media/",this::serve);if(published!=null)server.createContext("/upload/",this::upload);server.start();maintenance.scheduleAtFixedRate(this::expire,1,1,TimeUnit.SECONDS);
 }
 public Map<UUID,MediaCatalog.Entry> catalog(){return catalog;}
 private Map<UUID,MediaCatalog.Entry> combine(Map<UUID,MediaCatalog.Entry> base){
  var entries=new HashMap<>(base);if(published!=null)entries.putAll(published.entries());return Map.copyOf(entries);
 }
 public synchronized void reload(Map<UUID,MediaCatalog.Entry> entries){catalog=combine(entries);tokens.clear();grants.clear();}
 /** A short-lived, single-use transfer capability, issued only by the Minecraft server thread. */
 public synchronized String uploadLease(UUID player,String title,long bytes){
  if(closed||published==null||!PublishedMediaStore.validTitle(title)||PublishedMediaStore.extension(title).isEmpty()||bytes<=0||bytes>(PublishedMediaStore.extension(title).equals(".mp3")?PublishedMediaStore.MAX_MP3_FILE:PublishedMediaStore.MAX_FILE))return "";
  if(uploads.values().stream().filter(g->g.player().equals(player)&&g.expires()>clock.getAsLong()&&!g.used().get()).count()>=2)return "";
  byte[] randomKey=new byte[32];random.nextBytes(randomKey);String token=HexFormat.of().formatHex(randomKey);
  uploads.put(token,new UploadGrant(player,title,bytes,clock.getAsLong()+120_000,new AtomicBoolean(),new AtomicBoolean()));
  return base+"/upload/"+token;
 }
 public void revokeUploads(UUID player){
  uploads.entrySet().removeIf(e->{if(!e.getValue().player().equals(player))return false;e.getValue().cancelled().set(true);return true;});
  for(var g:activeUploads)if(g.player().equals(player))g.cancelled().set(true);
 }
 private void upload(HttpExchange x){
  boolean occupied=false;UploadGrant current=null;
  try{
   x.getResponseHeaders().set("Cache-Control","no-store");x.getResponseHeaders().set("Content-Type","text/plain; charset=utf-8");
   if(!"PUT".equals(x.getRequestMethod())){status(x,405);return;}
   String path=x.getRequestURI().getRawPath();if(x.getRequestURI().getRawQuery()!=null||!path.matches("/upload/[a-f0-9]{64}")){status(x,404);return;}
   String token=path.substring("/upload/".length());UploadGrant grant=uploads.remove(token);current=grant;
   if(grant==null||grant.expires()<clock.getAsLong()||!grant.used().compareAndSet(false,true)){status(x,403);return;}
   String contentLength=x.getRequestHeaders().getFirst("Content-Length");
   if(contentLength==null||!contentLength.equals(Long.toString(grant.size()))){status(x,413);return;}
   if(grant.cancelled().get()||!uploadSlots.tryAcquire()){status(x,429);return;}occupied=true;activeUploads.add(grant);
   PublishedMediaStore.Item item;
   try(InputStream stream=x.getRequestBody()){
    InputStream cancellable=new FilterInputStream(stream){
     @Override public int read()throws IOException{if(grant.cancelled().get())throw new IOException("Upload revoked");return super.read();}
     @Override public int read(byte[] bytes,int offset,int length)throws IOException{if(grant.cancelled().get())throw new IOException("Upload revoked");return super.read(bytes,offset,length);}
    };
    item=published.publish(grant.player(),grant.title(),grant.size(),cancellable);
    if(item.extension().equals(".mp3")){
     try {
      long duration=ru.custommusic.Mp3.duration(item.path(publishedFolder()));
      published.verifiedAudio(item.id(),duration);
     }catch(Exception invalid){published.unpublish(grant.player(),item.id());throw new IOException("Invalid MP3 stream",invalid);}
    }
   }
   if(!item.extension().equals(".mp3")) synchronized(this){var next=new HashMap<>(catalog);next.put(item.id(),new MediaCatalog.Entry(item.id(),item.title(),item.path(publishedFolder()),true,Set.of(),0));catalog=Map.copyOf(next);}
   byte[] body=("library:"+item.id()).getBytes(java.nio.charset.StandardCharsets.US_ASCII);
   x.sendResponseHeaders(201,body.length);try(OutputStream out=x.getResponseBody()){out.write(body);}
  }catch(IOException|RuntimeException ignored){try{status(x,400);}catch(IOException ignoredAgain){}}finally{if(occupied){activeUploads.remove(current);uploadSlots.release();}x.close();}
 }
 private Path publishedFolder(){return published.directory();}
 /** Called only after Minecraft permissions have been checked on the server thread. */
 public synchronized String grant(UUID asset,UUID viewer,UUID device,boolean operator){var entry=catalog.get(asset);if(closed||entry==null||!entry.allowed(viewer,operator))return "";Key key=new Key(asset,viewer,device);Grant grant=grants.get(key);long now=clock.getAsLong();if(grant==null||grant.expires<now){if(grant!=null)tokens.remove(grant.token);byte[] bytes=new byte[32];random.nextBytes(bytes);grant=new Grant(key,HexFormat.of().formatHex(bytes),now+10_000);grants.put(key,grant);tokens.put(grant.token,grant);}else grant.expires=now+10_000;return base+"/media/"+asset+"?grant="+grant.token;}
 public synchronized void revoke(UUID device,UUID viewer){boolean changed=false;for(var g:List.copyOf(grants.values()))if(g.key.device.equals(device)&&(viewer==null||g.key.viewer.equals(viewer))){grants.remove(g.key);tokens.remove(g.token);g.expires=0;changed=true;}if(changed&&!closed)try{maintenance.execute(this::expire);}catch(RejectedExecutionException ignored){}}

 /** Called from the game thread; HTTP workers only see immutable catalog snapshots. */
 /** Resolve only a deliberately published MP3; caller must enforce the playback route. */
 public Path audioFile(UUID asset){
  var item=closed||published==null?null:published.audio(asset);
  if(item==null)return null;
  Path path=item.path(publishedFolder());
  return Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)&&!Files.isSymbolicLink(path)?path:null;
 }
 public PublishedMediaStore.Item audioItem(UUID asset){return closed||published==null?null:published.audio(asset);}
 public List<PublishedMediaStore.Item> owned(UUID player){return published==null?List.of():published.owned(player);}
 public synchronized boolean unpublish(UUID player,UUID asset)throws IOException{
  if(closed||published==null||!published.unpublish(player,asset))return false;
  var changed=new HashMap<>(catalog);changed.remove(asset);catalog=Map.copyOf(changed);
  for(var grant:List.copyOf(grants.values()))if(grant.key.asset.equals(asset)){
   grants.remove(grant.key);tokens.remove(grant.token);grant.expires=0;
  }
  for(var entry:active.entrySet())if(entry.getValue().grant.key.asset.equals(asset))entry.getKey().close();
  return true;
 }

 public int activeStreams(){return active.size();}public int port(){return server.getAddress().getPort();}
 private boolean valid(Grant g){return !closed&&g!=null&&g.expires>=clock.getAsLong()&&tokens.get(g.token)==g&&catalog.containsKey(g.key.asset);}
 private void expire(){long now=clock.getAsLong();uploads.entrySet().removeIf(e->e.getValue().expires()<now);for(var g:tokens.values())if(g.expires<now){tokens.remove(g.token,g);synchronized(this){grants.remove(g.key,g);}}for(var e:active.entrySet())if(!valid(e.getValue().grant)||now-e.getValue().progress>30_000)e.getKey().close();for(var id:perViewer.keySet())perViewer.computeIfPresent(id,(key,count)->count.get()==0?null:count);}
 private void status(HttpExchange x,int code)throws IOException{x.sendResponseHeaders(code,-1);}
 private void serve(HttpExchange x){Grant grant=null;AtomicInteger viewerCount=null;boolean slot=false,counted=false;try{
  var headers=x.getResponseHeaders();headers.set("Cache-Control","private, no-store");headers.set("Referrer-Policy","no-referrer");headers.set("X-Content-Type-Options","nosniff");headers.set("Access-Control-Allow-Origin","*");headers.set("Access-Control-Expose-Headers","Content-Range, Accept-Ranges");
  String method=x.getRequestMethod();if(!method.equals("GET")&&!method.equals("HEAD")){headers.set("Allow","GET, HEAD");status(x,405);return;}String path=x.getRequestURI().getRawPath(),query=x.getRequestURI().getRawQuery();if(query==null||!query.matches("grant=[a-f0-9]{64}")||!path.matches("/media/[a-f0-9-]{36}")){status(x,404);return;}UUID asset;try{asset=UUID.fromString(path.substring(7));}catch(IllegalArgumentException ex){status(x,404);return;}grant=tokens.get(query.substring(6));if(!valid(grant)||!grant.key.asset.equals(asset)){status(x,403);return;}var entry=catalog.get(asset);if(entry==null||Files.isSymbolicLink(entry.file())||!Files.isRegularFile(entry.file(),LinkOption.NOFOLLOW_LINKS)){status(x,404);return;}
  try(var file=FileChannel.open(entry.file(),StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){long length=file.size();String etag="\""+length+"-"+Files.getLastModifiedTime(entry.file(),LinkOption.NOFOLLOW_LINKS).toMillis()+"\"";String rangeHeader=x.getRequestHeaders().getFirst("Range");String ifRange=x.getRequestHeaders().getFirst("If-Range");if(ifRange!=null&&!ifRange.equals(etag))rangeHeader=null;ByteRange range;try{range=ByteRange.parse(rangeHeader,length);}catch(IllegalArgumentException ex){headers.set("Content-Range","bytes */"+length);status(x,416);return;}
   headers.set("Content-Type",entry.mime());headers.set("Accept-Ranges","bytes");headers.set("ETag",etag);headers.set("Content-Length",Long.toString(range.length()));if(range.partial())headers.set("Content-Range","bytes "+range.start()+"-"+range.end()+"/"+length);
   if(method.equals("HEAD")){status(x,range.partial()?206:200);return;}viewerCount=perViewer.compute(grant.key.viewer,(k,count)->{if(count==null)count=new AtomicInteger();count.incrementAndGet();return count;});counted=true;if(viewerCount.get()>settings.maxPerViewer||!streams.tryAcquire()){headers.remove("Content-Length");headers.remove("Content-Range");headers.set("Retry-After","2");status(x,429);return;}slot=true;var transfer=new Transfer(grant,clock.getAsLong());active.put(x,transfer);x.sendResponseHeaders(range.partial()?206:200,range.length());file.position(range.start());ByteBuffer buffer=ByteBuffer.allocate(64*1024);long left=range.length();try(var out=x.getResponseBody()){while(left>0&&valid(grant)){buffer.clear().limit((int)Math.min(buffer.capacity(),left));int n=file.read(buffer);if(n<0)break;if(!throttle(n,grant))break;out.write(buffer.array(),0,n);left-=n;transfer.progress=clock.getAsLong();}}
  }
 }catch(IOException|RuntimeException ignored){/* A disconnected/expired reader cannot break the game thread. */}finally{active.remove(x);if(slot)streams.release();if(counted)viewerCount.decrementAndGet();x.close();}}
 private boolean throttle(int bytes,Grant grant){while(valid(grant)&&!Thread.currentThread().isInterrupted()){long wait;synchronized(this){long now=System.nanoTime();budget=Math.min(65536,budget+Math.max(0,now-budgetAt)*settings.bytesPerSecond/1_000_000_000d);budgetAt=now;if(budget>=bytes){budget-=bytes;return true;}wait=(long)((bytes-budget)*1_000_000_000d/settings.bytesPerSecond);}LockSupport.parkNanos(Math.min(250_000_000,Math.max(1,wait)));}return false;}

 public void close(){closed=true;active.keySet().forEach(HttpExchange::close);server.stop(0);maintenance.shutdownNow();workers.shutdownNow();tokens.clear();uploads.clear();for(var grant:activeUploads)grant.cancelled().set(true);synchronized(this){grants.clear();}}
}
