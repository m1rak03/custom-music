package ru.custommusic.client;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.Direction;
import ru.custommusic.*;
import ru.custommusic.console.ConsoleFrame;
/** Original actual game output on all existing TV/monitor types. Horizontal runs minimize geometry. */
final class GameConsoleDisplay {
 static boolean draw(DisplayEntity e,PoseStack pose,MultiBufferSource buffers){
  var frame=e.consoleFrame();var mc=Minecraft.getInstance();if(frame==null||!DisplayVisualPolicy.content(e.enabled,e.brightness,mc.player!=null&&e.canView(mc.player)))return false;
  var t=DisplayType.of(e.getBlockState());boolean old=t==DisplayType.OLD||t==DisplayType.CHANNELS;
  double w=old?.75:t.width-.125,h=old?.5625:t.height-.125,cy=old?.53125:.25+t.height/2;
  drawFrame(frame,e.getBlockState().getValue(DisplayBlock.FACING),w,h,cy,old?-.380f:-.130f,e.brightness,e.aspect,pose,buffers);return true;
 }
 static void drawFrame(ConsoleFrame frame,Direction facing,double w,double h,double cy,float depth,int brightness,PoseStack pose,MultiBufferSource buffers){
  drawFrame(frame,facing,w,h,cy,depth,brightness,0,pose,buffers);
 }
 // Dedicated R4 monitor retains the original Auto overload; ordinary TV/display uses its real aspect.
 static void drawFrame(ConsoleFrame frame,Direction facing,double w,double h,double cy,float depth,int brightness,int aspect,PoseStack pose,MultiBufferSource buffers){
  var size=DisplayVisualPolicy.consoleFit(w,h,aspect);float ww=(float)size.width(),hh=(float)size.height(),ox=-ww/2,oy=hh/2;
  pose.pushPose();pose.translate(.5,0,.5);
  pose.mulPose(Axis.YP.rotationDegrees(switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
  pose.translate(0,cy,depth);var m=pose.last().pose();var q=buffers.getBuffer(RenderType.textBackground());
  // Black physical letterbox; never let the idle monitor texture shine through.
  float hw=(float)w/2,hh0=(float)h/2;
  q.addVertex(m,-hw,-hh0,.001f).setColor(4,5,7,255).setLight(15728880);q.addVertex(m,-hw,hh0,.001f).setColor(4,5,7,255).setLight(15728880);
  q.addVertex(m,hw,hh0,.001f).setColor(4,5,7,255).setLight(15728880);q.addVertex(m,hw,-hh0,.001f).setColor(4,5,7,255).setLight(15728880);
  for(int y=0;y<ConsoleFrame.H;y++)for(int x=0;x<ConsoleFrame.W;){
   int px=frame.get(x,y),end=x+1;while(end<ConsoleFrame.W&&frame.get(end,y)==px)end++;
   int rgb=DisplayVisualPolicy.dim(ConsoleFrame.PALETTE[px],brightness),r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
   float x0=ox+(ConsoleFrame.W-end)*ww/ConsoleFrame.W,x1=ox+(ConsoleFrame.W-x)*ww/ConsoleFrame.W,y0=oy-(y+1)*hh/ConsoleFrame.H,y1=oy-y*hh/ConsoleFrame.H;
   q.addVertex(m,x0,y0,0).setColor(r,g,b,255).setLight(15728880);q.addVertex(m,x0,y1,0).setColor(r,g,b,255).setLight(15728880);
   q.addVertex(m,x1,y1,0).setColor(r,g,b,255).setLight(15728880);q.addVertex(m,x1,y0,0).setColor(r,g,b,255).setLight(15728880);x=end;
  }
  pose.popPose();
 }
}
