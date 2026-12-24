package ru.custommusic.network;
import ru.custommusic.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.*;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import java.util.*;

/** Loaded-only wired topology. Edits/chunk events invalidate cached graph; frames never touch this graph. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class MediaNetworks {
 public enum Transport { WIRED, WIRELESS } // Future wireless edges require authenticated endpoint IDs, never names.
 private static final Map<ServerLevel,State> STATES=new IdentityHashMap<>();
 private static final class State {
  final CableGraph<BlockPos> graph=new CableGraph<>(p->{List<BlockPos> n=new ArrayList<>(6);for(var d:Direction.values())n.add(p.relative(d));return n;},256,64);
  final Set<BlockPos> dirty=new HashSet<>();final Map<Long,Set<BlockPos>> chunks=new HashMap<>();final Set<Long> unloaded=new HashSet<>();
 }
 public static CableGraph.Kind kind(BlockState s){if(s.getBlock() instanceof MediaCableBlock)return CableGraph.Kind.CABLE;if(s.getBlock() instanceof ComputerBlock)return CableGraph.Kind.SOURCE;if(s.getBlock() instanceof ProjectorBlock||s.getBlock() instanceof DisplayBlock||s.getBlock() instanceof SpeakerBlock||s.getBlock() instanceof CinemaControllerBlock||s.getBlock() instanceof ServerStorageBlock||s.getBlock() instanceof WebDisplayBlock)return CableGraph.Kind.SPEAKER;return null;}
 // Rack interiors are resolved by the storage group, not counted as hundreds of media endpoints.
 private static CableGraph.Kind nodeKind(ServerLevel l,BlockPos p){var block=l.getBlockState(p);if(block.getBlock() instanceof ServerStorageBlock||block.getBlock() instanceof WebDisplayBlock){boolean port=false;for(var direction:Direction.values()){var next=p.relative(direction);if(l.hasChunkAt(next)&&(l.getBlockState(next).getBlock() instanceof MediaCableBlock||l.getBlockState(next).getBlock() instanceof ComputerBlock)){port=true;break;}}if(!port)return null;}return kind(block);}
 private static State state(ServerLevel l){return STATES.computeIfAbsent(l,k->new State());}
 public static void changed(Level l,BlockPos p){if(l instanceof ServerLevel server){var dirty=state(server).dirty;dirty.add(p.immutable());for(var d:Direction.values()){var n=p.relative(d);if(l.hasChunkAt(n)&&(l.getBlockState(n).getBlock() instanceof ServerStorageBlock||l.getBlockState(n).getBlock() instanceof WebDisplayBlock))dirty.add(n);}}}
 @SubscribeEvent public static void load(ChunkEvent.Load e){if(e.getLevel() instanceof ServerLevel l&&e.getChunk() instanceof LevelChunk chunk)l.getServer().execute(()->{
  State s=state(l);s.unloaded.remove(chunk.getPos().toLong());var sections=chunk.getSections();for(int i=0;i<sections.length;i++)if(sections[i].maybeHas(b->kind(b)!=null)){int base=(chunk.getMinSection()+i)<<4;for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++)if(kind(sections[i].getBlockState(x,y,z))!=null)s.dirty.add(new BlockPos(chunk.getPos().getMinBlockX()+x,base+y,chunk.getPos().getMinBlockZ()+z));}
 });}
 @SubscribeEvent public static void unload(ChunkEvent.Unload e){if(e.getLevel() instanceof ServerLevel l){long key=e.getChunk().getPos().toLong();l.getServer().execute(()->{var s=state(l);var nodes=s.chunks.getOrDefault(key,Set.of());if(!nodes.isEmpty()){s.unloaded.add(key);s.dirty.addAll(nodes);}});}}
 @SubscribeEvent public static void tick(LevelTickEvent.Post e){if(e.getLevel() instanceof ServerLevel l)flush(l);}
 @SubscribeEvent public static void unloadLevel(LevelEvent.Unload e){if(e.getLevel() instanceof ServerLevel l)STATES.remove(l);}
 @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e){STATES.clear();}
 public static void flush(ServerLevel l){var s=state(l);if(s.dirty.isEmpty())return;
  s.graph.limits(AudioNetworkConfig.CABLES.get(),AudioNetworkConfig.DEVICES.get());
  for(var p:List.copyOf(s.dirty)){long key=ChunkPos.asLong(p.getX()>>4,p.getZ()>>4);var kind=s.unloaded.contains(key)||!l.hasChunkAt(p)?null:nodeKind(l,p);s.graph.update(p,kind);if(kind==null){var indexed=s.chunks.get(key);if(indexed!=null){indexed.remove(p);if(indexed.isEmpty())s.chunks.remove(key);}}else s.chunks.computeIfAbsent(key,k->new HashSet<>()).add(p);}s.dirty.clear();
  for(var p:s.graph.allNodes())if(s.graph.kind(p)==CableGraph.Kind.SPEAKER&&l.hasChunkAt(p)){
   var component=s.graph.component(p);var computers=component.nodes().stream().filter(q->s.graph.kind(q)==CableGraph.Kind.SOURCE&&l.hasChunkAt(q)).sorted(Comparator.comparingLong(BlockPos::asLong)).map(l::getBlockEntity).filter(ComputerEntity.class::isInstance).map(ComputerEntity.class::cast).toList();
   var be=l.getBlockEntity(p);ComputerEntity source=null;String status=component.overflow()?"too_large":computers.isEmpty()?"no_source":"connected";
   if(status.equals("connected")){if(be instanceof DisplayEntity d){var permitted=computers.stream().filter(c->c.access.permits(d.owner,c.owner,DeviceAccess.Right.VIEW)).toList();source=d.preferredComputer==null?(permitted.size()==1?permitted.getFirst():null):permitted.stream().filter(c->c.id.equals(d.preferredComputer)).findFirst().orElse(null);if(source==null)status=permitted.isEmpty()?"permission":d.preferredComputer==null?"select_source":"no_source";}else source=computers.getFirst();}
   if(be instanceof DisplayEntity d)d.applyRoute(source,status);else if(be instanceof SpeakerEntity speaker)routeSpeaker(l,s,speaker,component,computers);
  }
  s.unloaded.clear();
 }
 public static void cycle(DisplayEntity display){if(!(display.getLevel() instanceof ServerLevel l))return;flush(l);var s=state(l);var sources=s.graph.component(display.getBlockPos()).nodes().stream().filter(l::hasChunkAt).map(l::getBlockEntity).filter(ComputerEntity.class::isInstance).map(ComputerEntity.class::cast).filter(c->c.access.permits(display.owner,c.owner,DeviceAccess.Right.VIEW)).sorted(Comparator.comparing(c->c.id)).toList();int at=-1;for(int i=0;i<sources.size();i++)if(sources.get(i).id.equals(display.preferredComputer))at=i;display.preferredComputer=sources.isEmpty()?null:sources.get((at+1)%sources.size()).id;changed(l,display.getBlockPos());flush(l);display.sync();}
 private static java.util.List<MultimediaEndpoint> endpoints(ServerLevel l,CableGraph.Component<BlockPos> component){var unique=new java.util.TreeMap<UUID,MultimediaEndpoint>();var result=new ArrayList<MultimediaEndpoint>();for(var p:component.nodes())if(l.hasChunkAt(p)){var be=l.getBlockEntity(p);if(be instanceof ComputerEntity c)result.add(c);else if(be instanceof DisplayEntity d&&d.hasSharedVideo())result.add(d);else if(be instanceof WebDisplayEntity w&&w.valid)unique.put(w.surface,w);}result.addAll(unique.values());result.sort(Comparator.comparing(MultimediaEndpoint::deviceId));return result;}
 private static void routeSpeaker(ServerLevel l,State s,SpeakerEntity speaker,CableGraph.Component<BlockPos> component,java.util.List<ComputerEntity> computers){var all=endpoints(l,component);var movies=all.stream().filter(e->e instanceof DisplayEntity||e instanceof WebDisplayEntity).toList();MultimediaEndpoint selected=component.overflow()?null:speaker.preferredMedia!=null?all.stream().filter(e->e.deviceId().equals(speaker.preferredMedia)).findFirst().orElse(null):movies.size()==1?movies.getFirst():movies.isEmpty()&&computers.size()==1?computers.getFirst():null;BlockPos next=selected==null?null:selected.devicePosition();UUID id=selected==null?null:selected.deviceId();String status=selected==null?(all.size()>1?"select_source":"no_source"):"connected";if(!Objects.equals(speaker.mediaComputer,next)||!Objects.equals(speaker.mediaComputerId,id)||!Objects.equals(speaker.mediaState,status)){speaker.mediaComputer=next;speaker.mediaComputerId=id;speaker.mediaState=status;speaker.sync();}}
 public static void cycleVideo(SpeakerEntity speaker,net.minecraft.world.entity.player.Player player){if(!(speaker.getLevel() instanceof ServerLevel l))return;flush(l);var component=state(l).graph.component(speaker.getBlockPos());var sources=endpoints(l,component).stream().filter(e->e instanceof ComputerEntity c?c.canView(player):e instanceof DisplayEntity d?d.canView(player):e instanceof WebDisplayEntity w&&w.access.permits(player,w.owner,DeviceAccess.Right.VIEW)).toList();int at=-1;for(int i=0;i<sources.size();i++)if(sources.get(i).deviceId().equals(speaker.preferredMedia))at=i;speaker.preferredMedia=sources.isEmpty()?null:sources.get((at+1)%sources.size()).deviceId();speaker.mediaPreferred=true;changed(l,speaker.getBlockPos());flush(l);speaker.sync();}
 public static java.util.List<BlockPos> connected(ServerLevel l,BlockPos pos){flush(l);var component=state(l).graph.component(pos);return component.overflow()?java.util.List.of():java.util.List.copyOf(component.nodes());}
 /** Read-only view of the tick-maintained graph: no state creation, flush, cache traversal or chunk loads.
  * A dirty or unloaded position is unavailable until the normal graph update completes. */
 public static CableGraph.Kind diagnosticKind(ServerLevel l,BlockPos p){
  var s=STATES.get(l);if(s==null||s.dirty.contains(p)||s.unloaded.contains(ChunkPos.asLong(p.getX()>>4,p.getZ()>>4)))return null;
  var indexed=s.graph.kind(p);
  if(indexed==null||!l.hasChunkAt(p))return null;
  return indexed==nodeKind(l,p)?indexed:null;
 }
 /** A complete, small, loaded component suitable for an explicit switch. Unlike connected(),
  * does not flush, create graph state, warm caches or infer the absence of a dirty cable.
  * Never send this internal, unfiltered set to a client. Empty means not confidently known. */
 public static Set<BlockPos> switchingDomain(ServerLevel l,BlockPos origin){
  var s=STATES.get(l);if(s==null||diagnosticKind(l,origin)!=CableGraph.Kind.SOURCE)return Set.of();
  var seen=new LinkedHashSet<BlockPos>();var queue=new ArrayDeque<BlockPos>();
  seen.add(origin);queue.add(origin);int cables=0,devices=0;
  while(!queue.isEmpty()){
   var p=queue.remove();var at=diagnosticKind(l,p);if(at==null)return Set.of();
   if(at==CableGraph.Kind.CABLE)cables++;else devices++;
   if(cables>AudioNetworkConfig.CABLES.get()||devices>AudioNetworkConfig.DEVICES.get())return Set.of();
   for(var direction:Direction.values()){
    var n=p.relative(direction);if(seen.contains(n))continue;
    var indexed=s.graph.kind(n);
    var live=l.hasChunkAt(n)&&!s.unloaded.contains(ChunkPos.asLong(n.getX()>>4,n.getZ()>>4))?nodeKind(l,n):null;
    if(!linkedForSwitch(at,indexed)&&!linkedForSwitch(at,live))continue;
    if(live==null||indexed!=live||s.dirty.contains(n))return Set.of();
    if(seen.size()>=MediaTopologyQuery.MAX_NODES)return Set.of();
    seen.add(n);queue.add(n);
   }
  }
  return Set.copyOf(seen);
 }
 private static boolean linkedForSwitch(CableGraph.Kind a,CableGraph.Kind b){
  return b!=null&&(a==CableGraph.Kind.CABLE||b==CableGraph.Kind.CABLE||a==CableGraph.Kind.RELAY||b==CableGraph.Kind.RELAY);
 }
 public static long traversals(ServerLevel l){return state(l).graph.traversals();}
}
