package ru.custommusic.client;
import ru.custommusic.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.core.Direction;
public final class DisplayRenderer implements BlockEntityRenderer<DisplayEntity> {
 public static long videoDraws,blackDraws;
 public DisplayRenderer(BlockEntityRendererProvider.Context context){}
 public void render(DisplayEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
  DisplayPhysicalRenderer.draw(e,partial,pose,buffers,light,overlay);
  var player=net.minecraft.client.Minecraft.getInstance().player;
  boolean show=DisplayVisualPolicy.content(e.enabled,e.brightness,player!=null&&e.canView(player));
  if(show&&e.cinemaNotice.phase(e)!=0){var t=DisplayType.of(e.getBlockState());boolean small=t==DisplayType.OLD||t==DisplayType.CHANNELS;
   CinemaWaitingCard.draw(e,e.getBlockState().getValue(DisplayBlock.FACING),pose,buffers,.5,0,.5,0,small?.53125:.25+t.height/2,small?.75:t.width-.125,small?.5625:t.height-.125,small?-.379f:-.129f);return;}
  if(show&&GameConsoleDisplay.draw(e,pose,buffers))return;
  if(buffers instanceof MultiBufferSource.BufferSource b)b.endBatch();int oldActive=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE);RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);int oldBinding=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);float[] oldColor=RenderSystem.getShaderColor().clone();RenderSystem.setShaderColor(1,1,1,1);RenderSystem.bindTexture(0);
  if(show&&e.presentedApp>=0)DesktopRelayClient.observe(e);
  var type=DisplayType.of(e.getBlockState());boolean old=type==DisplayType.OLD||type==DisplayType.CHANNELS;float depth=old?-.377f:-.127f;var session=show?VideoSessions.forDisplay(e):null;
  int texture=session==null?0:session.browser.browserTextureId();var frame=session==null?null:session.frame;int relay=show?DesktopRelayClient.textureFor(e):0;if(relay>0&&!(texture>0&&frame!=null&&frame.valid()&&DesktopRelayClient.isPublishing(e.computerId))){texture=relay;frame=new VideoSessions.Frame(0,0,1,1,16d/9);}
  pose.pushPose();pose.translate(.5,0,.5);Direction face=e.getBlockState().getValue(DisplayBlock.FACING);pose.mulPose(Axis.YP.rotationDegrees(switch(face){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
  double w=old?.75:type.width-.125,h=old?.5625:type.height-.125,cy=old?.53125:.25+type.height/2;
  var matrix=pose.last().pose();int oldTexture=RenderSystem.getShaderTexture(0);var oldShader=RenderSystem.getShader();
  RenderSystem.disableCull();RenderSystem.enableDepthTest();RenderSystem.disableBlend();
  RenderSystem.setShader(GameRenderer::getPositionColorShader);var black=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
  black.addVertex(matrix,(float)-w/2,(float)(cy-h/2),depth).setColor(4,5,7,255);black.addVertex(matrix,(float)w/2,(float)(cy-h/2),depth).setColor(4,5,7,255);black.addVertex(matrix,(float)w/2,(float)(cy+h/2),depth).setColor(4,5,7,255);black.addVertex(matrix,(float)-w/2,(float)(cy+h/2),depth).setColor(4,5,7,255);BufferUploader.drawWithShader(black.buildOrThrow());
  int localPreview=!show||texture>0?0:DesktopLocalCapture.textureFor(e);
  if(show&&localPreview==0&&texture==0)localPreview=DesktopRelayClient.textureFor(e);
  if(texture>0&&frame!=null&&frame.valid()){
   var size=VideoFit.fit(w,h,e.aspect,frame.aspect());float x=(float)size.width()/2,y=(float)size.height()/2;int brightness=(int)(255*e.brightness/100f);
   RenderSystem.setShader(GameRenderer::getPositionTexColorShader);RenderSystem.setShaderTexture(0,texture);StreamTexture.bind(texture);var q=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
   q.addVertex(matrix,-x,(float)cy-y,depth-.001f).setUv(frame.u1(),frame.v1()).setColor(brightness,brightness,brightness,255);q.addVertex(matrix,x,(float)cy-y,depth-.001f).setUv(frame.u0(),frame.v1()).setColor(brightness,brightness,brightness,255);q.addVertex(matrix,x,(float)cy+y,depth-.001f).setUv(frame.u0(),frame.v0()).setColor(brightness,brightness,brightness,255);q.addVertex(matrix,-x,(float)cy+y,depth-.001f).setUv(frame.u1(),frame.v0()).setColor(brightness,brightness,brightness,255);BufferUploader.drawWithShader(q.buildOrThrow());videoDraws++;LocalSubtitleRenderer.draw(e,pose,buffers,0,cy,size.width(),size.height(),depth-.004f);
  }else if(localPreview>0){
   var size=VideoFit.fit(w,h,e.aspect,16d/9);float x=(float)size.width()/2,y=(float)size.height()/2;
   int brightness=(int)(255*e.brightness/100f);
   RenderSystem.setShader(GameRenderer::getPositionTexColorShader);RenderSystem.setShaderTexture(0,localPreview);StreamTexture.bind(localPreview);
   var q=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
   q.addVertex(matrix,-x,(float)cy-y,depth-.001f).setUv(1,1).setColor(brightness,brightness,brightness,255);
   q.addVertex(matrix,x,(float)cy-y,depth-.001f).setUv(0,1).setColor(brightness,brightness,brightness,255);
   q.addVertex(matrix,x,(float)cy+y,depth-.001f).setUv(0,0).setColor(brightness,brightness,brightness,255);
   q.addVertex(matrix,-x,(float)cy+y,depth-.001f).setUv(1,0).setColor(brightness,brightness,brightness,255);
   BufferUploader.drawWithShader(q.buildOrThrow());
  }else blackDraws++;
  if(show&&!e.hasSharedVideo()&&e.presentedApp>=DesktopPresentation.BROWSER&&(!e.presentedLayout.isEmpty()||e.presentedApp>DesktopPresentation.BROWSER)&&!(texture>0&&frame!=null&&frame.valid())&&localPreview==0)
   {var fitted=DisplayVisualPolicy.consoleFit(w,h,e.aspect);DesktopPresentationRenderer.draw(e,pose,buffers,0,cy,fitted.width(),fitted.height(),depth-.004f);}
  StreamTexture.bind(oldBinding);RenderSystem.activeTexture(oldActive);org.lwjgl.opengl.GL13.glActiveTexture(oldActive);RenderSystem.setShaderColor(oldColor[0],oldColor[1],oldColor[2],oldColor[3]);RenderSystem.setShaderTexture(0,oldTexture);if(oldShader!=null)RenderSystem.setShader(()->oldShader);RenderSystem.enableCull();pose.popPose();
 }
 public boolean shouldRenderOffScreen(DisplayEntity e){return true;}public int getViewDistance(){return 96;}
}
