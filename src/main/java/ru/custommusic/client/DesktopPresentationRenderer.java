package ru.custommusic.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.network.chat.Component;
import ru.custommusic.DesktopLayout;
import ru.custommusic.DesktopPresentation;
import ru.custommusic.DisplayEntity;
import ru.custommusic.client.DisplayVisualPolicy.DesktopFallbackTone;
import static ru.custommusic.client.DisplayVisualPolicy.DesktopFallbackTone.*;

/** A public low-bandwidth desktop layout, not a capture of private CEF frames. */
public final class DesktopPresentationRenderer {
 private DesktopPresentationRenderer(){}
 public static void draw(DisplayEntity display,PoseStack pose,MultiBufferSource buffers,
                         double x,double y,double width,double height,float depth){
  var player=Minecraft.getInstance().player;
  if(!DisplayVisualPolicy.content(display.enabled,display.brightness,player!=null&&display.canView(player))||display.presentedApp<0||!DesktopPresentation.valid(display.presentedApp))return;
  var font=Minecraft.getInstance().font;
  var key=appKey(display.presentedApp);
  var heading=Component.translatable("relay.custommusic.waiting");
  var title=DesktopRelayClient.receiverDetails(display.computerId);
  var message=Component.literal(display.presentedLine);
  var detail=Component.translatable("presentation.custommusic."+(display.presentedDetail.isEmpty()?"standby":display.presentedDetail));
  float scale=(float)Math.min(width/240d,height/90d);
  if(scale<=0)return;
  pose.pushPose();pose.translate(x,y+height*.32,depth);pose.scale(-scale,-scale,scale);
  drawCentered(font,heading,pose,buffers,-24,DisplayVisualPolicy.dim(0xffa2c39c,display.brightness));
  int lineIndex=0;for(var line:font.split(title,220)){if(lineIndex==3)break;font.drawInBatch(line,-font.width(line)/2f,-8+lineIndex++*11,DisplayVisualPolicy.dim(0xfff6ecd2,display.brightness),false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,15728880);}
  if(!display.presentedLine.isBlank())drawCentered(font,message,pose,buffers,8,DisplayVisualPolicy.dim(0xffffffff,display.brightness));

  pose.popPose();
  if(buffers instanceof MultiBufferSource.BufferSource b)b.endBatch();
 }
 private static void drawWindows(DisplayEntity display,java.util.List<DesktopLayout.Window> windows,PoseStack pose,
                                 MultiBufferSource buffers,double x,double y,double width,double height,float depth){
  var font=Minecraft.getInstance().font;
  int brightness=display.brightness;
  float scale=(float)Math.min(width/256.,height/144.);
  if(scale<=0)return;
  if(buffers instanceof MultiBufferSource.BufferSource source)source.endBatch();
  pose.pushPose();pose.translate(x,y,depth);pose.scale(-scale,-scale,scale);
  RenderSystem.setShader(GameRenderer::getPositionColorShader);
  var quads=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION_COLOR);
  rect(quads,pose,-128,-72,128,72,BACKDROP,brightness,0.001f);
  rect(quads,pose,-128,-72,128,-60,BAR,brightness,0.0005f);
  rect(quads,pose,-128,60,128,72,BAR,brightness,0.0005f);
  int windowLayer=0;
  for(var w:windows){
   float left=-120+w.x()*.24f,top=-56+w.y()*.108f;
   float right=left+w.width()*.24f,bottom=top+w.height()*.108f;
   if(w.minimized())continue;
   float z=-0.0004f-windowLayer++*0.0003f;
   rect(quads,pose,left,top,right,bottom,WINDOW_BODY,brightness,z);
   rect(quads,pose,left+1,top+1,right-1,Math.min(bottom,top+12),w.app()==display.presentedApp?ACTIVE_TITLE:INACTIVE_TITLE,brightness,z-.0001f);
   if(bottom-top>14&&right-left>10)rect(quads,pose,left+2,top+13,right-2,bottom-2,WINDOW_CONTENT,brightness,z-.0001f);
  }
  BufferUploader.drawWithShader(quads.buildOrThrow());
  // Text remains just in front of the geometry, but behind any closer world surface.
  pose.translate(0,0,-.0035f);
  text(font,Component.translatable("presentation.custommusic.desktop_title"),-119,-69,DESKTOP_LABEL,brightness,pose,buffers,230);
  for(var w:windows){
   float left=-120+w.x()*.24f,top=-56+w.y()*.108f;
   float right=left+w.width()*.24f,bottom=top+w.height()*.108f;
   if(w.minimized())continue;
   float available=right-left-5;
   if(available>11)text(font,Component.translatable(appKey(w.app())),left+3,top+2,APP_LABEL,brightness,pose,buffers,(int)available);
   if(bottom-top>37&&available>18&&w.app()==DesktopPresentation.MUSIC){
    String title=display.presentedApp==DesktopPresentation.MUSIC?display.presentedLine:"";
    if(!title.isBlank())text(font,Component.literal(title),left+3,top+18,MUSIC_LABEL,brightness,pose,buffers,(int)available);
    if(display.presentedApp==DesktopPresentation.MUSIC)text(font,Component.translatable("presentation.custommusic."+(display.presentedDetail.isEmpty()?"standby":display.presentedDetail)),left+3,top+30,MUSIC_DETAIL,brightness,pose,buffers,(int)available);
   }
  }
  float dock=-120;
  for(var w:windows){
   text(font,Component.translatable(appKey(w.app())),dock,62,w.minimized()?MINIMIZED_DOCK:ACTIVE_DOCK,brightness,pose,buffers,42);
   dock+=49;
  }
  pose.popPose();
  if(buffers instanceof MultiBufferSource.BufferSource source)source.endBatch();
 }
 private static void rect(BufferBuilder b,PoseStack pose,float x0,float y0,float x1,float y1,DesktopFallbackTone tone,int brightness,float z){
  var m=pose.last().pose();int argb=tone.at(brightness);int r=argb>>16&255,g=argb>>8&255,blue=argb&255;
  b.addVertex(m,x0,y0,z).setColor(r,g,blue,255);
  b.addVertex(m,x1,y0,z).setColor(r,g,blue,255);
  b.addVertex(m,x1,y1,z).setColor(r,g,blue,255);
  b.addVertex(m,x0,y1,z).setColor(r,g,blue,255);
 }
 private static String appKey(int app){return switch(app){
  case DesktopPresentation.BROWSER->"computer.custommusic.app.browser";
  case DesktopPresentation.MUSIC->"computer.custommusic.app.music";
  case DesktopPresentation.DEVICES->"computer.custommusic.app.devices";
  case DesktopPresentation.VIDEO->"computer.custommusic.app.video";
  case DesktopPresentation.FILES->"computer.custommusic.app.files";
  default->"computer.custommusic.app.settings";
 };}
 private static void text(Font font,Component text,float x,float y,DesktopFallbackTone tone,int brightness,PoseStack pose,MultiBufferSource buffers,int maxWidth){
  if(maxWidth<2)return;
  String clipped=font.plainSubstrByWidth(text.getString(),maxWidth);
  font.drawInBatch(clipped,x,y,tone.at(brightness),false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,15728880);
 }
 private static void drawCentered(Font font,Component text,PoseStack pose,MultiBufferSource buffers,int y,int color){
  font.drawInBatch(text,-font.width(text)/2f,y,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,15728880);
 }
}
