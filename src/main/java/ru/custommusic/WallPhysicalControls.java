package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.*;
import ru.custommusic.compat.MovingAudio;
import ru.custommusic.network.WebDisplayNetworks;
import static ru.custommusic.WallPanelGeometry.*;

/** Only vanilla empty-hand use. No web menu, navigation, input, watching, lease, or player lookup. */
public final class WallPhysicalControls {
 public enum Result {GUI,DENIED,GRID_ON,GRID_OFF,INFO,LINKED,CHECKED,UNAVAILABLE}
 private WallPhysicalControls(){}
 // Projection screen retains its own gate; web keyboard/wall support the same
 // just-placed held-device gesture as other native physical panels.
 private static boolean canOperate(Player p,BlockState state){
  return p!=null&&state!=null&&(state.getBlock() instanceof ProjectionScreenBlock?p.getMainHandItem().isEmpty():ExteriorControlHand.canOperate(p,state));
 }
 private static K identify(BlockState state,BlockPos pos,BlockHitResult h){
  if(state==null||pos==null||h==null||!pos.equals(h.getBlockPos())||h.isInside()||h.getType()!=HitResult.Type.BLOCK)return null;
  D d=state.getBlock() instanceof WebKeyboardBlock?D.KEYBOARD:state.getBlock() instanceof WebDisplayBlock?D.WALL:
      state.getBlock() instanceof ProjectionScreenBlock?D.SCREEN:null;
  if(d==null)return null;
  var f=state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
  var v=h.getLocation();return key(d,F.valueOf(f.name()),h.getDirection().name(),v.x-pos.getX(),v.y-pos.getY(),v.z-pos.getZ());
 }
 public static boolean use(Level l,BlockState captured,BlockPos pos,Player p,BlockHitResult hit){
  if(!canOperate(p,captured)||identify(captured,pos,hit)==null)return false;
  if(l instanceof ServerLevel s&&p instanceof ServerPlayer sp){var e=l.getBlockEntity(pos);var result=interact(s,captured,e,pos,sp,hit);
   switch(result){
    case GRID_ON->tell(sp,"grid_on");case GRID_OFF->tell(sp,"grid_off");case LINKED->tell(sp,"linked");
    case CHECKED->tell(sp,"checked");case UNAVAILABLE,DENIED->tell(sp,"unavailable");
    case INFO->{if(e instanceof WebDisplayEntity w)sp.displayClientMessage(Component.translatable("wallcontrol.custommusic.size",w.width,w.height),true);}
    default->{}
   }}
  return true;
 }
 private static void tell(ServerPlayer p,String key){p.displayClientMessage(Component.translatable("wallcontrol.custommusic."+key),true);}
 public static Result interact(ServerLevel l,BlockState captured,BlockEntity expected,BlockPos pos,ServerPlayer p,BlockHitResult hit){
  K k=identify(captured,pos,hit);if(k==null||!canOperate(p,captured))return Result.GUI;
  var chunk=l.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
  if(chunk==null||expected==null||expected.isRemoved()||expected.getLevel()!=l||chunk.getBlockState(pos)!=captured||
     chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK)!=expected||p.level()!=l||!p.isAlive()||p.isSpectator()||
     !l.mayInteract(p,pos)||!p.mayBuild())return Result.DENIED;
  double reach=p.blockInteractionRange()+.01;if(!Double.isFinite(reach)||reach<=0||
     MovingAudio.worldPosition(l,p.position()).distanceToSqr(MovingAudio.worldPosition(l,pos))>64||
     MovingAudio.worldPosition(l,p.getEyePosition()).distanceToSqr(MovingAudio.worldPosition(l,hit.getLocation()))>reach*reach)return Result.DENIED;
  if(k==K.GRID&&expected instanceof ProjectionScreenEntity screen)return screen.toggleCalibration()?Result.GRID_ON:Result.GRID_OFF;
  if(k==K.INFO&&expected instanceof WebDisplayEntity tile){
   WebDisplayNetworks.flush(l);var wall=canonical(l,p,tile.anchor,tile.surface);
   return tile.valid&&wall!=null&&wall.width==tile.width&&wall.height==tile.height?Result.INFO:Result.UNAVAILABLE;}
  if(expected instanceof WebKeyboardEntity keyboard){
   if(k==K.CHECK){WebDisplayNetworks.flush(l);var w=canonical(l,p,keyboard.target,keyboard.surface);
    return w!=null&&WebDisplayNetworks.distance(w,pos.getCenter())<=32*32?Result.CHECKED:Result.UNAVAILABLE;}
   if(k==K.LINK){
    var w=WebDisplayNetworks.controllers(l).stream().filter(e->WebWallNetwork.canView(p,e)&&WebDisplayNetworks.distance(e,pos.getCenter())<=32*32)
      .min(java.util.Comparator.comparingDouble(e->WebDisplayNetworks.distance(e,pos.getCenter()))).orElse(null);
    if(w==null)return Result.UNAVAILABLE;
    if(!w.anchor.equals(keyboard.target)||!w.surface.equals(keyboard.surface)){keyboard.target=w.anchor;keyboard.surface=w.surface;keyboard.sync();}
    return Result.LINKED;}
  }return Result.DENIED;
 }
 private static WebDisplayEntity canonical(ServerLevel l,ServerPlayer p,BlockPos anchor,java.util.UUID surface){
  if(anchor==null||surface==null||!l.hasChunkAt(anchor))return null;var e=l.getBlockEntity(anchor);
  return e instanceof WebDisplayEntity w&&!w.isRemoved()&&w.controller()&&surface.equals(w.surface)&&WebWallNetwork.canView(p,w)?w:null;
 }
}
