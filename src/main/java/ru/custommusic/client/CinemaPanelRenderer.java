package ru.custommusic.client;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import ru.custommusic.*;
import java.util.WeakHashMap;
import static ru.custommusic.client.PhysicalPanelMesh.*;

/** Two real rotary light controls with a redstone-output bar and state indicators. */
public final class CinemaPanelRenderer implements BlockEntityRenderer<CinemaControllerEntity> {
 private final WeakHashMap<CinemaControllerEntity,Motion> motion=new WeakHashMap<>();
 public CinemaPanelRenderer(BlockEntityRendererProvider.Context c){}
 public void render(CinemaControllerEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
  if(e.isRemoved()||e.getLevel()==null||!(e.getBlockState().getBlock() instanceof CinemaControllerBlock))return;
  var m=motion.computeIfAbsent(e,k->new Motion());int out=e.getBlockState().getValue(CinemaControllerBlock.POWER);m.sample(e.getLevel().getGameTime()+partial,e.showLight/15d,e.idleLight/15d,out/15d);
  pose.pushPose();try{PhysicalPanelMesh.orient(pose,e.getBlockState().getValue(CinemaControllerBlock.FACING));var mesh=new PhysicalPanelMesh(pose,buffers,light,overlay);
   mesh.topKnob(PhysicalPanelLayout.SHOW,m.a(),BRASS);mesh.topKnob(PhysicalPanelLayout.IDLE,m.b(),STEEL);
   // Three stamped distinct shapes identify show (two amber studs) and idle (one blue stud).
   mesh.top(2.7,7.0,3.2,7.5,8.001,8.022,BRASS);mesh.top(4,7.0,4.5,7.5,8.001,8.022,BRASS);mesh.top(9.7,7,10.7,7.5,8.001,8.022,STEEL);
   mesh.top(2.4,9.0,13.3,11.0,8.001,8.05,PANEL);
   int bars=(int)Math.round(m.c()*15);for(int i=0;i<15;i++)mesh.top(2.7+i*.68,9.3,3.23+i*.68,10.65,8.05,8.10,i<bars?AMBER:OFF);
   // LED status is committed immediately, not a local guess about the media.
   mesh.top(6.6,4.1,7.4,4.9,8.002,8.10,e.running?GREEN:OFF);
   mesh.top(7.7,4.1,8.5,4.9,8.002,8.10,e.programPhase()!=0?AMBER:OFF);
   if(e.lightBusy())mesh.top(6.8,5.5,8.3,5.8,8.002,8.10,IVORY);
  }finally{pose.popPose();}
 }
}
