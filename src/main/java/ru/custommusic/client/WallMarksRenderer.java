package ru.custommusic.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import ru.custommusic.*;

/** Original millimetre-scale alignment overlay and keyboard binding lamp. Never observes a stream. */
@EventBusSubscriber(modid=CustomMusic.ID,bus=EventBusSubscriber.Bus.MOD,value=Dist.CLIENT)
public final class WallMarksRenderer implements BlockEntityRenderer<WebKeyboardEntity> {
 private static final ResourceLocation PAPER=ResourceLocation.fromNamespaceAndPath("minecraft","textures/block/white_concrete.png");
 public WallMarksRenderer(BlockEntityRendererProvider.Context c){}
 @SubscribeEvent public static void register(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers e){
  e.registerBlockEntityRenderer(CustomMusic.WEB_KEYBOARD_ENTITY.get(),WallMarksRenderer::new);
 }
 private static void transform(PoseStack pose,Direction f){pose.translate(.5,0,.5);pose.mulPose(Axis.YP.rotationDegrees(switch(f){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));pose.translate(-.5,0,-.5);pose.scale(1f/16,1f/16,1f/16);}
 public static void grid(ProjectionScreenEntity e,float partial,PoseStack pose,MultiBufferSource b,int light,int overlay){
  if(e.isRemoved()||e.getLevel()==null)return;double span=WallPanelGeometry.span(e.getLevel().getGameTime(),e.calibrationUntil(),partial);if(span<=0)return;
  pose.pushPose();try{
   transform(pose,e.getBlockState().getValue(ProjectionScreenBlock.FACING));var v=b.getBuffer(RenderType.entityCutoutNoCull(PAPER));float r=(float)(7.68*span);
   for(float p:new float[]{.4f,4f,8f,12f,15.6f}){int color=p==8?0xffbe61:0x78eee3;
    quad(pose,v,p-.04f,8-r,p+.04f,8+r,7.15f,false,color,light,overlay);quad(pose,v,8-r,p-.04f,8+r,p+.04f,7.15f,false,color,light,overlay);}
  }finally{pose.popPose();}
 }
 @Override public void render(WebKeyboardEntity k,float t,PoseStack pose,MultiBufferSource b,int light,int overlay){
  if(k.isRemoved()||k.getLevel()==null)return;pose.pushPose();try{
   transform(pose,k.getBlockState().getValue(WebKeyboardBlock.FACING));
   boolean stored=k.target!=null&&k.surface!=null;
   quad(pose,b.getBuffer(RenderType.entityCutoutNoCull(PAPER)),2.65f,10.05f,4.35f,10.85f,3.405f,true,stored?0x75edab:0x57463c,light,overlay);
  }finally{pose.popPose();}
 }
 private static void quad(PoseStack s,VertexConsumer v,float x,float y,float X,float Y,float depth,boolean up,int c,int l,int o){
  vertex(s,v,x,y,depth,up,c,l,o,0,0);vertex(s,v,x,Y,depth,up,c,l,o,0,1);
  vertex(s,v,X,Y,depth,up,c,l,o,1,1);vertex(s,v,X,y,depth,up,c,l,o,1,0);
 }
 private static void vertex(PoseStack s,VertexConsumer v,float x,float y,float depth,boolean up,int c,int l,int o,int u,int w){
  v.addVertex(s.last(),x,up?depth:y,up?y:depth).setColor((c>>16)&255,(c>>8)&255,c&255,255)
    .setUv(u,w).setOverlay(o).setLight(l).setNormal(s.last(),0,up?1:0,up?0:-1);
 }
}
