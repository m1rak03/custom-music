package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.*;

/** Checked, synchronous, native block clicks. No packet accepts a supplied brightness, URL or new target. */
public final class CinemaPhysicalUse {
 public enum Result{PASS,DENIED,CHANGED,UNCHANGED}
 private CinemaPhysicalUse(){}
 private static boolean validHit(BlockPos p,BlockHitResult h){
   return h!=null&&h.getType()==HitResult.Type.BLOCK&&!h.isInside()&&h.getDirection()!=null&&p.equals(h.getBlockPos())&&h.getLocation()!=null
     &&Double.isFinite(h.getLocation().x)&&Double.isFinite(h.getLocation().y)&&Double.isFinite(h.getLocation().z);
 }
 private static boolean direct(ServerPlayer p,ServerLevel l,BlockPos pos,Vec3 hit){
   if(p==null||p.level()!=l||!p.isAlive()||p.isSpectator()||!p.mayBuild()||!l.mayInteract(p,pos))return false;
   double reach=p.blockInteractionRange()+.01;
   return Double.isFinite(reach)&&reach>0&&p.getEyePosition().distanceToSqr(hit)<=reach*reach&&p.position().distanceToSqr(pos.getCenter())<=64;
 }
 public static Result lens(ServerLevel l,BlockPos pos,BlockState captured,ProjectorEntity expected,ServerPlayer p,BlockHitResult h){
   if(expected==null||p==null||captured==null||!(captured.getBlock() instanceof ProjectorBlock)||!validHit(pos,h))return Result.DENIED;
   var chunk=l.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
   if(chunk==null||chunk.getBlockState(pos)!=captured||chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK)!=expected||
       expected.isRemoved()||expected.getLevel()!=l)return Result.DENIED;
   var f=CinemaPhysicalGeometry.Facing.valueOf(captured.getValue(ProjectorBlock.FACING).name());Vec3 q=h.getLocation();
   if(!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty()||!CinemaPhysicalGeometry.lens(f,h.getDirection().name(),q.x-pos.getX(),q.y-pos.getY(),q.z-pos.getZ()))return Result.PASS;
   if(!direct(p,l,pos,q)||!expected.canView(p)||!expected.canSettings(p))return Result.DENIED;
   int n=CinemaPhysicalGeometry.zoom(expected.scale,p.isShiftKeyDown());if(n==expected.scale)return Result.UNCHANGED;
   expected.scale=n;expected.sync();return Result.CHANGED;
 }
 public static Result shutter(ServerLevel l,BlockPos pos,BlockState captured,ServerPlayer p,BlockHitResult h){
   if(captured==null||p==null||!(captured.getBlock() instanceof CinemaLightBlock)||!validHit(pos,h))return Result.DENIED;
   var chunk=l.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
   if(chunk==null||chunk.getBlockState(pos)!=captured)return Result.DENIED;
   Vec3 q=h.getLocation();
   if(!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty()||!CinemaPhysicalGeometry.latch(h.getDirection().name(),q.x-pos.getX(),q.y-pos.getY(),q.z-pos.getZ()))return Result.PASS;
   if(!direct(p,l,pos,q))return Result.DENIED;
   return l.setBlock(pos,captured.cycle(CinemaLightBlock.SHUTTER_CLOSED),3)?Result.CHANGED:Result.UNCHANGED;
 }
}
