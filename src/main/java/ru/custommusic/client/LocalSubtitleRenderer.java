package ru.custommusic.client;
import java.util.*;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import ru.custommusic.DisplayEntity;
/** Minecraft literal font drawing over the actual fitted video geometry; never HTML or browser script. */
final class LocalSubtitleRenderer {
 private LocalSubtitleRenderer(){}
 static void draw(DisplayEntity display,PoseStack pose,MultiBufferSource buffers,double cx,double cy,double width,double height,float depth){
  var source=LocalSubtitleClient.lines(display);if(source.isEmpty()||width<=0||height<=0||display.brightness<=0)return;
  var font=Minecraft.getInstance().font;float scale=(float)(height/90d*LocalSubtitleClient.percent(display)/100d);
  if(!Float.isFinite(scale)||scale<=0)return;
  int limit=Math.max(1,(int)(width*.9/scale));var lines=new ArrayList<FormattedCharSequence>();
  for(var row:source){for(var text:font.split(Component.literal(row),limit)){if(lines.size()==6)break;lines.add(text);}if(lines.size()==6)break;}
  if(lines.isEmpty())return;
  int lineHeight=font.lineHeight+1;double margin=height*.065;
  double anchor=LocalSubtitleClient.top(display)?cy+height/2-margin:cy-height/2+margin+lineHeight*lines.size()*scale;
  int brightness=Math.clamp(display.brightness*255/100,0,255);int color=0xff000000|brightness*0x010101;
  pose.pushPose();pose.translate(cx,anchor,depth);pose.scale(-scale,-scale,scale);
  for(int i=0;i<lines.size();i++){var line=lines.get(i);font.drawInBatch(line,-font.width(line)/2f,i*lineHeight,color,false,pose.last().pose(),buffers,Font.DisplayMode.NORMAL,0xb0000000,15728880);}
  if(buffers instanceof MultiBufferSource.BufferSource b)b.endBatch();pose.popPose();
 }
}
