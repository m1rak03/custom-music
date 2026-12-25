package ru.custommusic.client;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import ru.custommusic.*;
import java.util.WeakHashMap;
import static ru.custommusic.client.PhysicalPanelMesh.*;
/** Shared lower control deck across the six ordinary TV/monitor cabinets, not projection or webwall. */
final class DisplayPhysicalRenderer {
 private static final WeakHashMap<DisplayEntity,Motion> MOTION=new WeakHashMap<>();
 private DisplayPhysicalRenderer(){}
 static void draw(DisplayEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
  if(e.isRemoved()||e.getLevel()==null||!(e.getBlockState().getBlock() instanceof DisplayBlock block))return;
  boolean crt=block.type==DisplayType.OLD||block.type==DisplayType.CHANNELS;double d=PhysicalPanelLayout.displayDepth(crt);
  var m=MOTION.computeIfAbsent(e,k->new Motion());m.sample(e.getLevel().getGameTime()+partial,e.brightness/100d,e.aspect/4d,e.enabled?1:0);
  pose.pushPose();try{PhysicalPanelMesh.orient(pose,e.getBlockState().getValue(DisplayBlock.FACING));var mesh=new PhysicalPanelMesh(pose,buffers,light,overlay);
   var p=PhysicalPanelLayout.POWER;mesh.front(p.u0()+.15,p.v0(),p.u1()-.15,p.v1(),d-.06,d,RIM);double proud=.22-.12*m.c();
   mesh.front(p.u0()+.42,p.v0()+.22,p.u1()-.42,p.v1()-.22,d-proud,d-.06,STEEL);
   mesh.front(p.u()-.16,2.55,p.u()+.16,3.04,d-proud-.08,d-proud,e.enabled?GREEN:OFF);
   mesh.front(p.u()-.41,1.83,p.u()+.41,2.06,d-proud-.07,d-proud,IVORY);
   mesh.frontKnob(PhysicalPanelLayout.BRIGHTNESS,d,m.a());mesh.frontKnob(PhysicalPanelLayout.ASPECT,d,m.b());
   // Brightness index and aspect scale are encoded by pointer and current notch, not just colour.
   for(int i=0;i<5;i++){double u=11+i*.74;mesh.front(u,1.08,u+.30,1.26,d-.07,d,i==e.aspect?BRASS:OFF);}
  }finally{pose.popPose();}
 }
}
