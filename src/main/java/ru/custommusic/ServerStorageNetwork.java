package ru.custommusic;
import com.google.gson.*;import java.util.*;import java.util.concurrent.*;import java.nio.file.*;import java.nio.*;import java.nio.channels.*;import net.minecraft.core.*;import net.minecraft.server.level.*;import net.minecraft.network.*;import net.minecraft.network.codec.*;import net.minecraft.network.protocol.common.custom.*;import net.minecraft.resources.*;import net.neoforged.neoforge.network.*;import net.neoforged.neoforge.network.event.*;
/** File chunks, not decoded video frames. Stop-and-wait bounds memory and network queues. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CustomMusic.ID)
public final class ServerStorageNetwork {
 public static final int LIST=0,BEGIN=1,WRITE=2,COMMIT=3,READ=4,PLAY=5,PAUSE=6,RESUME=7,STOP=8,SEEK=9,STATUS=10;public static final UUID ZERO=new UUID(0,0);public static java.util.function.Consumer<Reply> client=p->{};
 public record Request(BlockPos pos,UUID file,int action,long offset,String text,byte[] data) implements CustomPacketPayload {public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"storage_request"));public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{b.writeBlockPos(p.pos);b.writeUUID(p.file);b.writeVarInt(p.action);b.writeLong(p.offset);b.writeUtf(p.text,128);b.writeByteArray(p.data);},b->new Request(b.readBlockPos(),b.readUUID(),b.readVarInt(),b.readLong(),b.readUtf(128),b.readByteArray(32768)));public Type<? extends CustomPacketPayload> type(){return TYPE;}}
 public record Reply(UUID file,int action,long offset,String text,byte[] data) implements CustomPacketPayload {public static final Type<Reply> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"storage_reply"));public static final StreamCodec<RegistryFriendlyByteBuf,Reply> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.file);b.writeVarInt(p.action);b.writeLong(p.offset);b.writeUtf(p.text,16000);b.writeByteArray(p.data);},b->new Reply(b.readUUID(),b.readVarInt(),b.readLong(),b.readUtf(16000),b.readByteArray(262144)));public Type<? extends CustomPacketPayload> type(){return TYPE;}}
 public static void register(RegisterPayloadHandlersEvent e){var r=e.registrar("2");r.playToServer(Request.TYPE,Request.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer s)handle(s,p);}));r.playToClient(Reply.TYPE,Reply.CODEC,(p,c)->c.enqueueWork(()->client.accept(p)));}public static void send(Request p){PacketDistributor.sendToServer(p);}
 public record Asset(UUID id,UUID block,UUID author,String name,long size){}
 private record Domain(ServerPlayer player,Object connection,ServerLevel level){}
 private record Upload(UUID file,UUID block,UUID owner,String name,long size,long offset,long touched,Domain domain){}
 /** A worker always owns the world paths/catalog/maps it started with. It
  * cannot accidentally publish into a later world after server shutdown. */
 private static final class Session {
  final net.minecraft.server.MinecraftServer owner;
  final Path folder;
  final StorageCatalog catalog;
  final ThreadPoolExecutor io;
  final Map<UUID,Asset> assets=new ConcurrentHashMap<>();
  final Map<UUID,Upload> uploads=new HashMap<>(); // worker only
  final Map<UUID,Domain> domains=new ConcurrentHashMap<>();
  final Map<UUID,long[]> rates=new HashMap<>(); // game thread only
  volatile boolean active=true;
  // Published only by the catalog owner/worker after a successful load or commit.
  // Immutable and aggregate-only: game-thread indicators never inspect uploads or paths.
  volatile Map<UUID,StoragePanelSummary> panelCounts;
  void publishPanelCounts(){
    var next=new HashMap<UUID,StoragePanelSummary>();
    for(var asset:assets.values())next.merge(asset.block,new StoragePanelSummary(1,asset.size),StoragePanelSummary::plus);
    panelCounts=Map.copyOf(next);
  }
  Session(net.minecraft.server.MinecraftServer owner){
   this.owner=owner;
   folder=owner.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("custommusic-storage");
   catalog=new StorageCatalog(folder);
   io=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(64),r->{var t=new Thread(r,"CustomMusic storage IO");t.setDaemon(true);return t;});
  }
  Path path(UUID id){return folder.resolve(id+".media");}
 }
 private static volatile Session session;
 private static volatile Session retiring;
 private record RequestContext(Session state,UUID playerId,Domain domain,BlockPos pos,StorageReadGuard guard,StorageReadProtocol.Query query){}
 public static UUID asset(String url){try{return url!=null&&url.startsWith("storage:")?UUID.fromString(url.substring(8)):null;}catch(Exception e){return null;}}
 private static boolean current(RequestContext ctx){return ctx.state.active&&ctx.state.domains.get(ctx.playerId)==ctx.domain;}
 /** All payload delivery, including worker errors, returns to the captured
  * game thread. Successful READ bytes are re-authorized at delivery time. */
 private static void deliver(RequestContext ctx,Reply r){
  var p=ctx.domain.player;
  var state=session;
  if(!current(ctx)||state!=ctx.state||p.server!=state.owner||!p.isAlive()
      ||!ctx.guard.sameSession(state,p,p.connection,p.serverLevel())
      ||p.server.getPlayerList().getPlayer(ctx.playerId)!=p||!p.connection.getConnection().isConnected())return;
  if(r.action==READ){
   var level=p.serverLevel();
   var endpoint=level.hasChunkAt(ctx.pos)?level.getBlockEntity(ctx.pos):null;
   UUID file=r.file;
   if(r.offset>=0&&!ctx.guard.routeAllowed(endpoint,()->canRead(state,p,ctx.pos,file)))
    r=new Reply(r.file,READ,-1,"storage.custommusic.denied",new byte[0]);
   r=new Reply(r.file,r.action,r.offset,ctx.query.reply(r.text),r.data);
  }
  PacketDistributor.sendToPlayer(p,r);
 }
 private static void reply(RequestContext ctx,Reply r){if(current(ctx))ctx.state.owner.execute(()->deliver(ctx,r));}
 public static boolean validName(String name){return name!=null&&name.length()<=100&&!name.contains("/")&&!name.contains("\\")&&name.chars().noneMatch(Character::isISOControl)&&name.toLowerCase(java.util.Locale.ROOT).matches(".+\\.(mp4|webm|mkv|avi|mov|mp3)");}
 public static String mime(String name){String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);return switch(ext){case "mp3"->"audio/mpeg";case "mp4","m4v"->"video/mp4";case "webm"->"video/webm";case "mov"->"video/quicktime";default->"application/octet-stream";};}
 private static List<BlockPos> nearby(net.minecraft.server.level.ServerLevel level,BlockPos pos){
  var result=new ArrayList<BlockPos>();
  for(int x=(pos.getX()-16)>>4;x<=((pos.getX()+16)>>4);x++)
   for(int z=(pos.getZ()-16)>>4;z<=((pos.getZ()+16)>>4);z++){
    var chunk=level.getChunkSource().getChunkNow(x,z);
    if(chunk==null)continue;
    for(var at:chunk.getBlockEntities().keySet())
     if(Math.abs(at.getX()-pos.getX())<=16&&Math.abs(at.getZ()-pos.getZ())<=16&&Math.abs(at.getY()-pos.getY())<=4)result.add(at);
   }
  return result;
 }

 private static boolean storageMenu(ServerPlayer p,BlockPos pos){return p.containerMenu instanceof ServerStorageMenu m&&m.pos.equals(pos)&&m.stillValid(p);}
 public static ComputerEntity contextComputer(ServerPlayer p,BlockPos pos){if(p.containerMenu instanceof ComputerMenu m&&m.pos.equals(pos)&&m.stillValid(p)&&m.computer()!=null&&m.computer().powered)return m.computer();if(!storageMenu(p,pos))return null;var candidates=new ArrayList<ComputerEntity>();for(var at:nearby(p.serverLevel(),pos)){if(p.serverLevel().hasChunkAt(at)&&p.serverLevel().getBlockEntity(at) instanceof ComputerEntity c&&c.powered&&c.allowed(p))candidates.add(c);}return candidates.stream().min(Comparator.comparingDouble(c->c.getBlockPos().distSqr(pos))).orElse(null);}
 public static Set<UUID> visibleBlocks(ServerPlayer p,BlockPos pos){var level=p.serverLevel();if(storageMenu(p,pos)&&level.getBlockEntity(pos) instanceof ServerStorageEntity e)return e.group();var c=contextComputer(p,pos);if(c==null)return Set.of();var ids=new HashSet<UUID>();for(var at:ru.custommusic.network.MediaNetworks.connected(level,pos))if(level.hasChunkAt(at)&&level.getBlockEntity(at) instanceof ServerStorageEntity e)ids.addAll(e.group());for(var at:nearby(p.serverLevel(),pos)){if(level.hasChunkAt(at)&&level.getBlockEntity(at) instanceof ServerStorageEntity e&&!ids.contains(e.id))ids.addAll(e.group());}return Set.copyOf(ids);}
 /** Immediate, no-IO status based on the latest committed catalog, restricted to the loaded current device group. */
 static StoragePanelSummary panelSummary(ServerLevel level,Set<UUID> group){
  var s=session;if(s==null||!s.active||s.owner!=level.getServer())return null;
  var counts=s.panelCounts;return counts==null?null:StoragePanelSummary.group(counts,group);
 }
 static int panelState(ServerLevel level,UUID id){
  var s=session;if(s==null||!s.active||s.owner!=level.getServer())return 0;
  var counts=s.panelCounts;return counts==null?0:counts.containsKey(id)?2:1;
 }
 public static Asset get(UUID id){var s=session;return s==null?null:s.assets.get(id);}
 public static java.util.List<DisplayEntity> outputs(ComputerEntity c){if(!(c.getLevel() instanceof ServerLevel l))return List.of();return ru.custommusic.network.MediaNetworks.connected(l,c.getBlockPos()).stream().filter(l::hasChunkAt).map(l::getBlockEntity).filter(DisplayEntity.class::isInstance).map(DisplayEntity.class::cast).filter(d->c.id.equals(d.computerId)&&"connected".equals(d.route)).toList();}
 public static int playback(ServerPlayer p,ComputerEntity c,int action,Asset a,long position,long now){if(c==null||!c.powered||!c.allowed(p)||position<0||position>SharedPlayback.MAX_POSITION)return 0;int count=0;for(var d:outputs(c)){if(!d.allowed(p))continue;if(action==PLAY){if(a==null||!d.canSettings(p)||!SharedVideoNetwork.canStart(p.serverLevel(),d))continue;d.sharedVideo.clear(now);d.sharedVideo.setLoop(false);d.sharedVideo.source("storage:"+a.id,now);d.sharedVideo.command(SharedPlayback.PLAYING,0,now);}else{if(asset(d.sharedVideo.url())==null)continue;if(action==STOP){d.sharedVideo.clear(now);}else if(action==PAUSE)d.sharedVideo.command(SharedPlayback.PAUSED,d.sharedVideo.position(now),now);else if(action==RESUME){if(!SharedVideoNetwork.canStart(p.serverLevel(),d))continue;d.sharedVideo.command(SharedPlayback.PLAYING,d.sharedVideo.position(now),now);}else if(action==SEEK){long target=d.sharedVideo.duration()>0?Math.min(position,d.sharedVideo.duration()):position;d.sharedVideo.command(d.sharedVideo.mode(),target,now);}else continue;}d.sharedActive=d.sharedVideo.configured();d.sync();SharedVideoNetwork.refreshViewers(d);count++;}if(count>0){if(action==PLAY){c.storageSource="storage:"+a.id;c.presenting=false;c.desktopLayout="";c.publishPresentation();}if(action==STOP)c.storageSource="";c.sync();ru.custommusic.network.MediaNetworks.changed(c.getLevel(),c.getBlockPos());}return count;}
 public record PlaybackInfo(UUID computer,UUID file,String title,int mode,long position){}
 private static Reply status(Session s,ServerPlayer p,BlockPos pos){
  var c=contextComputer(p,pos);DisplayEntity d=c==null?null:outputs(c).stream().filter(v->v.canView(p)&&asset(v.sharedVideo.url())!=null).findFirst().orElse(null);
  var id=d==null?ZERO:asset(d.sharedVideo.url());var a=s.assets.get(id);
  return new Reply(id,STATUS,0,new Gson().toJson(new PlaybackInfo(c==null?ZERO:c.id,id,a==null?"":a.name,d==null?SharedPlayback.STOPPED:d.sharedVideo.mode(),d==null?0:d.sharedVideo.position(SharedPlayback.now()))),new byte[0]);
 }
 private static boolean canRead(Session state,ServerPlayer p,BlockPos pos,UUID file){
  var a=state.assets.get(file);if(a==null||!p.serverLevel().hasChunkAt(pos))return false;
  if(storageMenu(p,pos)||contextComputer(p,pos)!=null)return visibleBlocks(p,pos).contains(a.block);
  if(p.serverLevel().getBlockEntity(pos) instanceof DisplayEntity d)return SharedVideoNetwork.canWatch(p,d)&&file.equals(asset(d.sharedVideo.url()));
  return false;
 }
 private static void cleanupUploads(Session s,long now){
  for(var id:List.copyOf(s.uploads.keySet())){
   var u=s.uploads.get(id);
   if(u!=null&&(now-u.touched>120000||s.domains.get(id)!=u.domain)){
    s.uploads.remove(id);
    try{Files.deleteIfExists(s.folder.resolve(u.file+".part"));}catch(java.io.IOException ignored){}
   }
  }
 }
 private static Reply error(Request r,String message){return new Reply(r.file,r.action,-1,message,new byte[0]);}
 private static void handle(ServerPlayer p,Request r){
  Session s=session;
  if(s==null||!s.active||s.owner!=p.server||!p.isAlive()||!p.connection.getConnection().isConnected()||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
  var level=p.serverLevel();UUID playerId=p.getUUID();var connection=p.connection;
  Domain domain=s.domains.compute(playerId,(id,old)->old!=null&&old.player==p&&old.connection==connection&&old.level==level?old:new Domain(p,connection,level));
  var endpoint=level.hasChunkAt(r.pos)?level.getBlockEntity(r.pos):null;
  StorageReadProtocol.Query query;
  try{query=r.action==READ?StorageReadProtocol.parse(r.text):null;}catch(IllegalArgumentException invalid){return;}
  var ctx=new RequestContext(s,playerId,domain,r.pos.immutable(),new StorageReadGuard(s,p,connection,level,endpoint),query);
  long millis=System.currentTimeMillis();var rate=s.rates.computeIfAbsent(playerId,k->new long[]{millis,0});
  if(millis-rate[0]>=1000){rate[0]=millis;rate[1]=0;}
  if(++rate[1]>200){deliver(ctx,error(r,"storage.custommusic.busy"));return;}
  ServerStorageEntity e=endpoint instanceof ServerStorageEntity storage?storage:null;
  boolean menu=r.action!=READ&&(storageMenu(p,r.pos)||contextComputer(p,r.pos)!=null);
  if(r.action==READ?!canRead(s,p,r.pos,r.file):!menu){deliver(ctx,error(r,"storage.custommusic.denied"));return;}
  Set<UUID> ids=(r.action==READ||r.action>=PAUSE)?Set.of():visibleBlocks(p,r.pos);
  boolean manage=e!=null&&(p.hasPermissions(2)||playerId.equals(e.owner));
  if(r.action==STATUS){deliver(ctx,status(s,p,r.pos));return;}
  if(r.action>=PLAY&&r.action<=SEEK){
   var c=contextComputer(p,r.pos);var a=s.assets.get(r.file);
   if(c==null){deliver(ctx,error(r,"storage.custommusic.computer"));return;}
   if(r.action==PLAY&&(a==null||!ids.contains(a.block))){deliver(ctx,error(r,"storage.custommusic.denied"));return;}
   int count=playback(p,c,r.action,a,r.offset,SharedPlayback.now());
   deliver(ctx,new Reply(r.file,r.action,count,count>0?(r.action==PLAY?"storage.custommusic.playing":"storage.custommusic.controlled"):"storage.custommusic.no_screen",new byte[0]));
   deliver(ctx,status(s,p,r.pos));return;
  }
  UUID block=e==null?ZERO:e.id;
  try{s.io.execute(()->{
   try{
    if(!s.active)return;
    long now=System.currentTimeMillis();cleanupUploads(s,now);
    if(!current(ctx))return; // expired queued work cannot read or change the new scope
    if(!s.catalog.ready())throw new java.io.IOException("Catalog unavailable");
    if(r.action==LIST){
     var list=s.assets.values().stream().filter(a->ids.contains(a.block)).sorted(Comparator.comparing(Asset::name).thenComparing(Asset::id)).skip(Math.max(0,r.offset)).limit(11).toList();
     reply(ctx,new Reply(ZERO,LIST,ids.size(),new Gson().toJson(list),new byte[0]));
    }else if(r.action==BEGIN){
     if(s.catalog.reservedCount()+s.assets.size()+s.uploads.size()-(s.uploads.containsKey(playerId)?1:0)>=StorageCatalog.MAX_FILES||!manage||(s.uploads.size()>=8&&!s.uploads.containsKey(playerId))||!validName(r.text)||r.offset<1||r.offset>256L*16*1024*1024*1024)throw new java.io.IOException("Upload denied/invalid file");
     var previous=s.uploads.remove(playerId);if(previous!=null)Files.deleteIfExists(s.folder.resolve(previous.file+".part"));
     long used=s.assets.values().stream().filter(a->ids.contains(a.block)).mapToLong(Asset::size).sum()+s.uploads.values().stream().filter(u->ids.contains(u.block)).mapToLong(Upload::size).sum();
     if(used+r.offset>ids.size()*16L*1024*1024*1024)throw new java.io.IOException("Storage capacity exceeded");
     UUID id=UUID.randomUUID();Files.createFile(s.folder.resolve(id+".part"));
     s.uploads.put(playerId,new Upload(id,block,playerId,r.text,r.offset,0,now,domain));
     if(!current(ctx)){cleanupUploads(s,now);return;}
     reply(ctx,new Reply(id,BEGIN,0,"",new byte[0]));
    }else if(r.action==WRITE||r.action==COMMIT){
     var u=s.uploads.get(playerId);
     if(!manage||u==null||u.domain!=domain||!u.file.equals(r.file)||!ids.contains(u.block)||u.offset!=r.offset)throw new java.io.IOException("Invalid upload sequence");
     if(r.action==WRITE){
      if(r.data.length<1||u.offset+r.data.length>u.size)throw new java.io.IOException("Invalid chunk");
      try(var out=FileChannel.open(s.folder.resolve(u.file+".part"),StandardOpenOption.WRITE)){
       out.position(u.offset);var buf=ByteBuffer.wrap(r.data);while(buf.hasRemaining())if(out.write(buf)<=0)throw new java.io.IOException("No write progress");
      }
      s.uploads.put(playerId,new Upload(u.file,u.block,u.owner,u.name,u.size,u.offset+r.data.length,now,domain));
      if(!current(ctx)){cleanupUploads(s,now);return;}
      reply(ctx,new Reply(u.file,WRITE,u.offset+r.data.length,"",new byte[0]));
     }else{
      if(u.offset!=u.size||!current(ctx))throw new java.io.IOException("Incomplete or expired upload");
      Files.move(s.folder.resolve(u.file+".part"),s.path(u.file));
      s.assets.put(u.file,new Asset(u.file,u.block,u.owner,u.name,u.size));
      try{s.catalog.save(s.assets.values());}catch(Exception failure){s.assets.remove(u.file);Files.deleteIfExists(s.path(u.file));throw failure;}finally{s.uploads.remove(playerId);}
      // An indicator aggregation cannot roll back a successful committed media transaction.
      try{s.publishPanelCounts();}catch(RuntimeException invalid){s.panelCounts=null;com.mojang.logging.LogUtils.getLogger().warn("Storage indicator unavailable");}
      reply(ctx,new Reply(u.file,COMMIT,u.size,"storage.custommusic.uploaded",new byte[0]));
     }
    }else if(r.action==READ){
     var a=s.assets.get(r.file);if(a==null||r.offset<0||r.offset>a.size)throw new java.io.IOException("Invalid read");
     byte[] bytes=new byte[(int)Math.min(query.maxBytes(),a.size-r.offset)];
     try(var in=FileChannel.open(s.path(r.file),StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
      in.position(r.offset);var b=ByteBuffer.wrap(bytes);while(b.hasRemaining())if(in.read(b)<=0)throw new java.io.EOFException();
     }
     reply(ctx,new Reply(r.file,READ,r.offset,a.size+"|"+mime(a.name),bytes));
    }
   }catch(Exception ex){reply(ctx,error(r,"storage.custommusic.error"));}
  });}catch(RejectedExecutionException ex){deliver(ctx,error(r,"storage.custommusic.busy"));}
 }
 @net.neoforged.bus.api.SubscribeEvent public static void started(net.neoforged.neoforge.event.server.ServerStartedEvent e){
  if(session!=null||(retiring!=null&&!retiring.io.isTerminated())){
   com.mojang.logging.LogUtils.getLogger().error("Storage disabled: earlier storage worker has not exited");return;
  }
  retiring=null;var s=new Session(e.getServer());session=s;
  s.io.execute(()->{
   try{var loaded=s.catalog.load();if(s.active){s.assets.putAll(loaded);s.publishPanelCounts();}}
   catch(Exception failure){com.mojang.logging.LogUtils.getLogger().error("Storage disabled to preserve unreadable catalog at {}",s.folder,failure);}
  });
 }
 private static void scheduleCleanup(Session s){
  // If the bounded queue is full, its next job performs the same cleanup.
  try{s.io.execute(()->{if(s.active)cleanupUploads(s,System.currentTimeMillis());});}catch(RejectedExecutionException ignored){}
 }
 private static void invalidate(ServerPlayer p,boolean logout,boolean replacement){
  var s=session;if(s==null||s.owner!=p.server)return;
  UUID id=p.getUUID();s.domains.computeIfPresent(id,(key,old)->old.player==p||replacement?null:old);
  if(logout)s.rates.remove(id);
  scheduleCleanup(s);
 }
 @net.neoforged.bus.api.SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p)invalidate(p,true,false);}
 @net.neoforged.bus.api.SubscribeEvent public static void changedDimension(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e){if(e.getEntity() instanceof ServerPlayer p)invalidate(p,false,false);}
 @net.neoforged.bus.api.SubscribeEvent public static void respawn(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e){if(e.getEntity() instanceof ServerPlayer p)invalidate(p,false,true);}
 @net.neoforged.bus.api.SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.LevelEvent.Unload e){
  var s=session;if(s==null||!(e.getLevel() instanceof ServerLevel level)||s.owner!=level.getServer())return;
  s.domains.entrySet().removeIf(entry->entry.getValue().level==level);scheduleCleanup(s);
 }
 @net.neoforged.bus.api.SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e){
  var s=session;if(s==null||s.owner!=e.getServer())return;
  s.active=false;retiring=s;session=null;s.domains.clear();s.rates.clear();s.io.shutdownNow();
  try{s.io.awaitTermination(5,TimeUnit.SECONDS);}catch(InterruptedException x){Thread.currentThread().interrupt();}
  if(s.io.isTerminated()&&retiring==s)retiring=null;
 }

}