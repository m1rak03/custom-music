package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import ru.custommusic.compat.MovingAudio;

/** A native server click on the actual local cabinet, not a remote controller packet.
 * No source, network group, transport, permission or output binding is modified here. */
public final class SpeakerFaceControls {
 public enum Result {GUI,DENIED,ENABLE,VOLUME,BASS,UNCHANGED}
 private SpeakerFaceControls(){}
 public static Result interact(ServerLevel level,BlockState captured,BlockPos pos,ServerPlayer player,SpeakerEntity expected,BlockHitResult hit){
   if(level==null||captured==null||pos==null||player==null||expected==null||expected.equipment().retired()||hit==null||hit.isInside()||
      !pos.equals(hit.getBlockPos())||hit.getType()!=HitResult.Type.BLOCK||hit.getLocation()==null||hit.getDirection()==null)return Result.DENIED;
   var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
   if(chunk==null||chunk.getBlockState(pos)!=captured||!(captured.getBlock() instanceof SpeakerBlock)||
      chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK)!=expected||expected.isRemoved()||expected.getLevel()!=level)return Result.DENIED;
   if(!ExteriorControlHand.canOperate(player,captured))return Result.GUI;
   var facing=SpeakerFaceGeometry.Facing.valueOf(captured.getValue(SpeakerBlock.FACING).name());
   var c=SpeakerFaceGeometry.Cabinet.valueOf(expected.equipment().name());var loc=hit.getLocation();
   var h=SpeakerFaceGeometry.hit(c,facing,hit.getDirection().name(),loc.x-pos.getX(),loc.y-pos.getY(),loc.z-pos.getZ());
   if(h.kind()==SpeakerFaceGeometry.Kind.GUI)return Result.GUI;
   if(h.kind()!=SpeakerFaceGeometry.Kind.CONTROL||player.level()!=level||!player.isAlive()||player.isSpectator()||
      !player.mayBuild()||!level.mayInteract(player,pos))return Result.DENIED;
   var center=MovingAudio.worldPosition(level,pos);
   double reach=player.blockInteractionRange()+.01;
   if(!Double.isFinite(reach)||reach<=0||MovingAudio.worldPosition(level,player.position()).distanceToSqr(center)>64||
       MovingAudio.worldPosition(level,player.getEyePosition()).distanceToSqr(MovingAudio.worldPosition(level,loc))>reach*reach)return Result.DENIED;
   var before=new SpeakerFaceGeometry.Values(expected.enabled,expected.volumePercent,expected.bassDb);
   var after=before.turn(h.control(),player.isShiftKeyDown());if(before.equals(after))return Result.UNCHANGED;
   expected.enabled=after.enabled();expected.volumePercent=after.volume();expected.bassDb=after.bass();
   expected.sync();return switch(h.control()){case ENABLE->Result.ENABLE;case VOLUME->Result.VOLUME;case BASS->Result.BASS;};
 }
}
