package ru.custommusic.client;
import ru.custommusic.*;import net.minecraft.client.Minecraft;import net.minecraft.core.BlockPos;import com.sun.net.httpserver.*;import java.net.*;import java.nio.file.*;import java.nio.channels.*;import java.nio.*;import java.util.*;import java.util.concurrent.*;
/** Private loopback HTTP Range bridge: decoded frames never traverse game packets. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CustomMusic.ID,value=net.neoforged.api.distmarker.Dist.CLIENT)
public final class StorageClient {
 private record Route(UUID id,UUID file,BlockPos pos,StorageReadCoordinator.Scope scope){}
 private static final Map<UUID,Route> routes=new ConcurrentHashMap<>();private static volatile HttpServer http;
 private static final StorageReadCoordinator reads=new StorageReadCoordinator();
 private static StorageReadCoordinator.Scope clientScope;
 // Called on the Minecraft client thread before any dispatch/reply and each
 // tick. A dimension change is a new scope even when the connection is reused.
 private static StorageReadCoordinator.Scope syncScope(){
  var mc=Minecraft.getInstance();return adoptScope(reads.update(mc.getConnection(),mc.level,mc.player));
 }
 private static StorageReadCoordinator.Scope adoptScope(StorageReadCoordinator.Scope scope){
  if(scope!=clientScope){clientScope=scope;routes.clear();generation++;upload=null;uploadId=null;status="";}
  return scope;
 }
 private static boolean current(Route route){return route!=null&&routes.get(route.id)==route&&reads.current(route.scope);}
 static boolean isLocalMedia(java.net.URI uri){
  var server=http;
  if(server==null||uri.getPort()!=server.getAddress().getPort()||uri.getRawQuery()!=null)return false;
  String path=uri.getRawPath();
  if(path==null||!path.startsWith("/video/")||path.length()!=43)return false;
  try{UUID id=UUID.fromString(path.substring(7));return path.substring(7).equals(id.toString())&&current(routes.get(id));}
  catch(IllegalArgumentException ex){return false;}
 }
 private static ExecutorService web;private static final Object lock=new Object();
 private static Path upload;private static BlockPos uploadPos;private static UUID uploadId;private static long size,confirmed,generation;
 public static String progress(){return upload!=null&&size>0?" "+(100*confirmed/size)+"%":"";}
 private static void failed(long ticket){Minecraft.getInstance().execute(()->{syncScope();if(generation==ticket&&upload!=null){UploadNotices.record(UploadNoticeState.Outcome.UNCONFIRMED);upload=null;status="storage.custommusic.error";}});}
 private static final ExecutorService files=Executors.newSingleThreadExecutor(r->{var t=new Thread(r,"CustomMusic upload reader");t.setDaemon(true);return t;});
 public static String status="";public static void receive(ServerStorageNetwork.Reply r){if(syncScope()==null)return;if(r.action()==ServerStorageNetwork.READ){reads.receive(r.file(),r.offset(),r.text(),r.data());return;}if(r.action()>=ServerStorageNetwork.BEGIN&&r.action()<=ServerStorageNetwork.COMMIT&&(upload==null||(r.action()!=ServerStorageNetwork.BEGIN&&!r.file().equals(uploadId))))return;if(r.offset()<0){if(r.action()>=ServerStorageNetwork.BEGIN&&r.action()<=ServerStorageNetwork.COMMIT){UploadNotices.record(UploadNoticeState.Outcome.UNCONFIRMED);upload=null;uploadId=null;}status=r.text();}else if(r.action()==ServerStorageNetwork.BEGIN){uploadId=r.file();next(0);}else if(r.action()==ServerStorageNetwork.WRITE)next(r.offset());else if(r.action()==ServerStorageNetwork.COMMIT){
  boolean ok=UploadNoticeState.committed(uploadId,r.file(),size,confirmed,r.offset());
  UploadNotices.record(ok?UploadNoticeState.Outcome.CONFIRMED:UploadNoticeState.Outcome.UNCONFIRMED);upload=null;uploadId=null;status=ok?r.text():"storage.custommusic.error";}else if(r.action()==ServerStorageNetwork.PLAY)status=r.text();if(Minecraft.getInstance().screen instanceof ServerStorageScreen screen)screen.receive(r);if(Minecraft.getInstance().screen instanceof ComputerScreen screen)screen.storageReply(r);}
 public static void upload(Path file,BlockPos pos){if(syncScope()==null||upload!=null)return;uploadId=null;long ticket=++generation;size=confirmed=0;upload=file;uploadPos=pos;files.execute(()->{try{if(Files.isSymbolicLink(file)||!Files.isRegularFile(file))throw new java.io.IOException();long bytes=Files.size(file);String name=file.getFileName().toString();if(!ServerStorageNetwork.validName(name))throw new java.io.IOException();Minecraft.getInstance().execute(()->{syncScope();if(generation!=ticket||upload==null)return;size=bytes;status="storage.custommusic.uploading";ServerStorageNetwork.send(new ServerStorageNetwork.Request(pos,ServerStorageNetwork.ZERO,ServerStorageNetwork.BEGIN,size,name,new byte[0]));});}catch(Exception ex){failed(ticket);}});}
 private static void next(long offset){if(upload==null)return;long ticket=generation;confirmed=offset;var path=upload;long remaining=size-offset;files.execute(()->{try{byte[] data=new byte[(int)Math.min(30720,remaining)];if(data.length>0)try(var in=FileChannel.open(path,StandardOpenOption.READ)){in.position(offset);var b=ByteBuffer.wrap(data);while(b.hasRemaining())if(in.read(b)<0)throw new java.io.EOFException();}Minecraft.getInstance().execute(()->{syncScope();if(generation!=ticket||upload==null)return;status="storage.custommusic.uploading";ServerStorageNetwork.send(new ServerStorageNetwork.Request(uploadPos,uploadId,data.length==0?ServerStorageNetwork.COMMIT:ServerStorageNetwork.WRITE,offset,"",data));});}catch(Exception ex){failed(ticket);}});}
 public static String url(String source,BlockPos pos){
  UUID file=ServerStorageNetwork.asset(source);if(file==null)return source;
  var scope=syncScope();if(scope==null)return "";
  try{
   if(http==null){
    http=HttpServer.create(new InetSocketAddress("127.0.0.1",0),8);
    web=new ThreadPoolExecutor(4,4,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(8),r->{var t=new Thread(r,"CustomMusic storage range");t.setDaemon(true);return t;});
    http.setExecutor(web);http.createContext("/video/",StorageClient::serve);http.start();
   }
   UUID key=routes.values().stream().filter(r->r.scope==scope&&r.file.equals(file)&&r.pos.equals(pos)).map(Route::id).findFirst().orElseGet(()->{
    if(routes.size()>=64){var expired=routes.remove(routes.keySet().iterator().next());if(expired!=null)reads.forgetRoute(expired);}
    UUID id=UUID.randomUUID();routes.put(id,new Route(id,file,pos.immutable(),scope));return id;
   });
   return "http://127.0.0.1:"+http.getAddress().getPort()+"/video/"+key;
  }catch(Exception ex){status="storage.custommusic.error";return "";}
 }
 private static StorageReadCoordinator.Chunk read(Route route,long offset,boolean metadataOnly)throws Exception{
  synchronized(lock){
   if(!current(route))throw new java.io.IOException("Storage route expired");
   var pending=reads.begin(route.scope,route,route.file,offset,metadataOnly);
   try{
    Minecraft.getInstance().execute(()->{
     try{
      syncScope();
      if(!current(route)||!reads.dispatch(pending)){reads.fail(pending,"Storage route expired");return;}
      ServerStorageNetwork.send(new ServerStorageNetwork.Request(route.pos,route.file,ServerStorageNetwork.READ,offset,pending.requestText(),new byte[0]));
     }catch(Exception ex){reads.fail(pending,"Storage read failed");}
    });
    var r=pending.result.get(30,TimeUnit.SECONDS);
    if(!current(route)||r.offset()<0)throw new java.io.IOException("Read denied or expired");
    return r;
   }finally{reads.finish(pending);}
  }
 }
 private static void serve(HttpExchange x)throws java.io.IOException{try(x){var headers=x.getResponseHeaders();headers.set("Access-Control-Allow-Origin","*");headers.set("Access-Control-Allow-Methods","GET, HEAD, OPTIONS");headers.set("Access-Control-Allow-Headers","Range");headers.set("Access-Control-Allow-Private-Network","true");headers.set("Cache-Control","no-store");if(x.getRequestMethod().equals("OPTIONS")){x.sendResponseHeaders(204,-1);return;}if(!x.getRequestMethod().equals("GET")&&!x.getRequestMethod().equals("HEAD")){x.sendResponseHeaders(405,-1);return;}Route route;try{String path=x.getRequestURI().getRawPath();UUID id=UUID.fromString(path.substring(7));route=x.getRequestURI().getRawQuery()==null&&path.equals("/video/"+id)?routes.get(id):null;}catch(Exception ex){route=null;}if(!current(route)){x.sendResponseHeaders(404,-1);return;}try{String requested=x.getRequestHeaders().getFirst("Range");var first=read(route,0,x.getRequestMethod().equals("HEAD")||requested!=null&&!requested.startsWith("bytes=0-"));String[] metadata=first.text().split("\\|",2);long size=Long.parseLong(metadata[0]),start=0,end=size-1;String range=x.getRequestHeaders().getFirst("Range");int code=200;if(range!=null){var match=java.util.regex.Pattern.compile("bytes=([0-9]*)-([0-9]*)").matcher(range);if(!match.matches()||match.group(1).isEmpty()&&match.group(2).isEmpty()){x.sendResponseHeaders(416,-1);return;}if(match.group(1).isEmpty())start=Math.max(0,size-Long.parseLong(match.group(2)));else{start=Long.parseLong(match.group(1));if(!match.group(2).isEmpty())end=Math.min(end,Long.parseLong(match.group(2)));}code=206;}if(start<0||start>=size||end<start){headers.set("Content-Range","bytes */"+size);x.sendResponseHeaders(416,-1);return;}headers.set("Content-Type",metadata.length>1?metadata[1]:"application/octet-stream");headers.set("Accept-Ranges","bytes");headers.set("Content-Length",Long.toString(end-start+1));if(code==206)headers.set("Content-Range","bytes "+start+"-"+end+"/"+size);if(!current(route))throw new java.io.IOException("Storage route expired");if(x.getRequestMethod().equals("HEAD")){x.sendResponseHeaders(code,-1);return;}x.sendResponseHeaders(code,end-start+1);for(long offset=start;offset<=end;){if(!current(route))throw new java.io.IOException("Storage route expired");var r=offset==0&&first.data().length>0?first:read(route,offset,false);int n=(int)Math.min(r.data().length,end-offset+1);if(n<1)break;if(!current(route))throw new java.io.IOException("Storage route expired");x.getResponseBody().write(r.data(),0,n);offset+=n;}}catch(Exception ex){try{x.sendResponseHeaders(503,-1);}catch(Exception ignored){}}}}
 @net.neoforged.bus.api.SubscribeEvent public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post e){syncScope();UploadNotices.tick();}
 @net.neoforged.bus.api.SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){
  if(e.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel)adoptScope(reads.unload(e.getLevel()));
 }
 @net.neoforged.bus.api.SubscribeEvent public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e){
  UploadNotices.logout();reads.logout();clientScope=null;generation++;upload=null;uploadId=null;routes.clear();
  if(http!=null)http.stop(0);if(web!=null)web.shutdownNow();http=null;web=null;status="";
 }
}
