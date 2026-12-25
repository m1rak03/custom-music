package ru.custommusic.client;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.*;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;
/** Pure text/geometry. Returning here before a video session or relay is observed is intentional. */
final class CinemaWaitingCard {
 private CinemaWaitingCard(){}
 static Component line(int phase,long due,long now){
  if(phase==2)return Component.translatable("cinema.custommusic.schedule_ready");
  int m=CinemaShowClock.remainingMinutes(due,now);
  return Component.translatable("cinema.custommusic.schedule_wait",String.format(java.util.Locale.ROOT,"%02d:%02d",m/60,m%60));
 }
 static void draw(DisplayEntity display,Direction facing,PoseStack pose,MultiBufferSource buffers,
                  double ox,double oy,double oz,double cx,double cy,double width,double height,float depth){
  var mc=Minecraft.getInstance();if(!DisplayVisualPolicy.content(display.enabled,display.brightness,mc.player!=null&&display.canView(mc.player)))return;
  var font=mc.font;var h=Component.translatable("cinema.custommusic.schedule");
  var message=line(display.cinemaNotice.phase(display),display.cinemaNotice.due(),display.getLevel().getDayTime());
  pose.pushPose();pose.translate(ox,oy,oz);pose.mulPose(Axis.YP.rotationDegrees(switch(facing){case EAST->-90;case SOUTH->180;case WEST->90;default->0;}));
  pose.translate(cx,cy,depth);var m=pose.last().pose();var q=buffers.getBuffer(RenderType.textBackground());float x=(float)width/2,y=(float)height/2;int bg=DisplayVisualPolicy.dim(0xff142228,display.brightness),r=bg>>16&255,g=bg>>8&255,b=bg&255;
  q.addVertex(m,-x,-y,0).setColor(r,g,b,255).setLight(15728880);q.addVertex(m,-x,y,0).setColor(r,g,b,255).setLight(15728880);q.addVertex(m,x,y,0).setColor(r,g,b,255).setLight(15728880);q.addVertex(m,x,-y,0).setColor(r,g,b,255).setLight(15728880);
  float scale=(float)Math.min(width*.85/Math.max(1,Math.max(font.width(h),font.width(message))),height/35.);
  pose.translate(0,0,-.002);pose.scale(-scale,-scale,scale);
  int color=DisplayVisualPolicy.dim(0xffffffff,display.brightness);
  font.drawInBatch(h,-font.width(h)/2f,-12,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,15728880);
  font.drawInBatch(message,-font.width(message)/2f,3,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0,15728880);pose.popPose();
 }
}
