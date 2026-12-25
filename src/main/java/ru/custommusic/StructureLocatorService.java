package ru.custommusic;
import java.util.*;
import net.minecraft.core.*;import net.minecraft.core.registries.Registries;import net.minecraft.nbt.CompoundTag;import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;import net.minecraft.server.MinecraftServer;import net.minecraft.server.level.*;import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.*;import net.minecraft.world.level.dimension.DimensionType;import net.minecraft.world.level.levelgen.structure.Structure;
import net.neoforged.bus.api.SubscribeEvent;import net.neoforged.fml.common.EventBusSubscriber;import net.neoforged.neoforge.event.tick.*;import net.neoforged.neoforge.event.entity.player.PlayerEvent;import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import static ru.custommusic.StructureLocatorNetwork.*;
/** Server-only search of actual generated starts in chunks which are ALREADY loaded. No generation, tickets, seed predictions, file search, player/entity scans or client-provided coordinates. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class StructureLocatorService{
 private StructureLocatorService(){}
 private static final String WAYPOINT="CustomMusicStructureWaypoint";
 private static final List<String> VANILLA=List.of("minecraft:overworld","minecraft:the_nether","minecraft:the_end");
 private record Task(ServerPlayer player,StructureLocatorMenu menu,ServerLevel level,Structure structure,String key,long seq,LocatorScan scan){}
 private static final Map<MinecraftServer,ArrayDeque<Task>> JOBS=new IdentityHashMap<>();
 private static final Map<ServerPlayer,Integer> LAST_SCAN=new WeakHashMap<>(),LAST_BROWSE=new WeakHashMap<>();
 private static final Map<ServerLevel,List<String>> CATALOGUE=new WeakHashMap<>();
 public static Component dimName(String key){
  int i=VANILLA.indexOf(key);if(i>=0)return Component.translatable("locator.custommusic.dim"+i);
  var id=ResourceLocation.tryParse(key);return id==null?Component.literal(key):Component.translatableWithFallback("dimension."+id.getNamespace()+"."+id.getPath().replace('/','.'),key);
 }
 private static List<String> dimensions(MinecraftServer server){
  return server.levelKeys().stream().map(k->k.location().toString()).filter(k->k.length()<=255)
    .sorted(Comparator.comparingInt((String k)->{int i=VANILLA.indexOf(k);return i<0?3:i;}).thenComparing(k->k)).toList();
 }
 private static List<String> structures(ServerLevel l){
  var registry=l.registryAccess().registryOrThrow(Registries.STRUCTURE);
  return CATALOGUE.computeIfAbsent(l,world->{var biomes=world.getChunkSource().getGenerator().getBiomeSource().possibleBiomes();
   return registry.entrySet().stream().filter(e->biomes.isEmpty()||e.getValue().biomes().stream().anyMatch(biomes::contains)).map(e->e.getKey().location().toString()).filter(k->k.length()<=255).sorted().toList();});
 }
 private static int pages(int n,int width){return Math.max(1,(n+width-1)/width);}
 private static List<String> slice(List<String> list,int page,int width){int from=page*width;return List.copyOf(list.subList(from,Math.min(list.size(),from+width)));}
 private static ServerLevel level(MinecraftServer s,String id){var key=ResourceLocation.tryParse(id);return key==null?null:s.getLevel(ResourceKey.create(Registries.DIMENSION,key));}
 private static boolean ownsWaypoint(ServerPlayer p,UUID device){var t=p.getPersistentData().getCompound(WAYPOINT);return device!=null&&t.hasUUID("Device")&&device.equals(t.getUUID("Device"));}
 private static void forget(ServerPlayer p,UUID device){if(ownsWaypoint(p,device))p.getPersistentData().remove(WAYPOINT);}
 private static Target remembered(ServerPlayer p,UUID device){if(!ownsWaypoint(p,device))return null;var t=p.getPersistentData().getCompound(WAYPOINT);
  if(!t.hasUUID("Device")||!device.equals(t.getUUID("Device"))||!t.contains("Position",net.minecraft.nbt.Tag.TAG_LONG))return null;
  try{var target=new Target(t.getString("Dimension"),t.getString("Structure"),BlockPos.of(t.getLong("Position")));
   var world=level(p.server,target.dim());if(world==null||world.registryAccess().registryOrThrow(Registries.STRUCTURE).getOptional(ResourceLocation.parse(target.structure())).isEmpty()||!world.getWorldBorder().isWithinBounds(target.pos()))return null;
   return target;
  }catch(IllegalArgumentException ex){return null;}}
 private static void remember(ServerPlayer p,UUID device,Target t){var data=new CompoundTag();data.putUUID("Device",device);data.putString("Dimension",t.dim());data.putString("Structure",t.structure());data.putLong("Position",t.pos().asLong());p.getPersistentData().put(WAYPOINT,data);}
 private static Reply page(ServerPlayer p,StructureLocatorMenu m,Status status){
  var dims=dimensions(p.server);if(dims.isEmpty())return null;
  if(!dims.contains(m.selectedDim))m.selectedDim=p.serverLevel().dimension().location().toString();
  var target=level(p.server,m.selectedDim);if(target==null)return null;
  List<String> all=structures(target).stream().filter(k->m.filter.isEmpty()||k.contains(m.filter)).toList();
  // Mod generators can explicitly place registry structures outside their declared biome set.
  // An exact namespaced ID remains selectable; it still cannot return ungenerated predictions.
  var exact=ResourceLocation.tryParse(m.filter);if(m.filter.contains(":")&&exact!=null&&!all.contains(m.filter)&&target.registryAccess().registryOrThrow(Registries.STRUCTURE).getOptional(exact).isPresent())all=List.of(m.filter);
  int dimsCount=pages(dims.size(),DIM_PAGE),count=pages(all.size(),ROWS);m.dimPage=Math.clamp(m.dimPage,0,dimsCount-1);m.page=Math.clamp(m.page,0,count-1);
  m.offered=slice(all,m.page,ROWS);m.offeredDim=m.selectedDim;
  return new Reply(m.containerId,m.token,m.sequence,status,m.selectedDim,slice(dims,m.dimPage,DIM_PAGE),m.dimPage,dimsCount,m.offered,m.page,count,remembered(p,m.device));
 }
 private static boolean valid(ServerPlayer p,StructureLocatorMenu m){return !p.isFakePlayer()&&!p.hasDisconnected()&&p.containerMenu==m&&m.stillValid(p);}
 public static Reply handle(ServerPlayer p,Request r){
  if(!(p.containerMenu instanceof StructureLocatorMenu m)||!valid(p,m)||m.containerId!=r.menu()||!m.token.equals(r.token())||r.seq()<=m.sequence)return null;
  int tick=p.server.getTickCount();var queue=JOBS.computeIfAbsent(p.server,k->new ArrayDeque<>());
  if(r.op()==Op.BROWSE){
   var prior=LAST_BROWSE.get(p);if(prior!=null&&tick>=prior&&tick-prior<3)return null;LAST_BROWSE.put(p,tick);
   var dim=r.dim().isEmpty()?p.serverLevel():level(p.server,r.dim());if(dim==null)return null;
   queue.removeIf(t->t.player==p);m.sequence=r.seq();m.selectedDim=dim.dimension().location().toString();m.filter=r.query().strip().toLowerCase(Locale.ROOT);
   m.dimPage=r.dims();m.page=r.page();return page(p,m,Status.READY);
  }
  if(m.selectedDim.isEmpty()||!m.offeredDim.equals(r.dim())||!m.filter.equals(r.query().strip().toLowerCase(Locale.ROOT)))return null;
  m.sequence=r.seq();if(r.op()==Op.CLEAR){queue.removeIf(t->t.player==p);forget(p,m.device);return page(p,m,Status.CLEARED);}
  if(!m.offered.contains(r.structure()))return null;var target=level(p.server,m.selectedDim);if(target==null)return null;
  var id=ResourceLocation.tryParse(r.structure());var structure=target.registryAccess().registryOrThrow(Registries.STRUCTURE).getOptional(id).orElse(null);if(structure==null)return null;
  var last=LAST_SCAN.get(p);if(last!=null&&tick>=last&&tick-last<LocatorScan.COOLDOWN||queue.size()>=LocatorScan.MAX_JOBS)return page(p,m,Status.WAIT);
  queue.removeIf(t->t.player==p);double scale=DimensionType.getTeleportationScale(p.serverLevel().dimensionType(),target.dimensionType());
  double x=Math.clamp(p.getX()*scale,-29999984,29999984),z=Math.clamp(p.getZ()*scale,-29999984,29999984);
  // The explicitly accepted new scan supersedes this instrument's old guide. Do not clear any other instrument, or a request rejected by cooldown/capacity.
  forget(p,m.device);LAST_SCAN.put(p,tick);queue.addLast(new Task(p,m,target,structure,r.structure(),m.sequence,new LocatorScan(((int)Math.floor(x))>>4,((int)Math.floor(z))>>4,LocatorScan.RADIUS,x,z)));return page(p,m,Status.SCANNING);
 }
 /** Exact installed structure and generated first piece; center is a waypoint, not a promised doorway. */
 public static LocatorScan.Point probe(ServerPlayer p,ServerLevel level,Structure value,int cx,int cz){
  var chunk=level.getChunkSource().getChunkNow(cx,cz);if(chunk==null)return null;
  var start=chunk.getStartForStructure(value);if(start==null||!start.isValid()||start.getStructure()!=value||start.getPieces().isEmpty())return null;
  var center=start.getPieces().getFirst().getBoundingBox().getCenter();if(!level.getWorldBorder().isWithinBounds(center)||!level.mayInteract(p,center))return null;
  return new LocatorScan.Point(center.getX(),center.getY(),center.getZ());
 }
 @SubscribeEvent public static void tick(ServerTickEvent.Post e){advance(e.getServer());}
 public static void advance(MinecraftServer server){
  var queue=JOBS.get(server);if(queue==null||queue.isEmpty())return;int budget=LocatorScan.GLOBAL,turns=queue.size();
  while(budget>0&&turns-->0&&!queue.isEmpty()){
   var t=queue.removeFirst();var p=t.player;var m=t.menu;if(!valid(p,m)||m.sequence!=t.seq||level(server,m.selectedDim)!=t.level)continue;
   budget-=t.scan.advance(Math.min(LocatorScan.PER_JOB,budget),(x,z)->t.scan.inRadius(x,z)?probe(p,t.level,t.structure,x,z):null);
   if(!t.scan.done()){queue.addLast(t);continue;}
   var matches=t.scan.matches();if(budget<matches.size()){queue.addLast(t);continue;}
   Target found=null;for(var match:matches){budget--;var point=probe(p,t.level,t.structure,match.chunkX(),match.chunkZ());if(match.point().equals(point)){found=new Target(m.selectedDim,t.key,new BlockPos(point.x(),point.y(),point.z()));break;}}
   if(found!=null)remember(p,m.device,found);var r=page(p,m,found==null?Status.MISS:Status.FOUND);if(r!=null)StructureLocatorNetwork.send(p,r);
  }
 }
 public static Component guide(ServerPlayer p,Target t){
  if(!p.serverLevel().dimension().location().toString().equals(t.dim()))return Component.translatable("locator.custommusic.travel",dimName(t.dim()));
  double dx=t.pos().getX()+.5-p.getX(),dz=t.pos().getZ()+.5-p.getZ();
  return Component.literal(LocatorScan.arrow(dx,dz,p.getYRot())+"  "+t.structure()+"  ·  "+Math.round(Math.hypot(dx,dz))+" m  ·  XYZ "+t.pos().getX()+" "+t.pos().getY()+" "+t.pos().getZ());
 }
 @SubscribeEvent public static void guideTick(PlayerTickEvent.Post e){if(e.getEntity() instanceof ServerPlayer p&&p.isAlive()&&!p.isSpectator()&&!p.hasDisconnected()&&!p.isFakePlayer()&&p.tickCount%10==0){
  for(var hand:InteractionHand.values()){var t=remembered(p,StructureLocatorItem.device(p.getItemInHand(hand)));if(t!=null){p.displayClientMessage(guide(p,t),true);break;}}
 }}
 @SubscribeEvent public static void leave(PlayerEvent.PlayerLoggedOutEvent e){if(e.getEntity() instanceof ServerPlayer p){var queue=JOBS.get(p.server);if(queue!=null)queue.removeIf(t->t.player==p);LAST_SCAN.remove(p);LAST_BROWSE.remove(p);}}
 @SubscribeEvent public static void stop(ServerStoppedEvent e){JOBS.remove(e.getServer());LAST_SCAN.clear();LAST_BROWSE.clear();CATALOGUE.clear();}
}
