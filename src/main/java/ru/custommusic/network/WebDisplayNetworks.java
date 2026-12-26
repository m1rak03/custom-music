package ru.custommusic.network;
import ru.custommusic.*;import net.minecraft.core.*;import net.minecraft.server.level.*;import net.minecraft.world.level.*;import net.minecraft.world.level.chunk.*;import net.neoforged.bus.api.*;import net.neoforged.fml.common.*;import net.neoforged.neoforge.event.level.*;import java.util.*;
/** Edit-driven, loaded-only wall topology. One controller renders the whole rectangle. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class WebDisplayNetworks {
 private static final Map<ServerLevel,State> STATES=new IdentityHashMap<>();private static final class State{final Set<BlockPos> tiles=new HashSet<>(),dirty=new HashSet<>();long builds;}
 public static void changed(Level l,BlockPos p){if(l instanceof ServerLevel server)STATES.computeIfAbsent(server,k->new State()).dirty.add(p.immutable());}
 @SubscribeEvent public static void loaded(ChunkEvent.Load e){if(e.getLevel() instanceof ServerLevel l&&e.getChunk() instanceof LevelChunk c)l.getServer().execute(()->{var prior=STATES.get(l);if(prior!=null)for(var at:prior.tiles)if(Math.abs((at.getX()>>4)-c.getPos().x)<=1&&Math.abs((at.getZ()>>4)-c.getPos().z)<=1)prior.dirty.add(at);var sections=c.getSections();for(int i=0;i<sections.length;i++)if(sections[i].maybeHas(s->s.getBlock() instanceof WebDisplayBlock)){int base=(c.getMinSection()+i)<<4;for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++)if(sections[i].getBlockState(x,y,z).getBlock() instanceof WebDisplayBlock)changed(l,new BlockPos(c.getPos().getMinBlockX()+x,base+y,c.getPos().getMinBlockZ()+z));}});}
 @SubscribeEvent public static void unloaded(ChunkEvent.Unload e){if(e.getLevel() instanceof ServerLevel l){var s=STATES.get(l);if(s!=null){long key=e.getChunk().getPos().toLong();l.getServer().execute(()->{for(var p:List.copyOf(s.tiles))if(ChunkPos.asLong(p.getX()>>4,p.getZ()>>4)==key){s.tiles.remove(p);s.dirty.add(p);}});}}}
 @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post e){if(e.getLevel() instanceof ServerLevel l)flush(l);}
 @SubscribeEvent public static void unload(LevelEvent.Unload e){if(e.getLevel() instanceof ServerLevel l)STATES.remove(l);}@SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent e){STATES.clear();}
 public static void flush(ServerLevel l){var s=STATES.get(l);if(s==null||s.dirty.isEmpty())return;s.builds++;for(var p:List.copyOf(s.dirty)){if(l.hasChunkAt(p)&&l.getBlockState(p).getBlock() instanceof WebDisplayBlock){if(s.tiles.size()<4096)s.tiles.add(p);else if(l.getBlockEntity(p) instanceof WebDisplayEntity e)e.apply(p,1,1,false,e.tile,e.owner,e.url,e.navigation);}else s.tiles.remove(p);}s.dirty.clear();var remaining=new HashSet<>(s.tiles);
 while(!remaining.isEmpty()){var start=remaining.iterator().next();remaining.remove(start);if(!l.hasChunkAt(start)||!(l.getBlockState(start).getBlock() instanceof WebDisplayBlock))continue;var facing=l.getBlockState(start).getValue(WebDisplayBlock.FACING);var right=facing.getCounterClockWise();var dirs=new Direction[]{right,right.getOpposite(),Direction.UP,Direction.DOWN};var tiles=new HashSet<BlockPos>();var queue=new ArrayDeque<BlockPos>();tiles.add(start);queue.add(start);int min=u(start,right),max=min,bottom=start.getY(),top=bottom;boolean boundary=false;
 while(!queue.isEmpty()){var p=queue.remove();min=Math.min(min,u(p,right));max=Math.max(max,u(p,right));bottom=Math.min(bottom,p.getY());top=Math.max(top,p.getY());for(var d:dirs){var at=p.relative(d);if(!l.hasChunkAt(at)){boundary=true;continue;}if(l.getBlockState(at).getBlock() instanceof WebDisplayBlock&&l.getBlockState(at).getValue(WebDisplayBlock.FACING)==facing){if(!s.tiles.contains(at)){boundary=true;continue;}if(remaining.remove(at)){tiles.add(at);queue.add(at);}}}}
 int width=max-min+1,height=top-bottom+1;boolean valid=!boundary&&width<=32&&height<=32&&tiles.size()<=1024&&tiles.size()==width*height;var anchor=start.relative(right,min-u(start,right)).atY(bottom);
 // The bounding-box corner can be air, a foreign block entity, or an unloaded
 // position when the component is incomplete. Never use a nonmember as its controller.
 if(!tiles.contains(anchor)||!(l.getBlockEntity(anchor) instanceof WebDisplayEntity e)||e.isRemoved()){
  for(var at:tiles)if(l.getBlockEntity(at) instanceof WebDisplayEntity tile&&!tile.isRemoved())
   tile.apply(at,1,1,false,tile.tile,tile.owner,tile.url,tile.navigation);
  continue;
 }
 var prior=tiles.stream().map(l::getBlockEntity).filter(WebDisplayEntity.class::isInstance).map(WebDisplayEntity.class::cast).filter(t->t.valid&&tiles.contains(t.anchor)).sorted(Comparator.<WebDisplayEntity>comparingInt(t->-t.width*t.height).thenComparing(t->t.surface)).findFirst().orElse(null);UUID identity=prior==null?e.tile:prior.surface,owner=prior==null?e.owner:prior.owner;String url=prior==null?e.url:prior.url;long navigation=prior==null?e.navigation:prior.navigation;
 for(var at:tiles)if(l.getBlockEntity(at) instanceof WebDisplayEntity tile)tile.apply(anchor,width,height,valid,identity,owner,url,navigation);
 }}
 private static int u(BlockPos p,Direction d){return p.getX()*d.getStepX()+p.getZ()*d.getStepZ();}
 public static java.util.List<WebDisplayEntity> controllers(ServerLevel l){flush(l);var s=STATES.get(l);return s==null?List.of():s.tiles.stream().filter(l::hasChunkAt).map(l::getBlockEntity).filter(WebDisplayEntity.class::isInstance).map(WebDisplayEntity.class::cast).filter(WebDisplayEntity::controller).sorted(Comparator.comparingLong(e->e.anchor.asLong())).toList();}
 public static WebDisplayEntity nearest(ServerLevel l,BlockPos at,int range){return controllers(l).stream().filter(e->distance(e,at.getCenter())<=range*(double)range).min(Comparator.comparingDouble(e->distance(e,at.getCenter()))).orElse(null);}
 public static double distance(WebDisplayEntity e,net.minecraft.world.phys.Vec3 at){var right=e.getBlockState().getValue(WebDisplayBlock.FACING).getCounterClockWise();double x=e.anchor.getX(),y=e.anchor.getY(),z=e.anchor.getZ();double ax=right.getStepX()*(e.width-1),az=right.getStepZ()*(e.width-1);var bounds=new net.minecraft.world.phys.AABB(x+Math.min(0,ax),y,z+Math.min(0,az),x+Math.max(0,ax)+1,y+e.height,z+Math.max(0,az)+1);return bounds.distanceToSqr(at);}
 public static void address(WebDisplayEntity source,String url,boolean navigation){if(!(source.getLevel() instanceof ServerLevel l))return;long next=source.navigation+(navigation?1:0);var s=STATES.get(l);if(s==null)return;for(var p:s.tiles)if(l.hasChunkAt(p)&&l.getBlockEntity(p) instanceof WebDisplayEntity e&&e.surface.equals(source.surface)){e.url=url;e.navigation=next;if(e.controller())e.sync();else e.setChanged();}}
 /** Validate a canonical loaded wall without rebuilding or reading any media contents.
  * A 256-tile routing-panel budget is deliberately smaller than the renderer's wall limit. */
 public static boolean stableSwitchController(ServerLevel l,WebDisplayEntity w){
  var s=STATES.get(l);if(s==null||!w.controller()||w.isRemoved()||w.getLevel()!=l||w.width<1||w.height<1||w.width>32||w.height>32||w.width*w.height>256)return false;
  var anchor=w.getBlockPos();var facing=w.getBlockState().getValue(WebDisplayBlock.FACING);var right=facing.getCounterClockWise();
  for(int y=-1;y<=w.height;y++)for(int x=-1;x<=w.width;x++){
   boolean inside=x>=0&&x<w.width&&y>=0&&y<w.height;
   if(!inside&&(x<0||x>=w.width)&&(y<0||y>=w.height))continue;
   var p=anchor.relative(right,x).above(y);
   if(!l.hasChunkAt(p)||s.dirty.contains(p))return false;
   var state=l.getBlockState(p);boolean aligned=state.getBlock() instanceof WebDisplayBlock&&state.getValue(WebDisplayBlock.FACING)==facing;
   if(!inside){if(aligned)return false;continue;}
   if(!aligned||!s.tiles.contains(p)||!(l.getBlockEntity(p) instanceof WebDisplayEntity tile)||tile.isRemoved()||!tile.valid||!w.surface.equals(tile.surface)||!anchor.equals(tile.anchor)||tile.width!=w.width||tile.height!=w.height)return false;
  }
  return true;
 }
 public static long rebuilds(ServerLevel l){var s=STATES.get(l);return s==null?0:s.builds;}
}