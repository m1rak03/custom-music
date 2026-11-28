package ru.custommusic.client;
import net.minecraft.client.gui.GuiGraphics;
/** Small pixel corners, quiet borders and generous spacing; no web or native UI dependency. */
final class DesktopUi {
 static final int INK=0xff263447,MUTED=0xff63738a,ACCENT=0xff397c91,SURFACE=0xfff4f6f9,BORDER=0xffcdd5df;
 static void box(GuiGraphics g,int x,int y,int w,int h,int color){if(w<4||h<4)return;g.fill(x+2,y,x+w-2,y+h,color);g.fill(x,y+2,x+w,y+h-2,color);g.fill(x+1,y+1,x+w-1,y+h-1,color);}
 static void panel(GuiGraphics g,int x,int y,int w,int h,int color){box(g,x+1,y+2,w,h,0x30102030);box(g,x,y,w,h,BORDER);box(g,x+1,y+1,w-2,h-2,color);}
}
