package ru.custommusic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import java.util.function.BooleanSupplier;

/** Pixel panels shared by the mod's screens; all dimensions are GUI pixels. */
public final class StudioUi {
    public static final int INK=0xfff1e6cf, MUTED=0xffa9ad98, COPPER=0xffd5a171;
    public static final int GREEN=0xff9ac389, RED=0xffd58b78, DARK=0xff171d1b;
    public static final int PANEL=0xff29332e, OUTLINE=0xff5c6a59;
    private StudioUi() {}
    public static void frame(GuiGraphics g,int x,int y,int w,int h) {
        g.fill(x+3,y+4,x+w+3,y+h+4,0x70000000);
        g.fill(x,y,x+w,y+h,0xff171511);
        g.fill(x+1,y+1,x+w-1,y+h-1,0xffa27650);
        g.fill(x+2,y+2,x+w-2,y+h-2,0xff60422e);
        g.fill(x+5,y+5,x+w-5,y+h-5,0xff202823);
        g.fill(x+6,y+5,x+w-6,y+18,0xff344132);
        g.fill(x+6,y+18,x+w-6,y+19,0xff8f7754);
        for(int dx:new int[]{2,w-5}) for(int dy:new int[]{2,h-5}) {
            g.fill(x+dx,y+dy,x+dx+3,y+dy+3,0xff32291e);
            g.fill(x+dx,y+dy,x+dx+2,y+dy+1,0xffd7b384);
        }
    }
    public static void panel(GuiGraphics g,int x,int y,int w,int h) {
        g.fill(x,y,x+w,y+h,0xff0e1512);
        g.fill(x+1,y+1,x+w-1,y+h-1,PANEL);
        g.fill(x+1,y+1,x+w-1,y+2,0xff42503d);
    }
    public static void slot(GuiGraphics g,int x,int y,boolean selected) {
        g.fill(x-1,y-1,x+17,y+17,selected?COPPER:OUTLINE);
        g.fill(x,y,x+16,y+16,0xff0d1511);
        g.fill(x+1,y+1,x+15,y+2,0xff080d0a);
        g.fill(x+1,y+15,x+15,y+16,0xff384638);
    }
    public static void lamp(GuiGraphics g,int x,int y,int color) {
        g.fill(x-1,y-1,x+4,y+4,0xff0b100c);g.fill(x,y,x+3,y+3,color);g.fill(x,y,x+1,y+1,0xfff4e8cc);
    }
    public static void centered(GuiGraphics g,Font font,String value,int center,int y,int color) {
        g.drawString(font,value,center-font.width(value)/2,y,color,false);
    }
    public static void progress(GuiGraphics g,int x,int y,int width,double fraction,int color) {
        g.fill(x,y,x+width,y+3,0xff0e1511);g.fill(x,y,x+(int)Math.round(Math.clamp(fraction,0,1)*width),y+3,color);
    }
    public static void arrow(GuiGraphics g,int x,int y,int color) {
        g.fill(x,y+3,x+15,y+6,color);for(int i=0;i<5;i++)g.fill(x+11+i,y+i,x+12+i,y+9-i,color);
    }
    public static void slider(GuiGraphics g,int x,int y,int width,int height,double value,String label,boolean focused,int color) {
        panel(g,x,y,width,height);
        if(focused){g.fill(x,y,x+width,y+1,color);g.fill(x,y+height-1,x+width,y+height,color);}
        centered(g,Minecraft.getInstance().font,label,x+width/2,y+2,INK);
        int end=x+4+(int)Math.round(Math.clamp(value,0,1)*(width-8));
        g.fill(x+4,y+height-5,x+width-4,y+height-3,0xff0c130f);g.fill(x+4,y+height-5,end,y+height-3,color);
        g.fill(end-2,y+height-7,end+3,y+height-1,0xff6b4c32);g.fill(end-1,y+height-7,end+2,y+height-2,COPPER);
    }
    public static final class ActionButton extends Button {
        private final boolean prominent,leftAligned;
        private final BooleanSupplier selected;
        public ActionButton(int x,int y,int w,int h,String label,Runnable action){this(x,y,w,h,label,action,false,false,()->false);}
        public ActionButton(int x,int y,int w,int h,String label,Runnable action,boolean prominent,boolean leftAligned,BooleanSupplier selected) {
            super(x,y,w,h,Component.literal(label),b->action.run(),DEFAULT_NARRATION);
            this.prominent=prominent;this.leftAligned=leftAligned;this.selected=selected;
        }
        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial) {
            boolean marked=selected.getAsBoolean(),hover=isHoveredOrFocused();
            int border=!active?0xff3d463b:marked||hover?COPPER:prominent?0xffa38351:OUTLINE;
            int body=!active?0xff252d26:marked?0xff67543b:hover?0xff4d5b43:prominent?0xff465a39:0xff34412f;
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            g.fill(x,y,x+w,y+h,0xff10150f);g.fill(x+1,y+1,x+w-1,y+h-1,border);g.fill(x+2,y+2,x+w-2,y+h-2,body);
            if(h>14)g.fill(x+2,y+2,x+w-2,y+3,active?0xff7b875e:0xff3d4638);
            Font font=Minecraft.getInstance().font;
            String text=font.plainSubstrByWidth(getMessage().getString(),w-(leftAligned?14:6));
            int tx=leftAligned?x+7:x+(w-font.width(text))/2;
            g.drawString(font,text,tx,y+(h-8)/2,active?INK:0xff79836f,false);
        }
    }
}
