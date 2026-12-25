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
 private static final Map<ServerLevel,State> STATES=new IdentityHashMap<>();
 private static final class State {
  final CableGraph<BlockPos> graph=new CableGraph<>(p->{List<BlockPos> n=new ArrayList<>(6);for(var d:Direction.values())n.add(p.relative(d));return n;},256,64);
  final Set<BlockPos> dirty=new HashSet<>();final Map<Long,Set<BlockPos>> chunks=new HashMap<>();final Set<Long> unloaded=new HashSet<>();
  final NavigableMap<Long,LinkedHashSet<BlockPos>> recheck=new TreeMap<>();
  final Map<BlockPos,Long> dueByPosition=new HashMap<>();
  final LinkedHashSet<BlockPos> eligibilityDirty=new LinkedHashSet<>();
  void schedule(BlockPos p,long at){
   Long before=dueByPosition.get(p);if(before!=null&&before==at)return;
   if(before!=null){var positions=recheck.get(before);if(positions!=null){positions.remove(p);if(positions.isEmpty())recheck.remove(before);}dueByPosition.remove(p);}
   if(at>=0){var pos=p.immutable();dueByPosition.put(pos,at);recheck.computeIfAbsent(at,k->new LinkedHashSet<>()).add(pos);}
  }
  List<BlockPos> due(long now){
   var result=new ArrayList<BlockPos>();
   while(result.size()<128&&!recheck.isEmpty()&&recheck.firstKey()<=now){
    var first=recheck.firstEntry();var it=first.getValue().iterator();var p=it.next();it.remove();dueByPosition.remove(p);result.add(p);
    if(first.getValue().isEmpty())recheck.pollFirstEntry();
   }
   return result;
  }
 }
 public static CableGraph.Kind kind(BlockState s){if(s.getBlock() instanceof MediaCableBlock)return CableGraph.Kind.CABLE;if(s.is(CustomMusic.COMPUTER.get()))return CableGraph.Kind.SOURCE;if(s.getBlock() instanceof SpeakerBlock)return AudioEquipment.of(s).retired()?null:CableGraph.Kind.SPEAKER;if(s.getBlock() instanceof ProjectorBlock||s.getBlock() instanceof DisplayBlock||s.getBlock() instanceof CinemaControllerBlock||s.getBlock() instanceof ServerStorageBlock||s.getBlock() instanceof WebDisplayBlock)return CableGraph.Kind.SPEAKER;return null;}
 // Rack interiors are resolved by the storage group, not counted as hundreds of media endpoints.
 private static long chunkKey(BlockPos p){return ChunkPos.asLong(p.getX()>>4,p.getZ()>>4);}
 private static boolean available(ServerLevel l,State s,BlockPos p){return !s.unloaded.contains(chunkKey(p))&&l.hasChunkAt(p);}
 private static boolean port(BlockState block){return block.getBlock() instanceof ServerStorageBlock||block.getBlock() instanceof WebDisplayBlock;}
 private static CableGraph.Kind nodeKind(ServerLevel l,State s,BlockPos p){
  var block=l.getBlockState(p);
  if(port(block)){
   for(var direction:Direction.values()){
    var next=p.relative(direction);
    if(available(l,s,next)&&(l.getBlockState(next).getBlock() instanceof MediaCableBlock||l.getBlockState(next).is(CustomMusic.COMPUTER.get())))return CableGraph.Kind.SPEAKER;
   }
   return null;
  }
  return kind(block);
 }
 private static State state(ServerLevel l){return STATES.computeIfAbsent(l,k->new State());}
 // Port eligibility depends on the adjacent cable/computer, not only its own block state.
 private static void markChanged(ServerLevel l,State s,BlockPos pos){
  s.dirty.add(pos.immutable());
  for(var d:Direction.values()){
   var next=pos.relative(d);
   if(available(l,s,next)&&port(l.getBlockState(next)))s.dirty.add(next);
  }
 }
 public static void changed(Level l,BlockPos p){if(l instanceof ServerLevel server)markChanged(server,state(server),p);}
 /** Power/access/shared-video availability is not a physical cable edit. Recheck
  * only affected indexed components; read-only topology remains valid. */
 public static void eligibilityChanged(Level level,BlockPos source){
  if(level instanceof ServerLevel l)state(l).eligibilityDirty.add(source.immutable());
 }
 private static void chunkLoaded(ServerLevel l,LevelChunk chunk){
  var s=state(l);long key=chunk.getPos().toLong();s.unloaded.remove(key);
  // A replacement chunk can contain fewer nodes than its previous incarnation.
  for(var pos:s.chunks.getOrDefault(key,Set.of()))markChanged(l,s,pos);
  var sections=chunk.getSections();
  for(int i=0;i<sections.length;i++)if(sections[i].maybeHas(b->kind(b)!=null)){
   int base=(chunk.getMinSection()+i)<<4;
   for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++){
    var k=kind(sections[i].getBlockState(x,y,z));if(k==null)continue;
    var pos=new BlockPos(chunk.getPos().getMinBlockX()+x,base+y,chunk.getPos().getMinBlockZ()+z);
    if(k==CableGraph.Kind.CABLE||k==CableGraph.Kind.SOURCE)markChanged(l,s,pos);
    else s.dirty.add(pos);
   }
  }
 }
 private static void chunkUnloaded(ServerLevel l,long key){
  var s=state(l);s.unloaded.add(key);
  // Even before the chunk has physically disappeared, never use it to keep a neighbouring port alive.
  for(var pos:s.chunks.getOrDefault(key,Set.of()))markChanged(l,s,pos);
 }
 @SubscribeEvent public static void load(ChunkEvent.Load e){if(e.getLevel() instanceof ServerLevel l&&e.getChunk() instanceof LevelChunk chunk)l.getServer().execute(()->chunkLoaded(l,chunk));}
 @SubscribeEvent public static void unload(ChunkEvent.Unload e){if(e.getLevel() instanceof ServerLevel l){long key=e.getChunk().getPos().toLong();l.getServer().execute(()->chunkUnloaded(l,key));}}
 /** Native GameTests exercise the same index callbacks without evicting another test's chunk. */
 public static void reindexForTest(ServerLevel l,LevelChunk chunk,boolean loaded){if(loaded)chunkLoaded(l,chunk);else chunkUnloaded(l,chunk.getPos().toLong());flush(l);}
 @SubscribeEvent public static void tick(LevelTickEvent.Post e){if(e.getLevel() instanceof ServerLevel l)flush(l);}
 @SubscribeEvent public static void unloadLevel(LevelEvent.Unload e){if(e.getLevel() instanceof ServerLevel l)STATES.remove(l);}
 @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e){STATES.clear();}
 public static void flush(ServerLevel l){var s=state(l);var due=s.due(l.getGameTime());
  var verified=new IdentityHashMap<CableGraph.Component<BlockPos>,Boolean>();
  if(s.dirty.isEmpty()){
   var local=new LinkedHashSet<BlockPos>(due);var components=Collections.newSetFromMap(new IdentityHashMap<CableGraph.Component<BlockPos>,Boolean>());int budget=128;
   var pending=s.eligibilityDirty.iterator();
   while(budget-->0&&pending.hasNext()){
    var pos=pending.next();pending.remove();
    if(s.graph.kind(pos)!=null){
     var component=s.graph.component(pos);
     if(!component.overflow()&&components.add(component))for(var q:component.nodes())if(s.graph.kind(q)==CableGraph.Kind.SPEAKER)local.add(q);
    }
   }
   for(var p:local)reconcile(l,s,p,verified);s.unloaded.clear();return;
  }
  s.eligibilityDirty.clear(); // The ordinary topology update below reconciles every indexed output.
  s.graph.limits(AudioNetworkConfig.CABLES.get(),AudioNetworkConfig.DEVICES.get());
  for(var p:List.copyOf(s.dirty)){long key=ChunkPos.asLong(p.getX()>>4,p.getZ()>>4);var kind=available(l,s,p)?nodeKind(l,s,p):null;if(kind==CableGraph.Kind.CABLE)MediaCableBlock.removeRetiredArms(l,p);s.graph.update(p,kind);if(kind==null){var indexed=s.chunks.get(key);if(indexed!=null){indexed.remove(p);if(indexed.isEmpty())s.chunks.remove(key);}}else s.chunks.computeIfAbsent(key,k->new HashSet<>()).add(p);}s.dirty.clear();
  for(var p:s.graph.allNodes())if(s.graph.kind(p)==CableGraph.Kind.SPEAKER&&l.hasChunkAt(p))reconcile(l,s,p,verified);
  s.unloaded.clear();
 }
 private static void reconcile(ServerLevel l,State s,BlockPos p,IdentityHashMap<CableGraph.Component<BlockPos>,Boolean> verified){
  var be=present(l,p);
  if(s.graph.kind(p)!=CableGraph.Kind.SPEAKER||!(be instanceof DisplayEntity||be instanceof SpeakerEntity)){s.schedule(p,-1);return;}
  var component=s.graph.component(p);
  if(!component.overflow()&&!verified.computeIfAbsent(component,c->currentComponent(l,c))){
   s.schedule(p,-1);
   if(be instanceof DisplayEntity d){d.fallback.clear();applyDisplayRoute(d,null,"pending",false);}
   else if(be instanceof SpeakerEntity speaker){speaker.usingPriority=false;speaker.fallback.clear();applySpeakerRoute(speaker,null,"pending",false);}
   return;
  }
  if(be instanceof DisplayEntity d)routeDisplay(l,s,d,component);
  else if(be instanceof SpeakerEntity speaker)routeSpeaker(l,s,speaker,component);
 }
 private static boolean currentComponent(ServerLevel l,CableGraph.Component<BlockPos> component){
  int cables=0,devices=0;
  for(var pos:component.nodes()){
   var kind=diagnosticKind(l,pos);if(kind==null)return false;
   if(kind==CableGraph.Kind.CABLE)cables++;else devices++;
   if(cables>AudioNetworkConfig.CABLES.get()||devices>AudioNetworkConfig.DEVICES.get())return false;
  }
  return !component.overflow();
 }
 private static net.minecraft.world.level.block.entity.BlockEntity present(ServerLevel l,BlockPos p){
  if(!l.hasChunkAt(p))return null;var e=l.getBlockEntity(p);return e!=null&&!e.isRemoved()&&e.getLevel()==l&&e.getBlockPos().equals(p)?e:null;
 }
 private static WebDisplayEntity canonical(ServerLevel l,WebDisplayEntity port){
  if(!port.valid||port.anchor==null||!(present(l,port.anchor) instanceof WebDisplayEntity w)||!w.controller()
    ||!w.surface.equals(port.surface)||!Objects.equals(w.owner,port.owner)||w.width!=port.width||w.height!=port.height)return null;
  var facing=w.getBlockState().getValue(WebDisplayBlock.FACING);if(port.getBlockState().getValue(WebDisplayBlock.FACING)!=facing)return null;
  var right=facing.getCounterClockWise();var delta=port.getBlockPos().subtract(w.anchor);
  int x=delta.getX()*right.getStepX()+delta.getZ()*right.getStepZ();
  if(x<0||x>=w.width||delta.getY()<0||delta.getY()>=w.height||delta.getX()!=right.getStepX()*x||delta.getZ()!=right.getStepZ()*x)return null;
  return w;
 }
 /** Canonical exact sources; duplicated IDs representing distinct live objects are not routable. */
 private static List<MultimediaEndpoint> endpoints(ServerLevel l,CableGraph.Component<BlockPos> component){
  if(component.overflow())return List.of();
  var unique=new TreeMap<UUID,MultimediaEndpoint>();var ambiguous=new HashSet<UUID>();
  for(var p:component.nodes()){
   var be=present(l,p);MultimediaEndpoint e=be instanceof ComputerEntity c?c:
     be instanceof DisplayEntity d&&d.canSourceSharedAudio()?d:be instanceof WebDisplayEntity w?canonical(l,w):null;
   if(e==null||e.deviceId()==null)continue;
   var previous=unique.putIfAbsent(e.deviceId(),e);if(previous!=null&&previous!=e)ambiguous.add(e.deviceId());
  }
  ambiguous.forEach(unique::remove);return List.copyOf(unique.values());
 }
 private static List<ComputerEntity> computers(ServerLevel l,CableGraph.Component<BlockPos> component){
  // A display accepts computers, including an existing powered-off but physically bound source.
  if(component.overflow())return List.of();var ids=new TreeMap<UUID,ComputerEntity>();var ambiguous=new HashSet<UUID>();
  for(var p:component.nodes())if(present(l,p) instanceof ComputerEntity c&&c.id!=null){var prior=ids.putIfAbsent(c.id,c);if(prior!=null&&prior!=c)ambiguous.add(c.id);}
  ambiguous.forEach(ids::remove);return List.copyOf(ids.values());
 }
 private static MediaRouteBinding reconcilePreference(MediaRouteBinding binding,UUID explicitId){
  if(binding==null||!binding.valid())return binding;
  if(explicitId!=null&&!explicitId.equals(binding.id())||explicitId==null&&binding.explicit())return null;
  return binding;
 }
 private static <T extends MultimediaEndpoint>T choose(ServerLevel l,List<T> options,MediaRouteBinding binding,UUID preferred,UUID user){
  if(binding!=null)return options.stream().filter(e->binding.matches(l,e,user)).findFirst().orElse(null);
  if(preferred!=null)return options.stream().filter(e->preferred.equals(e.deviceId())).findFirst().orElse(null);
  return options.size()==1?options.getFirst():null;
 }
 private static boolean usablePair(MediaRouteBinding primary,MediaRouteBinding backup){
  return primary!=null&&primary.valid()&&backup!=null&&backup.valid()&&!primary.id().equals(backup.id());
 }
 private static <T extends MultimediaEndpoint>T backup(ServerLevel l,List<T> options,MediaRouteBinding binding,UUID author){
  return options.stream().filter(e->binding.matches(l,e,author)).findFirst().orElse(null);
 }
 private static <T extends MultimediaEndpoint>T fallback(ServerLevel l,State state,BlockPos receiver,MediaFallbackState machine,
          UUID active,MediaRouteBinding primaryBinding,MediaRouteBinding backupBinding,T primary,T backup){
  if(!usablePair(primaryBinding,backupBinding)){machine.clear();state.schedule(receiver,-1);return primary;}
  var decision=machine.evaluate(l.getGameTime(),active,primaryBinding.id(),backupBinding.id(),
      primary!=null&&primary.isPowered(),backup!=null&&backup.isPowered());
  state.schedule(receiver,decision.recheckAt());
  return decision.selected()==null?null:primary!=null&&decision.selected().equals(primary.deviceId())?primary:
         backup!=null&&decision.selected().equals(backup.deviceId())?backup:null;
 }
 private static <T extends MultimediaEndpoint>T ranked(ServerLevel level,List<T> options,List<MediaRouteBinding> ranks,java.util.function.Predicate<T> additionallyAllowed){
  var selected=PriorityOrder.first(ranks,r->r.valid()&&options.stream().anyMatch(e->e.isPowered()&&additionallyAllowed.test(e)&&r.matches(level,e,r.author())));
  return selected==null?null:options.stream().filter(e->e.isPowered()&&additionallyAllowed.test(e)&&selected.matches(level,e,selected.author())).findFirst().orElse(null);
 }
 private static void routeDisplay(ServerLevel l,State state,DisplayEntity d,CableGraph.Component<BlockPos> component){
  var binding=reconcilePreference(d.rememberedRoute,d.preferredComputer);
  var all=computers(l,component);var permitted=all.stream().filter(c->c.access.permits(d.owner,c.owner,DeviceAccess.Right.VIEW)).toList();
  if(!d.priorities.isEmpty()&&d.preferredComputer==null&&d.backupRoute==null){
   var chosen=ranked(l,all,d.priorities,e->e.access.permits(d.owner,e.owner,DeviceAccess.Right.VIEW));d.fallback.clear();state.schedule(d.getBlockPos(),-1);
   applyDisplayRoute(d,chosen,chosen!=null?"connected":component.overflow()?"too_large":"no_source",false);return;
  }
  ComputerEntity primary=component.overflow()?null:choose(l,permitted,binding,d.preferredComputer,d.owner);
  if(primary!=null)binding=MediaRouteBinding.of(l,primary,d.owner,d.preferredComputer!=null);
  if(!Objects.equals(d.rememberedRoute,binding)){d.rememberedRoute=binding;d.setChanged();}
  ComputerEntity alternate=usablePair(binding,d.backupRoute)?backup(l,permitted,d.backupRoute,d.owner):null;
  ComputerEntity chosen=fallback(l,state,d.getBlockPos(),d.fallback,d.usingBackup?d.computerId:null,binding,d.backupRoute,primary,alternate);
  String status=chosen!=null?"connected":component.overflow()?"too_large":!all.isEmpty()&&permitted.isEmpty()?"permission":
    binding!=null||d.preferredComputer!=null||permitted.isEmpty()?"no_source":"select_source";
  applyDisplayRoute(d,chosen,status,chosen!=null&&chosen==alternate);
 }
 private static void applyDisplayRoute(DisplayEntity d,ComputerEntity chosen,String status,boolean backup){
  boolean changed=d.usingBackup!=backup;d.usingBackup=backup;d.applyRoute(chosen,status);if(changed)d.sync();
 }
 public static void selectDisplay(DisplayEntity display,ComputerEntity source){
  if(!(display.getLevel() instanceof ServerLevel l)||source.getLevel()!=l||source.isRemoved()||!source.access.permits(display.owner,source.owner,DeviceAccess.Right.VIEW))return;
  var binding=MediaRouteBinding.of(l,source,display.owner,true);
  if(source.id.equals(display.preferredComputer)&&binding.equals(display.rememberedRoute)&&source.id.equals(display.computerId)&&source.getBlockPos().equals(display.computer))return;
  display.preferredComputer=source.id;display.rememberedRoute=binding;display.usingBackup=false;display.fallback.clear();changed(l,display.getBlockPos());flush(l);display.sync();
 }
 public static void cycle(DisplayEntity display){
  if(!(display.getLevel() instanceof ServerLevel l))return;flush(l);
  var sources=computers(l,state(l).graph.component(display.getBlockPos())).stream().filter(c->c.access.permits(display.owner,c.owner,DeviceAccess.Right.VIEW)&&!sameBackup(display.backupRoute,c)).toList();
  if(sources.isEmpty())return;
  int at=-1;for(int i=0;i<sources.size();i++)if(sources.get(i).id.equals(display.preferredComputer))at=i;
  selectDisplay(display,sources.get((at+1)%sources.size()));
 }
 private static void routeSpeaker(ServerLevel l,State state,SpeakerEntity speaker,CableGraph.Component<BlockPos> component){
  var binding=reconcilePreference(speaker.rememberedRoute,speaker.preferredMedia);
  UUID author=binding==null?null:binding.author();
  var all=endpoints(l,component);var permitted=all.stream().filter(e->MediaRouteBinding.permits(e,author)).toList();
  boolean priorRank=speaker.usingPriority;speaker.usingPriority=false;
  if(!speaker.priorities.isEmpty()&&!speaker.mediaPreferred&&speaker.preferredMedia==null&&speaker.backupRoute==null){
   var chosen=ranked(l,all,speaker.priorities,e->true);speaker.usingPriority=chosen!=null;speaker.fallback.clear();state.schedule(speaker.getBlockPos(),-1);
   applySpeakerRoute(speaker,chosen,chosen!=null?"connected":component.overflow()?"too_large":"no_source",false);if(priorRank!=speaker.usingPriority)speaker.sync();return;
  }
  if(priorRank)speaker.sync();
  var movies=permitted.stream().filter(e->e instanceof DisplayEntity||e instanceof WebDisplayEntity).toList();
  MultimediaEndpoint selected=null;
  if(!component.overflow()&&(!speaker.mediaPreferred||speaker.preferredMedia!=null)){
   if(binding!=null||speaker.preferredMedia!=null)selected=choose(l,permitted,binding,speaker.preferredMedia,author);
   else if(movies.size()==1)selected=movies.getFirst();
   else if(movies.isEmpty())selected=choose(l,permitted,null,null,author);
  }
  if(selected!=null)binding=MediaRouteBinding.of(l,selected,author,speaker.preferredMedia!=null);
  boolean rememberedChanged=!Objects.equals(speaker.rememberedRoute,binding);
  speaker.rememberedRoute=binding;if(rememberedChanged)speaker.setChanged();
  MultimediaEndpoint alternate=usablePair(binding,speaker.backupRoute)?backup(l,all,speaker.backupRoute,speaker.backupRoute.author()):null;
  selected=fallback(l,state,speaker.getBlockPos(),speaker.fallback,speaker.usingBackup?speaker.mediaComputerId:null,binding,speaker.backupRoute,selected,alternate);
  // Shared cinema PCM originates at the projector, not at its computer. Keep the
  // exact automatic computer binding for cable repair and switch only the active
  // output while a single permitted projector of THAT computer plays. Never
  // replace a manual selection, priority list, backup or missing source.
  if(selected instanceof ComputerEntity pc&&binding!=null&&!binding.explicit()&&!speaker.mediaPreferred
      &&speaker.preferredMedia==null&&speaker.priorities.isEmpty()&&speaker.backupRoute==null){
   ProjectorEntity movie=null;
   for(var e:permitted)if(e instanceof ProjectorEntity p&&p.playingFor(pc)){
    if(movie!=null){movie=null;break;}movie=p;
   }
   if(movie!=null)selected=movie;
  }
  String status=selected!=null?"connected":component.overflow()?"too_large":binding!=null||speaker.preferredMedia!=null||speaker.mediaPreferred?"no_source":all.size()>1?"select_source":"no_source";
  applySpeakerRoute(speaker,selected,status,selected!=null&&selected==alternate);
 }
 private static void applySpeakerRoute(SpeakerEntity speaker,MultimediaEndpoint selected,String status,boolean backup){
  BlockPos next=selected==null?null:selected.devicePosition();UUID id=selected==null?null:selected.deviceId();
  if(!Objects.equals(speaker.mediaComputer,next)||!Objects.equals(speaker.mediaComputerId,id)||!Objects.equals(speaker.mediaState,status)||speaker.usingBackup!=backup){
   speaker.usingBackup=backup;speaker.mediaComputer=next;speaker.mediaComputerId=id;speaker.mediaState=status;speaker.sync();
  }
 }
 public static void selectSpeaker(SpeakerEntity speaker,MultimediaEndpoint source,UUID actor){configureSpeaker(speaker,source,actor,true);}
 public static void configureSpeaker(SpeakerEntity speaker,MultimediaEndpoint source,UUID actor,boolean reconcileNow){
  if(!(speaker.getLevel() instanceof ServerLevel l)||!(source instanceof net.minecraft.world.level.block.entity.BlockEntity block)||block.getLevel()!=l
      ||block.isRemoved()||source instanceof DisplayEntity d&&d.isCinemaMirror()||!speaker.equipment().emits()||!MediaRouteBinding.permits(source,actor))return;
  var binding=MediaRouteBinding.of(l,source,actor,true);
  if(source.deviceId().equals(speaker.preferredMedia)&&speaker.mediaPreferred&&binding.equals(speaker.rememberedRoute)
      &&source.deviceId().equals(speaker.mediaComputerId)&&source.devicePosition().equals(speaker.mediaComputer))return;
  speaker.preferredMedia=source.deviceId();speaker.mediaPreferred=true;speaker.rememberedRoute=binding;speaker.usingBackup=false;speaker.fallback.clear();changed(l,speaker.getBlockPos());if(reconcileNow)flush(l);speaker.sync();
 }
 public static void cycleVideo(SpeakerEntity speaker,net.minecraft.world.entity.player.Player player){
  if(!(speaker.getLevel() instanceof ServerLevel l)||!speaker.equipment().emits())return;flush(l);
  var sources=endpoints(l,state(l).graph.component(speaker.getBlockPos())).stream().filter(e->MediaRouteBinding.permits(e,player.getUUID())&&!sameBackup(speaker.backupRoute,e)).toList();
  if(sources.isEmpty())return;
  int at=-1;for(int i=0;i<sources.size();i++)if(sources.get(i).deviceId().equals(speaker.preferredMedia))at=i;
  selectSpeaker(speaker,sources.get((at+1)%sources.size()),player.getUUID());
 }
 private static boolean sameBackup(MediaRouteBinding backup,MultimediaEndpoint source){return backup!=null&&backup.valid()&&backup.id().equals(source.deviceId());}
 /** Only called after the authoritative virtual-switch protocol selects a current receiver+source.
  * Independently check exact current component and mode; no primary preference is altered. */
 public static boolean configureBackup(net.minecraft.world.level.block.entity.BlockEntity target,MultimediaEndpoint source,UUID actor){
  if(!(target.getLevel() instanceof ServerLevel l)||target.isRemoved()||present(l,target.getBlockPos())!=target)return false;
  if(source!=null&&(!(source instanceof net.minecraft.world.level.block.entity.BlockEntity block)||block.getLevel()!=l||block.isRemoved()||!source.isPowered()))return false;
  var state=STATES.get(l);if(state==null||state.graph.kind(target.getBlockPos())!=CableGraph.Kind.SPEAKER)return false;
  var component=state.graph.component(target.getBlockPos());if(!currentComponent(l,component))return false;
  if(target instanceof DisplayEntity d){
   if(source==null){d.backupRoute=null;d.fallback.clear();}
   else if(source instanceof ComputerEntity pc&&d.rememberedRoute!=null&&d.rememberedRoute.valid()
       &&d.rememberedRoute.dimension().equals(l.dimension().location().toString())&&Objects.equals(d.rememberedRoute.author(),d.owner)&&!d.rememberedRoute.id().equals(pc.id)
       &&pc.access.permits(d.owner,pc.owner,DeviceAccess.Right.VIEW)&&pc.access.permits(actor,pc.owner,DeviceAccess.Right.VIEW)
       &&computers(l,component).contains(pc)){
    d.backupRoute=MediaRouteBinding.of(l,pc,d.owner,true);d.fallback.clear();
   }else return false;
   reconcile(l,state,d.getBlockPos(),new IdentityHashMap<>());d.sync();return true;
  }
  if(target instanceof SpeakerEntity speaker&&speaker.equipment().emits()){
   if(source==null){speaker.backupRoute=null;speaker.fallback.clear();}
   else if(speaker.rememberedRoute!=null&&speaker.rememberedRoute.valid()&&speaker.rememberedRoute.dimension().equals(l.dimension().location().toString())&&!speaker.rememberedRoute.id().equals(source.deviceId())
       &&MediaRouteBinding.permits(source,actor)&&endpoints(l,component).contains(source)){
    speaker.backupRoute=MediaRouteBinding.of(l,source,actor,true);speaker.fallback.clear();
   }else return false;
   reconcile(l,state,speaker.getBlockPos(),new IdentityHashMap<>());speaker.sync();return true;
  }
  return false;
 }
 public static java.util.List<BlockPos> connected(ServerLevel l,BlockPos pos){flush(l);var component=state(l).graph.component(pos);return component.overflow()?java.util.List.of():java.util.List.copyOf(component.nodes());}
 /** Read-only view of the tick-maintained graph: no state creation, flush, cache traversal or chunk loads.
  * A dirty or unloaded position is unavailable until the normal graph update completes. */
 public static CableGraph.Kind diagnosticKind(ServerLevel l,BlockPos p){
  var s=STATES.get(l);if(s==null||s.dirty.contains(p)||s.unloaded.contains(ChunkPos.asLong(p.getX()>>4,p.getZ()>>4)))return null;
  var indexed=s.graph.kind(p);
  if(indexed==null||!l.hasChunkAt(p))return null;
  return indexed==nodeKind(l,s,p)?indexed:null;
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
    var live=available(l,s,n)?nodeKind(l,s,n):null;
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
