package ru.custommusic.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.core.Direction;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import ru.custommusic.*;

/** R4 physical 12×8 face. Reuse permitted local presentation pixels without starting any decoder or relay. */
public final class ComputerMonitorRenderer implements BlockEntityRenderer<ComputerMonitorEntity>{
 private static final double WIDTH=.75,HEIGHT=.5,CENTER=.625;
 public ComputerMonitorRenderer(BlockEntityRendererProvider.Context context){}
 @Override public void render(ComputerMonitorEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
  var mc=Minecraft.getInstance();var player=mc.player;var facing=e.getBlockState().getValue(ComputerMonitorBlock.FACING);
  var frame=e.consoleFrame();
  if(frame!=null&&e.consoleView(player)){
   GameConsoleDisplay.drawFrame(frame,facing,WIDTH,HEIGHT,CENTER,-.202f,100,pose,buffers);return;
  }
  var tower=e.station();
  if(player==null||tower==null||tower.getLevel()!=mc.level||!tower.isPowered()||!tower.canView(player)||!tower.presenting)return;
  var session=VideoSessions.session(tower.id);
  boolean matched=session!=null&&!session.television&&!session.shared&&!session.localAudio&&!session.remoteBrowser&&
      session.pos.equals(tower.getBlockPos())&&session.dimension.equals(mc.level.dimension().location().toString())&&
      (tower.storageSource.isEmpty()||tower.storageSource.equals(session.storageAtOpen));
  var crop=matched?session.frame:null;
  int video=matched&&crop!=null&&StationPicturePolicy.crop(crop.u0(),crop.v0(),crop.u1(),crop.v1(),crop.aspect())?session.browser.browserTextureId():0;
  int preview=DesktopLocalCapture.textureForStation(tower);
  switch(StationPicturePolicy.choose(true,true,tower.presentationApp==DesktopPresentation.VIDEO,video>0,preview>0)){
   case VIDEO->picture(facing,video,crop,pose,buffers);
   case PREVIEW->picture(facing,preview,new VideoSessions.Frame(0,0,1,1,DesktopLocalCapture.textureAspect(preview)),pose,buffers);
   case IDLE->{} // Retain the real powered model; do not manufacture a fake desktop or open an anonymous viewer.
  }
 }
 private static void picture(Direction facing,int texture,VideoSessions.Frame frame,PoseStack pose,MultiBufferSource buffers){
  if(!StationPicturePolicy.crop(frame.u0(),frame.v0(),frame.u1(),frame.v1(),frame.aspect()))return;
  if(buffers instanceof MultiBufferSource.BufferSource b)b.endBatch();
  int active=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
  boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),blend=GL11.glIsEnabled(GL11.GL_BLEND);
  RenderSystem.activeTexture(GL13.GL_TEXTURE0);GL13.glActiveTexture(GL13.GL_TEXTURE0);
  int binding=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D),shaderTexture=RenderSystem.getShaderTexture(0);
  float[] color=RenderSystem.getShaderColor().clone();var shader=RenderSystem.getShader();
  pose.pushPose();try{
   pose.translate(.5,CENTER,.5);pose.mulPose(Axis.YP.rotationDegrees(switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
   var m=pose.last().pose();
   RenderSystem.setShaderColor(1,1,1,1);RenderSystem.disableCull();RenderSystem.enableDepthTest();RenderSystem.disableBlend();
   RenderSystem.setShader(GameRenderer::getPositionColorShader);
   var black=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
   float w=(float)WIDTH/2,h=(float)HEIGHT/2;
   black.addVertex(m,-w,-h,-.201f).setColor(4,5,7,255);black.addVertex(m,w,-h,-.201f).setColor(4,5,7,255);
   black.addVertex(m,w,h,-.201f).setColor(4,5,7,255);black.addVertex(m,-w,h,-.201f).setColor(4,5,7,255);BufferUploader.drawWithShader(black.buildOrThrow());
   var fitted=VideoFit.fit(WIDTH,HEIGHT,0,frame.aspect());
   float x=(float)fitted.width()/2,y=(float)fitted.height()/2;
   RenderSystem.setShader(GameRenderer::getPositionTexColorShader);RenderSystem.setShaderTexture(0,texture);StreamTexture.bind(texture);
   var q=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
   q.addVertex(m,-x,-y,-.202f).setUv(frame.u1(),frame.v1()).setColor(255,255,255,255);
   q.addVertex(m,x,-y,-.202f).setUv(frame.u0(),frame.v1()).setColor(255,255,255,255);
   q.addVertex(m,x,y,-.202f).setUv(frame.u0(),frame.v0()).setColor(255,255,255,255);
   q.addVertex(m,-x,y,-.202f).setUv(frame.u1(),frame.v0()).setColor(255,255,255,255);BufferUploader.drawWithShader(q.buildOrThrow());
  }finally{
   pose.popPose();RenderSystem.activeTexture(GL13.GL_TEXTURE0);GL13.glActiveTexture(GL13.GL_TEXTURE0);StreamTexture.bind(binding);
   RenderSystem.setShaderTexture(0,shaderTexture);if(shader!=null)RenderSystem.setShader(()->shader);
   RenderSystem.setShaderColor(color[0],color[1],color[2],color[3]);
   if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
   if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
   if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
   RenderSystem.activeTexture(active);GL13.glActiveTexture(active);
  }
 }
}
