package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;

/** Light Copper Workshop window chrome; desktop user themes and wallpaper remain separately owned. */
final class DesktopUi {
 static final int INK=CopperUiPalette.LIGHT_INK,MUTED=CopperUiPalette.LIGHT_MUTED;
 static final int ACCENT=CopperUiPalette.LIGHT_COPPER,COPPER=ACCENT,SURFACE=CopperUiPalette.LIGHT_SURFACE,BORDER=CopperUiPalette.LIGHT_BORDER;
 static void box(GuiGraphics g,int x,int y,int w,int h,int color){
  if(w<4||h<4)return;
  g.fill(x+1,y,x+w-1,y+h,color);g.fill(x,y+1,x+w,y+h-1,color);
 }
 static void panel(GuiGraphics g,int x,int y,int w,int h,int color){
  if(w<6||h<6)return;
  box(g,x,y,w,h,BORDER);box(g,x+1,y+1,w-2,h-2,color);
 }
}
