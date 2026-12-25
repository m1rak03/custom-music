package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import ru.custommusic.PhysicalPanelLayout.*;
import static ru.custommusic.PhysicalPanelLayout.*;
/** Server-only, in-place physical settings. Does not issue playback, source selection or new media commands. */
final class PhysicalPanelControls {
 private PhysicalPanelControls(){}
 private static boolean current(ServerPlayer p,BlockEntity e,BlockState clicked){
  if(e==null||p==null||p.isFakePlayer()||p.isSpectator()||!p.isAlive()||e.isRemoved()||p.serverLevel()!=e.getLevel())return false;
  var level=p.serverLevel();var pos=e.getBlockPos();
  return level.hasChunkAt(pos)&&level.getBlockEntity(pos)==e&&level.getBlockState(pos).equals(clicked)&&p.distanceToSqr(pos.getCenter())<=64&&level.mayInteract(p,pos);
 }
 static boolean actualClick(ServerPlayer p,BlockPos pos,BlockHitResult hit){
  if(hit==null||hit.isInside()||hit.getType()!=HitResult.Type.BLOCK||!pos.equals(hit.getBlockPos()))return false;
  double reach=p.blockInteractionRange()+.01,dist=p.getEyePosition().distanceToSqr(hit.getLocation());
  return Double.isFinite(reach)&&reach>0&&Double.isFinite(dist)&&dist<=reach*reach;
 }
 static Action cinemaHit(BlockState s,BlockPos p,BlockHitResult h,boolean shift){
  if(h==null||!p.equals(h.getBlockPos()))return Action.INVALID;
  var loc=h.getLocation();return PhysicalPanelLayout.cinema(Facing.valueOf(s.getValue(CinemaControllerBlock.FACING).name()),Face.valueOf(h.getDirection().name()),loc.x-p.getX(),loc.y-p.getY(),loc.z-p.getZ(),shift);
 }
 static Action displayHit(DisplayBlock block,BlockState s,BlockPos p,BlockHitResult h,boolean shift){
  if(h==null||!p.equals(h.getBlockPos()))return Action.INVALID;var loc=h.getLocation();
  return PhysicalPanelLayout.display(Facing.valueOf(s.getValue(DisplayBlock.FACING).name()),Face.valueOf(h.getDirection().name()),loc.x-p.getX(),loc.y-p.getY(),loc.z-p.getZ(),block.type==DisplayType.OLD||block.type==DisplayType.CHANNELS,shift);
 }
 static boolean cinema(ServerPlayer p,CinemaControllerEntity e,BlockState clicked,Action action,boolean reverse){
  int command=action==Action.SHOW?(reverse?3:4):action==Action.IDLE?(reverse?5:6):-1;
  if(command<0||!current(p,e,clicked)||!(clicked.getBlock() instanceof CinemaControllerBlock)||!e.tickets.allows(e,p,command))return false;
  if(action==Action.SHOW){int v=lightStep(e.showLight,reverse);if(v!=e.showLight){e.showLight=v;e.applyLight();e.sync();}}
  else{int v=lightStep(e.idleLight,reverse);if(v!=e.idleLight){e.setIdleLevel(v);e.applyLight();e.sync();}}
  p.displayClientMessage(Component.translatable("cinema.custommusic."+(action==Action.SHOW?"show_light":"idle_light"),action==Action.SHOW?e.showLight:e.idleLight),true);return true;
 }
 static boolean display(ServerPlayer p,DisplayEntity e,BlockState clicked,Action action,boolean reverse){
  if(!current(p,e,clicked)||!(clicked.getBlock() instanceof DisplayBlock)||!e.canView(p))return false;
  switch(action){
   case POWER->{if(reverse||!e.allowed(p)||!safePowerToggle(e.enabled,e.sharedVideo.autoPaused()))return false;e.enabled=!e.enabled;}
   case BRIGHTNESS->{if(!e.canSettings(p))return false;int v=brightnessStep(e.brightness,reverse);e.brightness=v;}
   case ASPECT->{if(!e.canSettings(p))return false;e.aspect=aspectStep(e.aspect,reverse);}
   default->{return false;}
  }
  e.sync();var ratio=switch(e.aspect){case 1->Component.literal("16:9");case 2->Component.literal("21:9");case 3->Component.literal("4:3");case 4->Component.literal("9:16");default->Component.translatable("display.custommusic.auto");};
  var label=switch(action){
   case POWER->Component.translatable("access.custommusic."+(e.enabled?"on":"off"));
   case BRIGHTNESS->Component.literal(e.brightness+"%");
   case ASPECT->ratio;
   default->Component.empty();
  };p.displayClientMessage(label,true);return true;
 }
}
