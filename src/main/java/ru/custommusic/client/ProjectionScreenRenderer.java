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
public final class ProjectionScreenRenderer implements BlockEntityRenderer<ProjectionScreenEntity> {
 public static long movieDraws,splashDraws;
 private static final ResourceLocation BLANK=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"textures/block/cinema_blank.png");
 private static final ResourceLocation SPLASH=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"textures/block/cinema_splash.png");
 public ProjectionScreenRenderer(BlockEntityRendererProvider.Context context){}
 public void render(ProjectionScreenEntity e,float partial,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
  WallMarksRenderer.grid(e,partial,pose,buffers,light,overlay);
  if(!e.controller())return; // All other tiles do no texture, video, topology or projection work.
  var mc=Minecraft.getInstance();ProjectorEntity projector=e.projector!=null&&e.getLevel().hasChunkAt(e.projector)&&e.getLevel().getBlockEntity(e.projector) instanceof ProjectorEntity p&&p.enabled?p:null;
  if(projector!=null&&projector.cinemaNotice.phase(projector)!=0){
   CinemaWaitingCard.draw(projector,e.getBlockState().getValue(ProjectionScreenBlock.FACING),pose,buffers,.5,.5,.5,(1-e.width)/2d,(e.height-1)/2d,e.width,e.height,-.039f);return;}
  if(projector!=null&&projector.presentedApp>=0)DesktopRelayClient.observe(projector);
  var session=projector==null?null:VideoSessions.forDisplay(projector);var frame=session==null?null:session.frame;int texture=session==null?0:session.browser.browserTextureId();int relay=projector==null?0:DesktopRelayClient.textureFor(projector);if(relay>0&&!(texture>0&&frame!=null&&frame.valid()&&DesktopRelayClient.isPublishing(projector.computerId))){texture=relay;frame=new VideoSessions.Frame(0,0,1,1,16d/9);}boolean signal=texture>0&&frame!=null&&frame.valid();
  if(buffers instanceof MultiBufferSource.BufferSource b)b.endBatch();int oldActive=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL13.GL_ACTIVE_TEXTURE);RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);org.lwjgl.opengl.GL13.glActiveTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);int oldBinding=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);float[] oldColor=RenderSystem.getShaderColor().clone();RenderSystem.setShaderColor(1,1,1,1);RenderSystem.bindTexture(0);int oldTexture=RenderSystem.getShaderTexture(0);var oldShader=RenderSystem.getShader();
  pose.pushPose();pose.translate(.5,.5,.5);var facing=e.getBlockState().getValue(ProjectionScreenBlock.FACING);pose.mulPose(Axis.YP.rotationDegrees(switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
  RenderSystem.disableCull();RenderSystem.enableDepthTest();RenderSystem.disableBlend();RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
  boolean presentation=projector!=null&&!projector.hasSharedVideo()&&projector.presentedApp>=DesktopPresentation.BROWSER&&(!projector.presentedLayout.isEmpty()||projector.presentedApp>DesktopPresentation.BROWSER);
  int localPreview=!signal&&presentation?DesktopLocalCapture.textureFor(projector):0;
  if(localPreview==0&&!signal&&presentation)localPreview=DesktopRelayClient.textureFor(projector);
  if(signal||presentation){RenderSystem.setShader(GameRenderer::getPositionColorShader);var m=pose.last().pose();var background=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);background.addVertex(m,.5f-e.width,-.5f,-.035f).setColor(4,5,7,255);background.addVertex(m,.5f,-.5f,-.035f).setColor(4,5,7,255);background.addVertex(m,.5f,e.height-.5f,-.035f).setColor(4,5,7,255);background.addVertex(m,.5f-e.width,e.height-.5f,-.035f).setColor(4,5,7,255);BufferUploader.drawWithShader(background.buildOrThrow());RenderSystem.setShader(GameRenderer::getPositionTexColorShader);}else{RenderSystem.setShaderTexture(0,SPLASH);quad(pose,.5-e.width,-.5,.5,e.height-.5,1,0,0,1,255,-.035f);}
  if(signal){var r=ProjectionLayout.fit(e.width,e.height,projector.aspect,projector.scale,projector.offsetX,projector.offsetY,frame);if(r.visible()){RenderSystem.setShaderTexture(0,texture);StreamTexture.bind(texture);quad(pose,r.x0(),r.y0(),r.x1(),r.y1(),r.uAtMin(),r.uAtMax(),r.vTop(),r.vBottom(),(int)(255*projector.brightness/100f),-.036f);LocalSubtitleRenderer.draw(projector,pose,buffers,(r.x0()+r.x1())/2d,(r.y0()+r.y1())/2d,r.x1()-r.x0(),r.y1()-r.y0(),-.039f);}movieDraws++;
  }else if(localPreview>0){
   var preview=new VideoSessions.Frame(0,0,1,1,16d/9);
   var r=ProjectionLayout.fit(e.width,e.height,projector.aspect,projector.scale,projector.offsetX,projector.offsetY,preview);
   if(r.visible()){RenderSystem.setShaderTexture(0,localPreview);StreamTexture.bind(localPreview);quad(pose,r.x0(),r.y0(),r.x1(),r.y1(),r.uAtMin(),r.uAtMax(),r.vTop(),r.vBottom(),(int)(255*projector.brightness/100f),-.036f);}
  }else if(presentation&&projector.presentedApp!=DesktopPresentation.VIDEO){
   DesktopPresentationRenderer.draw(projector,pose,buffers,(1-e.width)/2d,(e.height-1)/2d,e.width,e.height,-.038f);
  }else{
   splashDraws++;
   var message=presentation&&projector.computerId!=null
       ?(DesktopRelayClient.isPublishing(projector.computerId)?DesktopRelayClient.details():DesktopRelayClient.receiverDetails(projector.computerId))
       :Component.translatable("projector.custommusic.no_signal");
   pose.pushPose();pose.translate((1-e.width)/2d,(e.height-1)/2d,-.037);
   float factor=(float)Math.min(e.width*.8/Math.max(1,mc.font.width(message)),e.height/24d);
   pose.scale(-factor,-factor,factor);mc.font.drawInBatch(message,-mc.font.width(message)/2f,-4,0xffffffff,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,15728880);if(buffers instanceof MultiBufferSource.BufferSource b)b.endBatch();pose.popPose();
  }
  StreamTexture.bind(oldBinding);RenderSystem.activeTexture(oldActive);org.lwjgl.opengl.GL13.glActiveTexture(oldActive);RenderSystem.setShaderColor(oldColor[0],oldColor[1],oldColor[2],oldColor[3]);RenderSystem.setShaderTexture(0,oldTexture);if(oldShader!=null)RenderSystem.setShader(()->oldShader);RenderSystem.enableCull();pose.popPose();
 }
 private static void quad(PoseStack pose,double x0,double y0,double x1,double y1,float uMin,float uMax,float vTop,float vBottom,int color,float z){var m=pose.last().pose();var q=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_TEX_COLOR);q.addVertex(m,(float)x0,(float)y0,z).setUv(uMin,vBottom).setColor(color,color,color,255);q.addVertex(m,(float)x1,(float)y0,z).setUv(uMax,vBottom).setColor(color,color,color,255);q.addVertex(m,(float)x1,(float)y1,z).setUv(uMax,vTop).setColor(color,color,color,255);q.addVertex(m,(float)x0,(float)y1,z).setUv(uMin,vTop).setColor(color,color,color,255);BufferUploader.drawWithShader(q.buildOrThrow());}
 public boolean shouldRenderOffScreen(ProjectionScreenEntity e){return e.controller();}public int getViewDistance(){return 128;}
}
