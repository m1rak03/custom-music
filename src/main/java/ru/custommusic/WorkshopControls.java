package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.*;
import ru.custommusic.compat.MovingAudio;

/** Local vanilla use only. Studio inspection returns three states, never metadata or file contents. */
public final class WorkshopControls {
 public enum Result{GUI,DENIED,EMPTY,BLANK,RECORDED,VOLUME,PAUSED,STOPPED,SLOT,PAUSE_FIRST,UNCHANGED}
 private WorkshopControls(){}
 public static boolean validHit(BlockPos p,BlockHitResult h){
   return p!=null&&h!=null&&!h.isInside()&&p.equals(h.getBlockPos())&&h.getType()==HitResult.Type.BLOCK&&h.getDirection()!=null&&h.getLocation()!=null
     &&Double.isFinite(h.getLocation().x)&&Double.isFinite(h.getLocation().y)&&Double.isFinite(h.getLocation().z);
 }
 public static boolean direct(ServerPlayer p,ServerLevel l,BlockPos pos,Vec3 q){
   if(p==null||p.level()!=l||!p.isAlive()||p.isSpectator()||!p.mayBuild()||!l.hasChunkAt(pos)||!l.mayInteract(p,pos))return false;
   double reach=p.blockInteractionRange()+.01;
   return Double.isFinite(reach)&&reach>0&&MovingAudio.worldPosition(l,p.position()).distanceToSqr(MovingAudio.worldPosition(l,pos))<=64&&
     MovingAudio.worldPosition(l,p.getEyePosition()).distanceToSqr(MovingAudio.worldPosition(l,q))<=reach*reach;
 }
 public static Result interact(ServerLevel l,BlockState captured,BlockPos pos,ServerPlayer p,MusicEntity expected,BlockHitResult h){
   if(!validHit(pos,h)||p==null||expected==null||captured==null)return Result.DENIED;
   var chunk=l.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
   if(chunk==null||chunk.getBlockState(pos)!=captured||chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK)!=expected||
      expected.getLevel()!=l||expected.isRemoved()||!(captured.is(CustomMusic.WRITER.get())||captured.is(CustomMusic.PLAYER.get())))return Result.DENIED;
   if(!p.getMainHandItem().isEmpty()||!p.getOffhandItem().isEmpty())return Result.GUI;
   var device=expected.writer()?WorkshopGeometry.Device.WRITER:WorkshopGeometry.Device.PLAYER;
   var f=WorkshopGeometry.Facing.valueOf(captured.getValue(MusicBlock.FACING).name());
   var q=h.getLocation();var key=WorkshopGeometry.key(device,f,h.getDirection().name(),q.x-pos.getX(),q.y-pos.getY(),q.z-pos.getZ());
   if(key==null)return Result.GUI;
   if(!direct(p,l,pos,q)||!expected.stillValid(p))return Result.DENIED;
   return switch(key){
     case INSPECT->{var stack=expected.getItem(0);yield stack.isEmpty()?Result.EMPTY:DiscData.id(stack).isEmpty()?Result.BLANK:Result.RECORDED;}
     case VOLUME->{int n=WorkshopGeometry.volume(expected.volumePercent,p.isShiftKeyDown());if(n==expected.volumePercent)yield Result.UNCHANGED;expected.action(5,n);yield Result.VOLUME;}
     case PAUSE->{if(!expected.playing)yield Result.UNCHANGED;expected.action(9,0);yield Result.PAUSED;}
     case STOP->{if(!expected.playing&&expected.offsetMs==0)yield Result.UNCHANGED;expected.action(7,0);yield Result.STOPPED;}
     case SLOT->{if(expected.playing)yield Result.PAUSE_FIRST;
        // The ordinary transport selector autoplays a recorded slot. Never use it here.
        expected.selected=WorkshopGeometry.slot(expected.selected,false,p.isShiftKeyDown());expected.offsetMs=0;
        expected.startedTick=l.getGameTime();expected.changed();yield Result.SLOT;}
   };
 }
}
