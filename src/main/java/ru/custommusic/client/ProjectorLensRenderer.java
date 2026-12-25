package ru.custommusic.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import ru.custommusic.*;

/** Raised open ring and a position mark; never draws synthetic video or changes zoom locally. */
@EventBusSubscriber(modid=CustomMusic.ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class ProjectorLensRenderer implements BlockEntityRenderer<ProjectorEntity>{
 @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(CustomMusic.PROJECTOR_ENTITY.get(),ProjectorLensRenderer::new);}
 private static final ResourceLocation SURFACE=ResourceLocation.fromNamespaceAndPath("minecraft","textures/block/white_concrete.png");
 private final Map<ProjectorEntity,CinemaPhysicalGeometry.Motion> motion=new WeakHashMap<>();
 public ProjectorLensRenderer(BlockEntityRendererProvider.Context ignored){}
 @Override public int getViewDistance(){return 24;}
 @Override public void render(ProjectorEntity e,float partial,PoseStack ps,MultiBufferSource b,int light,int overlay){
   if(e.isRemoved()||e.getLevel()==null||!(e.getBlockState().getBlock() instanceof ProjectorBlock)){motion.remove(e);return;}
   double angle=motion.computeIfAbsent(e,k->new CinemaPhysicalGeometry.Motion()).update((double)e.getLevel().getGameTime()+Math.clamp(partial,0,1f),e.scale);
   var out=b.getBuffer(RenderType.entityCutoutNoCull(SURFACE));ps.pushPose();
   try{
     ps.translate(.5,0,.5);ps.mulPose(Axis.YP.rotationDegrees(switch(e.getBlockState().getValue(ProjectorBlock.FACING)){
       case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
     ps.scale(1/16f,1/16f,1/16f);ps.translate(0,8,-7.12);
     var pose=ps.last();
     // Thin annulus leaves the original optical glass visible. Alternating flutes distinguish the ring from the body.
     for(int i=0;i<16;i++){
       double a=i*Math.PI/8,c=(i+1)*Math.PI/8;int color=i%2==0?0x8a8c83:0x5d625e;
       vertex(out,pose,a,2.85,light,overlay,color);vertex(out,pose,c,2.85,light,overlay,color);vertex(out,pose,c,1.70,light,overlay,color);vertex(out,pose,a,1.70,light,overlay,color);
     }
     ps.translate(0,0,-.015);ps.mulPose(Axis.ZP.rotationDegrees((float)angle));pose=ps.last();
     vertex(out,pose,1.46,2.69,light,overlay,0xf5bd77);vertex(out,pose,1.69,2.69,light,overlay,0xf5bd77);
     vertex(out,pose,1.69,1.85,light,overlay,0xf5bd77);vertex(out,pose,1.46,1.85,light,overlay,0xf5bd77);
   }finally{ps.popPose();}
 }
 private static void vertex(VertexConsumer out,PoseStack.Pose pose,double theta,double radius,int light,int overlay,int color){
   float x=(float)(radius*Math.cos(theta)),y=(float)(radius*Math.sin(theta));
   out.addVertex(pose,x,y,0).setColor((color>>16)&255,(color>>8)&255,color&255,255).setUv(.5f+x/6,.5f+y/6)
      .setOverlay(overlay).setLight(light).setNormal(pose,0,0,-1);
 }
}
