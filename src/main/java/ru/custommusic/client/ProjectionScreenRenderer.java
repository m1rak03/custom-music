package ru.custommusic.client;

import ru.custommusic.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;

public final class ProjectionScreenRenderer implements BlockEntityRenderer<ProjectionScreenEntity> {
 public static long movieDraws,splashDraws;
 // Camera-facing depth, relative to the panel centre. The service tab on every panel
 // extends to 6.92/16; the WHOLE active canvas (letterbox included) must cover it.
 private static final float CANVAS_Z=-.080f;
 private static final float IMAGE_Z=-.081f;
 private static final float STATUS_Z=-.084f;
 private static final ResourceLocation SPLASH=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"textures/block/cinema_splash.png");
 public ProjectionScreenRenderer(BlockEntityRendererProvider.Context context){}

 /** Topology remains server-owned. A stale coordinate or replaced/wrong-facing projector is not a valid optical link. */
 private static ProjectorEntity linked(ProjectionScreenEntity e){
  var l=e.getLevel();if(l==null||e.projector==null||!l.hasChunkAt(e.projector)||!(l.getBlockEntity(e.projector) instanceof ProjectorEntity p))return null;
  boolean current=!p.isRemoved()&&p.getLevel()==l&&p.getBlockState().getBlock() instanceof ProjectorBlock;
  boolean direction=current&&p.getBlockState().getValue(ProjectorBlock.FACING)==e.getBlockState().getValue(ProjectionScreenBlock.FACING).getOpposite();
  return ProjectionPicture.linked(e.getBlockPos().asLong(),p.screen==null?null:p.screen.asLong(),current,direction,p.projection)?p:null;
 }
 public void render(ProjectionScreenEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
  if(e.getLevel()==null||e.isRemoved())return;
  WallMarksRenderer.grid(e,partial,pose,buffers,light,overlay);
  if(!e.controller())return; // one controller draws the whole physical canvas; no per-tile decoder or media access
  var mc=Minecraft.getInstance();var optical=linked(e);
  boolean show=optical!=null&&ProjectionPicture.content(true,optical.enabled,optical.brightness,mc.player!=null&&optical.canView(mc.player));
  boolean intentionallyBlack=optical!=null&&ProjectionPicture.black(true,optical.enabled,optical.brightness);
  var projector=show?optical:null;
  int bright=show?ProjectionPicture.intensity(projector.brightness):255;
  if(show&&projector.cinemaNotice.phase(projector)!=0){
   CinemaWaitingCard.draw(projector,e.getBlockState().getValue(ProjectionScreenBlock.FACING),pose,buffers,.5,.5,.5,(1-e.width)/2d,(e.height-1)/2d,e.width,e.height,STATUS_Z);return;
  }
  boolean relayReady=show&&ProjectionPicture.relay(true,projector.hasSharedVideo(),projector.route,projector.computerId!=null&&projector.computer!=null);
  if(relayReady&&projector.presentedApp>=0)DesktopRelayClient.observe(projector);
  var session=show?VideoSessions.forDisplay(projector):null;
  var frame=session==null?null:session.frame;
  int texture=session==null?0:session.browser.browserTextureId();
  int relay=relayReady?DesktopRelayClient.textureFor(projector):0;
  if(relay>0&&!(texture>0&&frame!=null&&frame.valid()&&DesktopRelayClient.isPublishing(projector.computerId))){
   texture=relay;frame=new VideoSessions.Frame(0,0,1,1,DesktopRelayClient.textureAspect(projector,relay));
  }
  boolean signal=texture>0&&frame!=null&&frame.valid();
  boolean presentation=relayReady&&projector.presentedApp>=DesktopPresentation.BROWSER&&(!projector.presentedLayout.isEmpty()||projector.presentedApp>DesktopPresentation.BROWSER);
  int localPreview=!signal&&presentation?DesktopLocalCapture.textureFor(projector):0;
  if(buffers instanceof MultiBufferSource.BufferSource b)b.endBatch();

  int oldActive=GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
  boolean oldCull=GL11.glIsEnabled(GL11.GL_CULL_FACE),oldDepth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST),oldBlend=GL11.glIsEnabled(GL11.GL_BLEND);
  RenderSystem.activeTexture(GL13.GL_TEXTURE0);GL13.glActiveTexture(GL13.GL_TEXTURE0);
  int oldBinding=GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D),oldTexture=RenderSystem.getShaderTexture(0);
  float[] oldColor=RenderSystem.getShaderColor().clone();var oldShader=RenderSystem.getShader();
  pose.pushPose();
  try{
   RenderSystem.setShaderColor(1,1,1,1);RenderSystem.bindTexture(0);
   pose.translate(.5,.5,.5);var facing=e.getBlockState().getValue(ProjectionScreenBlock.FACING);
   pose.mulPose(Axis.YP.rotationDegrees(switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
   RenderSystem.disableCull();RenderSystem.enableDepthTest();RenderSystem.disableBlend();
   if(signal||presentation||intentionallyBlack)blackCanvas(e,pose);
   else{
    RenderSystem.setShader(GameRenderer::getPositionTexColorShader);RenderSystem.setShaderTexture(0,SPLASH);
    quad(pose,.5-e.width,-.5,.5,e.height-.5,1,0,0,1,bright,-.035f);
   }
   if(intentionallyBlack)return; // Don't draw a status line over a deliberately dark canvas.
   if(signal){
    var r=ProjectionLayout.fit(e.width,e.height,projector.aspect,projector.scale,projector.offsetX,projector.offsetY,frame);
    if(r.visible()){
     RenderSystem.setShader(GameRenderer::getPositionTexColorShader);RenderSystem.setShaderTexture(0,texture);StreamTexture.bind(texture);
     quad(pose,r.x0(),r.y0(),r.x1(),r.y1(),r.uAtMin(),r.uAtMax(),r.vTop(),r.vBottom(),bright,IMAGE_Z);
     LocalSubtitleRenderer.draw(projector,pose,buffers,(r.x0()+r.x1())/2d,(r.y0()+r.y1())/2d,r.x1()-r.x0(),r.y1()-r.y0(),STATUS_Z);
     movieDraws++;
    }
   }else if(localPreview>0){
    var preview=new VideoSessions.Frame(0,0,1,1,DesktopLocalCapture.textureAspect(localPreview));
    var r=ProjectionLayout.fit(e.width,e.height,projector.aspect,projector.scale,projector.offsetX,projector.offsetY,preview);
    if(r.visible()){
     RenderSystem.setShader(GameRenderer::getPositionTexColorShader);RenderSystem.setShaderTexture(0,localPreview);StreamTexture.bind(localPreview);
     quad(pose,r.x0(),r.y0(),r.x1(),r.y1(),r.uAtMin(),r.uAtMax(),r.vTop(),r.vBottom(),bright,IMAGE_Z);
    }
   }else if(presentation&&projector.presentedApp!=DesktopPresentation.VIDEO){
    // Public fallback status card (not video pixels); no old content is retained.
    var size=VideoFit.fit(e.width,e.height,projector.aspect,16d/9);
    DesktopPresentationRenderer.draw(projector,pose,buffers,(1-e.width)/2d,(e.height-1)/2d,size.width(),size.height(),STATUS_Z);
   }else{
    splashDraws++;
    var message=presentation&&projector.computerId!=null
        ?(DesktopRelayClient.isPublishing(projector.computerId)?DesktopRelayClient.details():DesktopRelayClient.receiverDetails(projector.computerId))
        :Component.translatable("projector.custommusic.no_signal");
    pose.pushPose();try{
     pose.translate((1-e.width)/2d,(e.height-1)/2d,STATUS_Z);
     float factor=(float)Math.min(e.width*.8/Math.max(1,mc.font.width(message)),e.height/24d);
     pose.scale(-factor,-factor,factor);
     mc.font.drawInBatch(message,-mc.font.width(message)/2f,-4,0xff000000|bright*0x010101,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,15728880);
     if(buffers instanceof MultiBufferSource.BufferSource b)b.endBatch();
    }finally{pose.popPose();}
   }
  }finally{
   pose.popPose();
   // An early dark-screen return or failure must not tint, blend, cull or bind the next renderer's picture.
   RenderSystem.activeTexture(GL13.GL_TEXTURE0);GL13.glActiveTexture(GL13.GL_TEXTURE0);StreamTexture.bind(oldBinding);
   RenderSystem.setShaderTexture(0,oldTexture);if(oldShader!=null)RenderSystem.setShader(()->oldShader);
   RenderSystem.setShaderColor(oldColor[0],oldColor[1],oldColor[2],oldColor[3]);
   if(oldCull)RenderSystem.enableCull();else RenderSystem.disableCull();
   if(oldDepth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();
   if(oldBlend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
   RenderSystem.activeTexture(oldActive);GL13.glActiveTexture(oldActive);
  }
 }
 private static void blackCanvas(ProjectionScreenEntity e,PoseStack pose){
  RenderSystem.setShader(GameRenderer::getPositionColorShader);var m=pose.last().pose();var background=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
  background.addVertex(m,.5f-e.width,-.5f,CANVAS_Z).setColor(4,5,7,255);
  background.addVertex(m,.5f,-.5f,CANVAS_Z).setColor(4,5,7,255);
  background.addVertex(m,.5f,e.height-.5f,CANVAS_Z).setColor(4,5,7,255);
  background.addVertex(m,.5f-e.width,e.height-.5f,CANVAS_Z).setColor(4,5,7,255);
  BufferUploader.drawWithShader(background.buildOrThrow());
 }
 private static void quad(PoseStack pose,double x0,double y0,double x1,double y1,float uMin,float uMax,float vTop,float vBottom,int color,float z){
  var m=pose.last().pose();var q=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);
  q.addVertex(m,(float)x0,(float)y0,z).setUv(uMin,vBottom).setColor(color,color,color,255);
  q.addVertex(m,(float)x1,(float)y0,z).setUv(uMax,vBottom).setColor(color,color,color,255);
  q.addVertex(m,(float)x1,(float)y1,z).setUv(uMax,vTop).setColor(color,color,color,255);
  q.addVertex(m,(float)x0,(float)y1,z).setUv(uMin,vTop).setColor(color,color,color,255);
  BufferUploader.drawWithShader(q.buildOrThrow());
 }
 public boolean shouldRenderOffScreen(ProjectionScreenEntity e){return e.controller();}
 public int getViewDistance(){return 128;}
}
