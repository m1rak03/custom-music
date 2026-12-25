package ru.custommusic.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** Per-frame hit regions for clipped read-only text, with tooltips in unscaled screen pixels. */
final class MediaReadoutTips {
    private final Font font;private final int mx,my;private Component tip;
    MediaReadoutTips(Font font,int mx,int my){this.font=font;this.mx=mx;this.my=my;}
    void line(Component c,int x,int y,int w){if(c!=null&&font.width(c)>w)hit(c,x,y,w,10);}
    void wrap(Component c,int x,int y,int w,int rows){if(c!=null&&font.split(c,w).size()>rows)hit(c,x,y,w,rows*9);}
    private void hit(Component c,int x,int y,int w,int h){if(mx>=x&&mx<x+w&&my>=y&&my<y+h)tip=c;}
    boolean render(GuiGraphics g,int x,int y){if(tip==null)return false;g.renderTooltip(font,tip,x,y);return true;}
}
