package ru.custommusic;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import ru.custommusic.network.*;

/** Server-side, fail-closed validation. Never restores from, or even looks up, unchecked stored coordinates. */
final class CinemaScenes {
 static final String KEY="CinemaScenes";
 record Binding(DisplayEntity screen,ComputerEntity source){}
 private CinemaScenes(){}
 static CompoundTag write(CinemaSceneBank bank){
  var t=new CompoundTag();t.putInt("Schema",1);var list=new ListTag();
  for(int i=0;i<CinemaSceneBank.SLOTS;i++){var s=bank.get(i);if(s==null)continue;var row=new CompoundTag();row.putInt("Slot",i);row.putString("Dimension",s.dimension());row.putLong("Screen",s.screen());row.putUUID("ScreenId",s.screenId());row.putLong("Source",s.source());row.putUUID("SourceId",s.sourceId());row.putInt("Idle",s.idle());row.putInt("Show",s.show());row.putInt("Brightness",s.brightness());row.putInt("Aspect",s.aspect());list.add(row);}
  t.put("Slots",list);return t;
 }
 /** Null means unsupported/damaged data: leave the original tag untouched, disallow all edits. */
 static CinemaSceneBank read(Tag raw){
  if(raw==null)return new CinemaSceneBank();
  if(!(raw instanceof CompoundTag t)||!t.contains("Schema",Tag.TAG_INT)||t.getInt("Schema")!=1||!(t.get("Slots") instanceof ListTag list)||list.size()>CinemaSceneBank.SLOTS||(!list.isEmpty()&&list.getElementType()!=Tag.TAG_COMPOUND))return null;
  var bank=new CinemaSceneBank();
  for(int j=0;j<list.size();j++){var r=list.getCompound(j);for(var k:List.of("Slot","Idle","Show","Brightness","Aspect"))if(!r.contains(k,Tag.TAG_INT))return null;
   if(!r.contains("Dimension",Tag.TAG_STRING)||!r.contains("Screen",Tag.TAG_LONG)||!r.contains("Source",Tag.TAG_LONG)||!r.hasUUID("ScreenId")||!r.hasUUID("SourceId"))return null;
   int i=r.getInt("Slot");if(i<0||i>=CinemaSceneBank.SLOTS||bank.get(i)!=null||ResourceLocation.tryParse(r.getString("Dimension"))==null)return null;
   try {bank.put(i,0,new CinemaSceneBank.Scene(r.getString("Dimension"),r.getLong("Screen"),r.getUUID("ScreenId"),r.getLong("Source"),r.getUUID("SourceId"),r.getInt("Idle"),r.getInt("Show"),r.getInt("Brightness"),r.getInt("Aspect")));}catch(IllegalArgumentException ex){return null;}
  }return bank;
 }
 private static CableGraph.Kind visible(ServerPlayer p,BlockPos origin,BlockPos at){
  if(Math.abs((long)at.getX()-origin.getX())>16||Math.abs((long)at.getY()-origin.getY())>16||Math.abs((long)at.getZ()-origin.getZ())>16)return null;
  var l=p.serverLevel();var k=MediaNetworks.diagnosticKind(l,at);if(k==null||k==CableGraph.Kind.CABLE)return k;
  var b=l.getBlockEntity(at);
  if(b==null||b.isRemoved())return null;
  if(b instanceof DisplayEntity d)return d.canView(p)?k:null;
  if(b instanceof ComputerEntity c)return c.canView(p)?k:null;
  if(b instanceof CinemaControllerEntity c)return c.allowed(p)?k:null;
  if(b instanceof WebDisplayEntity w)return w.access.permits(p,w.owner,DeviceAccess.Right.VIEW)?k:null;
  return b instanceof SpeakerEntity||b instanceof ServerStorageEntity?k:null;
 }
 /** Bounded read-only current visibility; never drives a chunk load or graph rebuild. */
 static Set<BlockPos> connected(ServerPlayer p,CinemaControllerEntity c){return collect(c.getBlockPos(),at->visible(p,c.getBlockPos(),at));}
 static Set<BlockPos> physicalConnected(CinemaControllerEntity c){
  if(!(c.getLevel() instanceof ServerLevel l))return Set.of();var origin=c.getBlockPos();
  return collect(origin,at->{if(Math.abs((long)at.getX()-origin.getX())>16||Math.abs((long)at.getY()-origin.getY())>16||Math.abs((long)at.getZ()-origin.getZ())>16)return null;return MediaNetworks.diagnosticKind(l,at);});
 }
 private static Set<BlockPos> collect(BlockPos origin,java.util.function.Function<BlockPos,CableGraph.Kind> reader){
  var kinds=new HashMap<BlockPos,CableGraph.Kind>();
  var result=MediaTopologyQuery.collect(origin,at->{var k=reader.apply(at);if(k!=null)kinds.put(at,k);return k;},at->{var ns=new ArrayList<BlockPos>(6);for(var dir:Direction.values())ns.add(at.relative(dir));return ns;},Comparator.comparingLong(BlockPos::asLong),96,256);
  long cables=result.nodes().stream().filter(at->kinds.get(at)==CableGraph.Kind.CABLE).count();
  if(result.truncated()||cables>AudioNetworkConfig.CABLES.get()||result.nodes().size()-cables>AudioNetworkConfig.DEVICES.get())return Set.of();
  return Set.copyOf(result.nodes());
 }
 static Binding binding(ServerPlayer p,Set<BlockPos> visible,BlockPos dp,UUID did,BlockPos cp,UUID cid){
  if(dp==null||cp==null||did==null||cid==null||!visible.contains(dp)||!visible.contains(cp))return null;
  var l=p.serverLevel();
  if(!l.hasChunkAt(dp)||!l.hasChunkAt(cp)||!l.mayInteract(p,dp)||p.distanceToSqr(dp.getCenter())>64)return null;
  if(!(l.getBlockEntity(dp) instanceof DisplayEntity d)||d.isRemoved()||!d.id.equals(did)||!d.canView(p)||!d.canSettings(p)||d.sharedVideo.mode()!=SharedPlayback.STOPPED)return null;
  if(!(l.getBlockEntity(cp) instanceof ComputerEntity pc)||pc.isRemoved()||!pc.id.equals(cid)||!pc.powered||!pc.canView(p)||!pc.access.permits(d.owner,pc.owner,DeviceAccess.Right.VIEW))return null;
  return new Binding(d,pc);
 }
 static CinemaSceneBank.Scene capture(ServerPlayer p,CinemaControllerEntity c,Set<BlockPos> visible){
  if(c.programPhase()!=0||c.running||c.lightBusy()||c.target==null||!visible.contains(c.target))return null;
  var l=p.serverLevel();if(!(l.getBlockEntity(c.target) instanceof DisplayEntity d)||!"connected".equals(d.route))return null;
  var b=binding(p,visible,c.target,c.targetId,d.computer,d.computerId);if(b==null)return null;
  return new CinemaSceneBank.Scene(l.dimension().location().toString(),d.getBlockPos().asLong(),d.id,b.source().getBlockPos().asLong(),b.source().id,c.idleLight,c.showLight,d.brightness,d.aspect);
 }
 static Binding resolve(ServerPlayer p,CinemaControllerEntity c,Set<BlockPos> visible,CinemaSceneBank.Scene s){
  if(s==null||c.programPhase()!=0||c.running||c.lightBusy()||!s.dimension().equals(p.serverLevel().dimension().location().toString()))return null;
  return binding(p,visible,BlockPos.of(s.screen()),s.screenId(),BlockPos.of(s.source()),s.sourceId());
 }
 static void apply(CinemaControllerEntity c,Binding b,CinemaSceneBank.Scene s){
  // This only stages configuration: no play, queue, network media, power toggle or speaker command.
  CinemaMirrors.disable(c);var d=b.screen();var pc=b.source();d.brightness=s.brightness();d.aspect=s.aspect();
  if(!pc.id.equals(d.preferredComputer)){d.preferredComputer=pc.id;if(!pc.id.equals(d.computerId)||!"connected".equals(d.route))MediaNetworks.changed(c.getLevel(),d.getBlockPos());}
  c.target=d.getBlockPos();c.targetId=d.id;c.setIdleLevel(s.idle());c.showLight=s.show();c.applyLight();c.sync();d.sync();
 }
}
