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

/** Bounded topology/optical recalculation on edits, never on frames. No forced chunk loads. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class ProjectionNetworks {
 public static final int MAX_WIDTH=32,MAX_HEIGHT=32,MAX_TILES=1024,MAX_LOADED_TILES=4096,MAX_PROJECTORS=128;
 private static final Map<ServerLevel,State> STATES=new IdentityHashMap<>();
 private static final class State {final Set<BlockPos> tiles=new HashSet<>(),projectors=new HashSet<>(),changes=new HashSet<>();final Set<Long> unloaded=new HashSet<>();boolean dirty;long rebuilds;}
 private static final class Surface {final Set<BlockPos> tiles;final BlockPos anchor;final int width,height;final boolean valid;BlockPos projector;
  Surface(Set<BlockPos> tiles,BlockPos anchor,int w,int h,boolean valid){this.tiles=tiles;this.anchor=anchor;width=w;height=h;this.valid=valid;}}
 private static State state(ServerLevel l){return STATES.computeIfAbsent(l,k->new State());}
 public static void changed(Level l,BlockPos p){if(l instanceof ServerLevel server){var s=state(server);s.changes.add(p.immutable());s.dirty=true;}}
 private static boolean device(BlockState s){return s.getBlock() instanceof ProjectorBlock||s.getBlock() instanceof ProjectionScreenBlock;}
 @SubscribeEvent public static void load(ChunkEvent.Load e){if(e.getLevel() instanceof ServerLevel l&&e.getChunk() instanceof LevelChunk c)l.getServer().execute(()->{var s=state(l);s.unloaded.remove(c.getPos().toLong());var sections=c.getSections();for(int i=0;i<sections.length;i++)if(sections[i].maybeHas(ProjectionNetworks::device)){int base=(c.getMinSection()+i)<<4;for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++)if(device(sections[i].getBlockState(x,y,z)))changed(l,new BlockPos(c.getPos().getMinBlockX()+x,base+y,c.getPos().getMinBlockZ()+z));}if(!s.projectors.isEmpty())s.dirty=true;});}
 @SubscribeEvent public static void unload(ChunkEvent.Unload e){if(e.getLevel() instanceof ServerLevel l){long key=e.getChunk().getPos().toLong();l.getServer().execute(()->{var s=state(l);s.unloaded.add(key);for(var p:s.tiles)if(chunk(p)==key)s.changes.add(p);for(var p:s.projectors)if(chunk(p)==key)s.changes.add(p);if(!s.changes.isEmpty()||!s.projectors.isEmpty())s.dirty=true;else s.unloaded.remove(key);});}}
 @SubscribeEvent public static void neighbour(BlockEvent.NeighborNotifyEvent e){if(e.getLevel() instanceof ServerLevel l){var s=STATES.get(l);if(s==null)return;BlockPos at=e.getPos();for(var p:s.projectors)if(loaded(l,s,p)&&l.getBlockEntity(p) instanceof ProjectorEntity projector){Direction d=projector.getBlockState().getValue(ProjectorBlock.FACING);BlockPos delta=at.subtract(p);int along=delta.getX()*d.getStepX()+delta.getZ()*d.getStepZ();if(along>=1&&along<=projector.distance&&delta.getY()==0&&(d.getAxis()==Direction.Axis.X?delta.getZ()==0:delta.getX()==0)){s.dirty=true;break;}}}}
 @SubscribeEvent public static void tick(LevelTickEvent.Post e){if(e.getLevel() instanceof ServerLevel l)flush(l);}
 @SubscribeEvent public static void unloadLevel(LevelEvent.Unload e){if(e.getLevel() instanceof ServerLevel l)STATES.remove(l);}
 @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent e){STATES.clear();}
 private static long chunk(BlockPos p){return ChunkPos.asLong(p.getX()>>4,p.getZ()>>4);}
 private static boolean loaded(ServerLevel l,State s,BlockPos p){return !s.unloaded.contains(chunk(p))&&l.hasChunkAt(p);}
 public static void flush(ServerLevel l){var s=state(l);if(!s.dirty)return;s.dirty=false;s.rebuilds++;
  for(var p:List.copyOf(s.changes)){if(!loaded(l,s,p)){s.tiles.remove(p);s.projectors.remove(p);continue;}var b=l.getBlockState(p).getBlock();if(b instanceof ProjectionScreenBlock){if(s.tiles.size()<MAX_LOADED_TILES||s.tiles.contains(p))s.tiles.add(p);else if(l.getBlockEntity(p) instanceof ProjectionScreenEntity e)e.apply(null,1,1,false,null);}else s.tiles.remove(p);if(b instanceof ProjectorBlock){if(s.projectors.size()<MAX_PROJECTORS||s.projectors.contains(p))s.projectors.add(p);}else s.projectors.remove(p);}s.changes.clear();
  Map<BlockPos,Surface> surfaces=new HashMap<>();Set<BlockPos> remaining=new HashSet<>(s.tiles);List<Surface> groups=new ArrayList<>();
  while(!remaining.isEmpty()){
   BlockPos start=remaining.iterator().next();remaining.remove(start);if(!loaded(l,s,start))continue;Direction facing=l.getBlockState(start).getValue(ProjectionScreenBlock.FACING),right=facing.getCounterClockWise();Direction[] directions={Direction.UP,Direction.DOWN,right,right.getOpposite()};Set<BlockPos> tiles=new HashSet<>();tiles.add(start);ArrayDeque<BlockPos> queue=new ArrayDeque<>();queue.add(start);int minU=u(start,right),maxU=minU,minY=start.getY(),maxY=minY;boolean boundary=false;
   while(!queue.isEmpty()){BlockPos p=queue.remove();minU=Math.min(minU,u(p,right));maxU=Math.max(maxU,u(p,right));minY=Math.min(minY,p.getY());maxY=Math.max(maxY,p.getY());for(var d:directions){BlockPos q=p.relative(d);if(!loaded(l,s,q)){boundary=true;continue;}var b=l.getBlockState(q);if(b.getBlock() instanceof ProjectionScreenBlock&&b.getValue(ProjectionScreenBlock.FACING)==facing){if(!s.tiles.contains(q)){boundary=true;continue;}if(remaining.remove(q)){tiles.add(q);queue.add(q);}}}}
   int width=maxU-minU+1,height=maxY-minY+1;boolean valid=!boundary&&width<=MAX_WIDTH&&height<=MAX_HEIGHT&&tiles.size()<=MAX_TILES&&tiles.size()==width*height;BlockPos anchor=start.relative(right,minU-u(start,right)).atY(minY);Surface group=new Surface(tiles,anchor,width,height,valid);groups.add(group);for(var p:tiles)surfaces.put(p,group);
  }
  for(var pos:s.projectors.stream().sorted(Comparator.comparingLong(BlockPos::asLong)).toList())if(loaded(l,s,pos)&&l.getBlockEntity(pos) instanceof ProjectorEntity projector){Direction axis=projector.getBlockState().getValue(ProjectorBlock.FACING);Surface hit=null;String status="no_screen";
   for(int distance=1;distance<=projector.distance;distance++){BlockPos at=pos.relative(axis,distance);if(!loaded(l,s,at)){status="unloaded";break;}var b=l.getBlockState(at);if(b.getBlock() instanceof ProjectionScreenBlock){if(distance<3)status="too_near";else if(b.getValue(ProjectionScreenBlock.FACING)!=axis.getOpposite())status="backwards";else{Surface surface=surfaces.get(at);if(surface==null||!surface.valid)status="screen_invalid";else if(surface.projector!=null)status="occupied";else{hit=surface;surface.projector=pos;status="ready";}}break;}if(!b.getCollisionShape(l,at).isEmpty()){status="blocked";break;}}
   projector.applyProjection(hit==null?null:hit.anchor,status);
  }
  s.unloaded.clear();
  for(var group:groups)for(var p:group.tiles)if(l.getBlockEntity(p) instanceof ProjectionScreenEntity screen)screen.apply(group.anchor,group.width,group.height,group.valid,group.anchor.equals(p)?group.projector:null);
 }
 private static int u(BlockPos p,Direction right){return p.getX()*right.getStepX()+p.getZ()*right.getStepZ();}
 public static long rebuilds(ServerLevel l){return state(l).rebuilds;}
}
