package ru.custommusic;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.custommusic.network.MediaNetworks;
/** An operator's temporary numerical mixer lease. Never starts, requests, transfers, or alters media. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class AnnouncementDuckingNetwork {
 private AnnouncementDuckingNetwork(){}
 public static final int MAX_TICKS=600,MAX_OUTPUTS=32,STOP_BUTTON=111;
 public record Output(BlockPos pos,UUID generation){public Output{pos=Objects.requireNonNull(pos).immutable();Objects.requireNonNull(generation);}}
 public record State(BlockPos pos,UUID device,int menuId,UUID lease,UUID source,List<Output> outputs,int duration) implements CustomPacketPayload {
  public State{pos=Objects.requireNonNull(pos).immutable();Objects.requireNonNull(device);Objects.requireNonNull(lease);outputs=List.copyOf(outputs);
   if(menuId<0||duration<0||duration>MAX_TICKS||outputs.size()>MAX_OUTPUTS||(duration==0)!=(source==null)||(duration==0)!=outputs.isEmpty()||outputs.stream().map(Output::pos).distinct().count()!=outputs.size())throw new IllegalArgumentException("Invalid mixer lease");}
  public static final Type<State> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"announcement_mix"));
  public static final StreamCodec<RegistryFriendlyByteBuf,State> CODEC=StreamCodec.of((b,s)->{
   b.writeBlockPos(s.pos);b.writeUUID(s.device);b.writeVarInt(s.menuId);b.writeUUID(s.lease);b.writeVarInt(s.duration);
   if(s.duration>0){b.writeUUID(s.source);b.writeVarInt(s.outputs.size());for(var out:s.outputs){b.writeBlockPos(out.pos);b.writeUUID(out.generation);}}
  },b->{var p=b.readBlockPos();var id=b.readUUID();int menu=b.readVarInt();var token=b.readUUID();int time=b.readVarInt();
   if(time==0)return new State(p,id,menu,token,null,List.of(),0);
   if(time<0||time>MAX_TICKS)throw new IllegalArgumentException("Invalid duration");
   var source=b.readUUID();int n=b.readVarInt();if(n<1||n>MAX_OUTPUTS)throw new IllegalArgumentException("Invalid output count");
   var outputs=new ArrayList<Output>(n);for(int i=0;i<n;i++)outputs.add(new Output(b.readBlockPos(),b.readUUID()));
   return new State(p,id,menu,token,source,outputs,time);});
  public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public static BiConsumer<Player,State> client=(p,r)->{};
 public static void register(RegisterPayloadHandlersEvent e){AnnouncementAudienceNetwork.register(e);e.registrar("1").playToClient(State.TYPE,State.CODEC,(r,c)->c.enqueueWork(()->client.accept(c.player(),r)));}
 private record Lease(ComputerMenu menu,ComputerEntity anchor,UUID device,UUID anchorOwner,Object anchorEpoch,MediaRouteBinding source,
                      Object sourceEpoch,List<NamedOutputGroups.Member> members,List<SpeakerEntity> outputs,BooleanSupplier selection,UUID token,long start){}
 private static final Map<ServerPlayer,Lease> ACTIVE=new IdentityHashMap<>();
 private static final Map<ServerPlayer,Long> LAST=new WeakHashMap<>();
 private static boolean usable(ServerPlayer p,ComputerMenu m,ComputerEntity a){
  return p!=null&&m!=null&&a!=null&&p.containerMenu==m&&!p.isFakePlayer()&&p.isAlive()&&!p.isSpectator()&&p.serverLevel()==a.getLevel()&&m.pos.equals(a.getBlockPos())&&
   !a.isRemoved()&&p.serverLevel().hasChunkAt(m.pos)&&p.serverLevel().getBlockEntity(m.pos)==a&&m.computer()==a&&a.powered&&m.stillValid(p)&&m.canControl(p)&&m.canSettings(p)&&
   (a.owner==null||a.owner.equals(p.getUUID()))&&p.serverLevel().mayInteract(p,m.pos);
 }
 private record Seen(MultimediaEndpoint source,Object epoch,List<SpeakerEntity> outputs,Set<SpeakerEntity> routed){}
 private static Seen inspect(ServerPlayer p,ComputerMenu m,ComputerEntity anchor,MediaRouteBinding source,List<NamedOutputGroups.Member> members){
  if(!usable(p,m,anchor)||source==null||!source.valid()||!source.ownerKnown()||members.size()>MAX_OUTPUTS)return null;
  var level=p.serverLevel();var domain=MediaNetworks.switchingDomain(level,m.pos);
  if(!domain.contains(source.pos())||!level.hasChunkAt(source.pos())||!level.mayInteract(p,source.pos()))return null;
  var map=MediaNetworkMapNetwork.snapshot(p,new MediaNetworkMapNetwork.Request(m.pos,anchor.id,m.containerId,0));
  if(map==null||map.truncated())return null;
  var visible=new HashSet<BlockPos>();for(var n:map.nodes())visible.add(m.pos.offset(n.x(),n.y(),n.z()));
  if(!visible.contains(source.pos())||!(level.getBlockEntity(source.pos()) instanceof MultimediaEndpoint e)||!source.matches(level,e,p.getUUID())||!e.isPowered())return null;
  long identical=domain.stream().filter(level::hasChunkAt).map(level::getBlockEntity).filter(entry->entry instanceof MultimediaEndpoint me&&e.deviceId().equals(me.deviceId())).limit(2).count();
  if(identical!=1)return null;
  Object epoch;
  if(e instanceof ComputerEntity c&&c.presenting&&c.canView(p))epoch=c.presentationGeneration();
  else if(e instanceof DisplayEntity d&&!d.isCinemaMirror()&&d.sharedVideo.configured()&&SharedVideoNetwork.canWatch(p,d)&&ServerStorageNetwork.asset(d.sharedVideo.url())==null&&d.sharedVideo.mode()==SharedPlayback.PLAYING&&!d.sharedVideo.muted())epoch=d.sharedVideo.session();
  else return null;
  String dim=level.dimension().location().toString();var outputs=new ArrayList<SpeakerEntity>();var routed=Collections.newSetFromMap(new IdentityHashMap<SpeakerEntity,Boolean>());var seen=new HashSet<BlockPos>();var ids=new HashSet<UUID>();
  for(var member:members){if(member==null||member.kind()!=NamedOutputGroups.Kind.SPEAKER||!dim.equals(member.dimension()))return null;
   var pos=BlockPos.of(member.pos());if(!seen.add(pos)||!ids.add(member.id())||!visible.contains(pos)||!domain.contains(pos)||!level.hasChunkAt(pos)||!level.mayInteract(p,pos)||
     !(level.getBlockEntity(pos) instanceof SpeakerEntity s)||s.getLevel()!=level||s.isRemoved()||!s.enabled||!s.equipment().emits()||s.volumePercent<=0||!s.placedOutputId().equals(member.id())||
     ru.custommusic.compat.MovingAudio.worldPosition(level,p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,pos))>64)return null;
   outputs.add(s);
   if("connected".equals(s.mediaState)&&source.pos().equals(s.mediaComputer)&&source.id().equals(s.mediaComputerId)){
    var binding=s.usingBackup?s.backupRoute:s.rememberedRoute;
    if(s.usingPriority){
     // Reprove the first currently eligible rank, not merely the cached endpoint.
     binding=PriorityOrder.first(s.priorities,rank->rank.valid()&&domain.contains(rank.pos())&&level.hasChunkAt(rank.pos())&&level.getBlockEntity(rank.pos()) instanceof MultimediaEndpoint candidate&&
        candidate.isPowered()&&(!(candidate instanceof DisplayEntity d)||d.canSourceSharedAudio())&&rank.matches(level,candidate,rank.author()));
    }
    if(binding!=null&&binding.matches(level,e,binding.author())&&(s.usingPriority||s.usingBackup||s.preferredMedia==null||s.preferredMedia.equals(e.deviceId())))routed.add(s);
   }
  }
  return (!routed.isEmpty()||members.isEmpty())?new Seen(e,epoch,List.copyOf(outputs),Set.copyOf(routed)):null;
 }
 /** Read-only preview; never creates or refreshes a lease. */
 public static Object sourceEpoch(ServerPlayer p,ComputerMenu m,ComputerEntity a,MediaRouteBinding source){
  var seen=inspect(p,m,a,source,List.of());return seen==null?null:seen.epoch;
 }
 public static boolean acceptsSpeaker(ServerPlayer p,ComputerMenu m,ComputerEntity a,MediaRouteBinding source,NamedOutputGroups.Member speaker){
  return speaker!=null&&inspect(p,m,a,source,List.of(speaker))!=null;
 }
 public static boolean acceptsSelection(ServerPlayer p,ComputerMenu m,ComputerEntity a,MediaRouteBinding source,Collection<NamedOutputGroups.Member> speakers){
  return speakers!=null&&!speakers.isEmpty()&&speakers.size()<=MAX_OUTPUTS&&speakers.stream().noneMatch(Objects::isNull)&&inspect(p,m,a,source,List.copyOf(speakers))!=null;
 }
 public static boolean startScoped(ServerPlayer p,ComputerMenu m,ComputerEntity a,MediaRouteBinding source,Collection<NamedOutputGroups.Member> exact){
  return startScoped(p,m,a,source,exact,()->true);
 }
 public static boolean startScoped(ServerPlayer p,ComputerMenu m,ComputerEntity a,MediaRouteBinding source,Collection<NamedOutputGroups.Member> exact,BooleanSupplier validSelection){
  if(!usable(p,m,a)||exact==null||exact.isEmpty()||exact.size()>MAX_OUTPUTS||validSelection==null||!validSelection.getAsBoolean())return false;
  long tick=p.serverLevel().getGameTime();var last=LAST.get(p);if(last!=null&&tick>=last&&tick-last<10)return false;
  for(var member:exact)if(member==null)return false;
  var members=List.copyOf(exact);var seen=inspect(p,m,a,source,members);if(seen==null)return false;
  LAST.put(p,tick);AnnouncementAudienceNetwork.leave(p);stopScoped(p,m);var lease=new Lease(m,a,a.id,a.owner,a.groupPowerEpoch(),source,seen.epoch,members,seen.outputs,validSelection,UUID.randomUUID(),tick);ACTIVE.put(p,lease);
  send(p,new State(m.pos,a.id,m.containerId,lease.token,source.id(),seen.outputs.stream().map(s->new Output(s.getBlockPos(),s.voiceGeneration())).toList(),MAX_TICKS));return true;
 }
 private static void send(ServerPlayer p,State s){if(p.connection!=null&&p.server.getPlayerList().getPlayer(p.getUUID())==p)PacketDistributor.sendToPlayer(p,s);}
 public static void stopScoped(ServerPlayer p,ComputerMenu m){var lease=ACTIVE.get(p);if(lease!=null&&lease.menu==m){
  ACTIVE.remove(p);AnnouncementAudienceNetwork.hostEnded(p);send(p,new State(m.pos,lease.device,m.containerId,lease.token,null,List.of(),0));}}
 public static boolean activeScoped(ServerPlayer p,ComputerMenu m){
  var lease=ACTIVE.get(p);if(lease==null||lease.menu!=m)return false;long elapsed=p.serverLevel().getGameTime()-lease.start;
  var a=lease.anchor;var seen=elapsed>=0&&elapsed<MAX_TICKS&&a.id.equals(lease.device)&&Objects.equals(a.owner,lease.anchorOwner)&&a.groupPowerEpoch()==lease.anchorEpoch&&
   lease.selection.getAsBoolean()?inspect(p,m,a,lease.source,lease.members):null;
  if(seen!=null&&Objects.equals(seen.epoch,lease.sourceEpoch)&&seen.outputs.equals(lease.outputs))return true;
  stopScoped(p,m);return false;
 }
 /** Server-only snapshot for an explicitly shared announcement. Ownerless/borrowed endpoints cannot publish. */
 record AudienceOutput(SpeakerEntity entity,NamedOutputGroups.Member member,UUID generation,boolean routed,
                       BlockPos mediaPos,UUID mediaId,String mediaState,BlockPos audioSource,String audioState,
                       MediaRouteBinding remembered,MediaRouteBinding backup,List<MediaRouteBinding> priorities,boolean usingBackup,boolean usingPriority) {
  AudienceOutput{priorities=List.copyOf(priorities);}
 }
 record AudienceScope(UUID lease,net.minecraft.server.level.ServerLevel level,ComputerMenu menu,ComputerEntity anchor,
                      MediaRouteBinding source,MultimediaEndpoint endpoint,Object epoch,List<AudienceOutput> outputs){
  AudienceScope{outputs=List.copyOf(outputs);}
 }
 record AudienceView(AudienceScope scope,int remaining){}
 static AudienceView audienceView(ServerPlayer host,ComputerMenu menu){
  var l=ACTIVE.get(host);if(l==null||l.menu!=menu||!activeScoped(host,menu)||!host.getUUID().equals(l.anchor.owner)||!host.getUUID().equals(l.source.sourceOwner()))return null;
  var seen=inspect(host,menu,l.anchor,l.source,l.members);if(seen==null||!Objects.equals(seen.epoch,l.sourceEpoch)||!seen.outputs.equals(l.outputs))return null;
  var outputs=new ArrayList<AudienceOutput>();for(int i=0;i<l.members.size();i++){var speaker=seen.outputs.get(i);outputs.add(new AudienceOutput(speaker,l.members.get(i),speaker.voiceGeneration(),seen.routed.contains(speaker),speaker.mediaComputer,speaker.mediaComputerId,speaker.mediaState,speaker.source,speaker.networkState,speaker.rememberedRoute,speaker.backupRoute,speaker.priorities,speaker.usingBackup,speaker.usingPriority));}
  long remaining=MAX_TICKS-(host.serverLevel().getGameTime()-l.start);if(remaining<=0||remaining>MAX_TICKS)return null;
  return new AudienceView(new AudienceScope(l.token,host.serverLevel(),menu,l.anchor,l.source,seen.source,seen.epoch,outputs),(int)remaining);
 }
 static boolean personalActive(ServerPlayer p){var l=ACTIVE.get(p);return l!=null&&activeScoped(p,l.menu);}
 @SubscribeEvent public static void tick(PlayerTickEvent.Post e){if(e.getEntity() instanceof ServerPlayer p){var row=ACTIVE.get(p);if(row!=null)activeScoped(p,row.menu);}}
 @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){ACTIVE.remove(p);AnnouncementAudienceNetwork.hostEnded(p);LAST.remove(p);}}
 @SubscribeEvent public static void stopped(ServerStoppedEvent e){ACTIVE.clear();LAST.clear();}
}
