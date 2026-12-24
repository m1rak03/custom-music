package ru.custommusic;

import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.custommusic.media.*;

/** Only the authenticated publisher's rows, with no client-supplied owner, path, or hash.
 * The scan is opt-in, serialized, size-bounded, and has no destructive endpoint. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CustomMusic.ID)
public final class PublicationSpaceNetwork {
 public record Query(BlockPos pos,UUID device,int menuId,long nonce,boolean scan) implements CustomPacketPayload {
  public static final Type<Query> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"publication_space"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Query> CODEC=StreamCodec.of((b,v)->{b.writeBlockPos(v.pos);b.writeUUID(v.device);b.writeVarInt(v.menuId);b.writeLong(v.nonce);b.writeBoolean(v.scan);},b->new Query(b.readBlockPos(),b.readUUID(),b.readVarInt(),b.readLong(),b.readBoolean()));
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public enum Status {QUOTA,SCANNED,DISABLED,BUSY,ERROR}
 public record Result(BlockPos pos,UUID device,int menuId,long nonce,Status status,long byteLimit,int fileLimit,long used,long reserved,int files,int pending,int unknown,List<PublicationInspection.Match> matches) implements CustomPacketPayload {
  public Result{matches=List.copyOf(matches);}
  public static final Type<Result> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"publication_space_result"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Result> CODEC=StreamCodec.of((b,v)->{
   b.writeBlockPos(v.pos);b.writeUUID(v.device);b.writeVarInt(v.menuId);b.writeLong(v.nonce);b.writeEnum(v.status);b.writeVarLong(v.byteLimit);b.writeVarInt(v.fileLimit);b.writeVarLong(v.used);b.writeVarLong(v.reserved);
   b.writeVarInt(v.files);b.writeVarInt(v.pending);b.writeVarInt(v.unknown);b.writeVarInt(v.matches.size());
   for(var m:v.matches){b.writeVarInt(m.group());b.writeUtf(m.title(),80);b.writeVarLong(m.bytes());}
  },b->{var pos=b.readBlockPos();var device=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong();var status=b.readEnum(Status.class);
   long byteLimit=b.readVarLong();int fileLimit=b.readVarInt();long used=b.readVarLong(),reserved=b.readVarLong();int files=b.readVarInt(),pending=b.readVarInt(),unknown=b.readVarInt(),n=b.readVarInt();
   int cap=PublishedMediaStore.MAX_OWNER_FILES;long max=PublishedMediaStore.MAX_OWNER_BYTES;
   if(byteLimit<0||byteLimit>max||fileLimit<0||fileLimit>cap||used<0||used>byteLimit||reserved<0||reserved>byteLimit-used||files<0||files>fileLimit||pending<0||pending>fileLimit-files||unknown<0||unknown>files||n<0||n>files-unknown||n>cap||status!=Status.SCANNED&&(unknown!=0||n!=0))throw new IllegalArgumentException("Invalid storage summary");
   var rows=new ArrayList<PublicationInspection.Match>();
   for(int i=0;i<n;i++){int group=b.readVarInt();String title=b.readUtf(80);long size=b.readVarLong();if(group<1||group>cap/2||!PublishedMediaStore.validTitle(title)||size<=0||size>PublishedMediaStore.MAX_FILE)throw new IllegalArgumentException("Invalid duplicate record");rows.add(new PublicationInspection.Match(group,title,size));}
   return new Result(pos,device,menu,nonce,status,byteLimit,fileLimit,used,reserved,files,pending,unknown,rows);});
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public static Consumer<Result> client=p->{};
 public static void register(RegisterPayloadHandlersEvent e){
  var r=e.registrar("1");r.playToServer(Query.TYPE,Query.CODEC,(q,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer p)handle(p,q);}));
  r.playToClient(Result.TYPE,Result.CODEC,(v,c)->c.enqueueWork(()->client.accept(v)));
 }
 public static void send(Query q){PacketDistributor.sendToServer(q);}
 private static final Map<UUID,Long> queryAt=new HashMap<>(),scanAt=new HashMap<>();
 private record Work(Object tag,Future<?> job){}
 private static final Map<UUID,Work> scans=new HashMap<>();
 private static final ThreadPoolExecutor io=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,new SynchronousQueue<>(),r->{var t=new Thread(r,"CustomMusic private duplicates");t.setDaemon(true);return t;});
 public static ComputerEntity authorizedComputer(ServerPlayer p,Query q){
  if(!p.isAlive()||p.isSpectator()||!(p.containerMenu instanceof ComputerMenu m)||m.containerId!=q.menuId||!m.pos.equals(q.pos)||!p.serverLevel().hasChunkAt(q.pos)||!m.stillValid(p)||!m.canControl(p))return null;
  var c=m.computer();return c!=null&&c.powered&&q.device.equals(c.id)?c:null;
 }
 private static void handle(ServerPlayer p,Query q){
  var c=authorizedComputer(p,q);if(c==null)return;
  UUID owner=p.getUUID();long now=System.nanoTime();var last=queryAt.get(owner);
  if(last!=null&&now-last<250_000_000L)return;
  queryAt.put(owner,now);var svc=ServerMediaLibrary.service(p.server);
  var usage=svc==null?null:svc.publicationUsage(owner);
  if(usage==null){reply(p,q,Status.DISABLED,null,null);return;}
  if(!q.scan){reply(p,q,Status.QUOTA,usage,null);return;}
  Long previous=scanAt.get(owner);
  if(scans.containsKey(owner)||previous!=null&&now-previous<30_000_000_000L){reply(p,q,Status.BUSY,usage,null);return;}
  var menu=p.containerMenu;var epoch=c.groupPowerEpoch();var server=p.server;var snapshot=svc.owned(owner);Object tag=new Object();
  try{
   var job=io.submit(()->{
    PublicationInspection.Report report=null;
    try{report=svc.inspectPublications(owner);}catch(Exception ignored){/* No paths or filename errors in replies. */}
    var result=report;
    server.execute(()->{
     var completed=scans.get(owner);if(completed==null||completed.tag()!=tag)return;scans.remove(owner);
     if(server.getPlayerList().getPlayer(owner)!=p||ServerMediaLibrary.service(server)!=svc)return;
     if(p.containerMenu!=menu||authorizedComputer(p,q)!=c||c.groupPowerEpoch()!=epoch)return;
     // Report is a snapshot of the scanned set. Concurrent publications can change counts;
     // if a removal makes this report inconsistent, require a fresh scan.
     var fresh=svc.publicationUsage(owner);
     if(fresh==null)reply(p,q,Status.DISABLED,null,null);
     else if(result==null||!snapshot.equals(svc.owned(owner))||result.matches().size()+result.unreadable()>fresh.files())reply(p,q,Status.ERROR,fresh,null);
     else reply(p,q,Status.SCANNED,fresh,result);
    });
   });
   scans.put(owner,new Work(tag,job));scanAt.put(owner,now);
  }catch(RejectedExecutionException busy){reply(p,q,Status.BUSY,usage,null);}
 }
 private static void reply(ServerPlayer p,Query q,Status status,PublicationInspection.Usage usage,PublicationInspection.Report report){
  PacketDistributor.sendToPlayer(p,new Result(q.pos,q.device,q.menuId,q.nonce,status,usage==null?0:usage.byteLimit(),usage==null?0:usage.fileLimit(),usage==null?0:usage.used(),usage==null?0:usage.reserved(),usage==null?0:usage.files(),usage==null?0:usage.pending(),report==null?0:report.unreadable(),report==null?List.of():report.matches()));
 }
 private static void cancel(UUID id){var job=scans.remove(id);if(job!=null)job.job().cancel(true);}
 @SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){var id=e.getEntity().getUUID();cancel(id);queryAt.remove(id);scanAt.remove(id);}
 @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent e){for(var job:scans.values())job.job().cancel(true);scans.clear();queryAt.clear();scanAt.clear();}
 private PublicationSpaceNetwork(){}
}
