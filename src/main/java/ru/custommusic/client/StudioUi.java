package ru.custommusic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import java.util.function.BooleanSupplier;

/** Shared graphite-and-copper device controls. Geometry is in Minecraft GUI pixels. */
public final class StudioUi {
    public static final int INK=0xffedf3f7, MUTED=0xffa9b7c5, COPPER=0xffd7a57a;
    public static final int GREEN=0xff8bc7b1, RED=0xffeea396, DARK=0xff17212b;
    public static final int PANEL=0xff273644, OUTLINE=0xff536b7e;
    private static final int SHADOW=0x65080d13, RIM=0xff101820;
    private static final int SURFACE=0xff202d39, HEADER=0xff314657, HIGHLIGHT=0xff647d90;
    private StudioUi() {}
    public static void background(GuiGraphics g,int width,int height){
        g.fill(0,0,width,height,DARK);
        g.fill(0,0,width,27,0xff233445);
        g.fill(0,26,width,27,OUTLINE);
        g.fill(0,height-34,width,height,0xff1c2a36);
    }
    /** Drop-in styled builder for the ordinary Button API used by secondary menus. */
    public static Builder button(Component label,Button.OnPress action){return new Builder(label,action);}
    public static final class Builder {
        private final Component label;private final Button.OnPress action;
        private int x,y,width=150,height=20;private Tooltip tooltip;
        private Builder(Component label,Button.OnPress action){this.label=label;this.action=action;}
        public Builder bounds(int x,int y,int width,int height){this.x=x;this.y=y;this.width=width;this.height=height;return this;}
        public Builder pos(int x,int y){this.x=x;this.y=y;return this;}
        public Builder size(int width,int height){this.width=width;this.height=height;return this;}
        public Builder width(int width){this.width=width;return this;}
        public Builder tooltip(Tooltip value){tooltip=value;return this;}
        public ActionButton build(){var button=new ActionButton(x,y,width,height,label,action,false,false,()->false);button.setTooltip(tooltip);return button;}
    }
    public static void frame(GuiGraphics g,int x,int y,int w,int h) {
        if(w<12||h<20)return;
        cutBox(g,x+2,y+3,w,h,SHADOW);
        cutBox(g,x,y,w,h,RIM);
        cutBox(g,x+1,y+1,w-2,h-2,OUTLINE);
        cutBox(g,x+2,y+2,w-4,h-4,SURFACE);
        g.fill(x+4,y+3,x+w-4,y+4,HIGHLIGHT);
        g.fill(x+5,y+5,x+w-5,y+18,HEADER);
        g.fill(x+5,y+18,x+w-5,y+19,OUTLINE);
        // Two restrained copper fasteners retain the crafted Minecraft character.
        g.fill(x+3,y+h-5,x+5,y+h-3,COPPER);
        g.fill(x+w-5,y+h-5,x+w-3,y+h-3,COPPER);
        g.fill(x+5,y+h-3,x+w-5,y+h-2,0xff15212b);
    }
    public static void panel(GuiGraphics g,int x,int y,int w,int h) {
        if(w<3||h<3)return;
        g.fill(x,y,x+w,y+h,0xff15212b);
        g.fill(x+1,y+1,x+w-1,y+h-1,PANEL);
        g.fill(x+1,y+1,x+w-1,y+2,0xff3d5365);
        g.fill(x+1,y+h-2,x+w-1,y+h-1,0xff1d2a36);
    }
    public static void slot(GuiGraphics g,int x,int y,boolean selected) {
        g.fill(x-1,y-1,x+17,y+17,selected?COPPER:OUTLINE);
        g.fill(x,y,x+16,y+16,0xff15212b);
        g.fill(x+1,y+1,x+15,y+2,0xff0e1821);
        g.fill(x+1,y+15,x+15,y+16,0xff40576b);
    }
    public static void lamp(GuiGraphics g,int x,int y,int color) {
        g.fill(x-1,y-1,x+4,y+4,RIM);g.fill(x,y,x+3,y+3,color);g.fill(x,y,x+1,y+1,0xfff3f8fa);
    }
    public static void centered(GuiGraphics g,Font font,String value,int center,int y,int color) {
        g.drawString(font,value,center-font.width(value)/2,y,color,false);
    }
    public static void progress(GuiGraphics g,int x,int y,int width,double fraction,int color) {
        if(width<1)return;
        double amount=Double.isFinite(fraction)?Math.clamp(fraction,0,1):0;
        g.fill(x,y,x+width,y+4,0xff101c26);
        int end=x+(int)Math.round(amount*width);
        if(end>x){g.fill(x,y,end,y+4,color);g.fill(x,y,end,y+1,0x65ffffff);}
    }
    public static void arrow(GuiGraphics g,int x,int y,int color) {
        g.fill(x,y+3,x+15,y+6,color);for(int i=0;i<5;i++)g.fill(x+11+i,y+i,x+12+i,y+9-i,color);
    }
    public static void slider(GuiGraphics g,int x,int y,int width,int height,double value,String label,boolean focused,int color) {
        panel(g,x,y,width,height);
        if(focused){g.fill(x,y,x+width,y+1,color);g.fill(x,y+height-1,x+width,y+height,color);}
        Font font=Minecraft.getInstance().font;
        centered(g,font,font.plainSubstrByWidth(label,Math.max(1,width-10)),x+width/2,y+2,INK);
        int track=Math.max(0,width-10);
        double fraction=Double.isFinite(value)?Math.clamp(value,0,1):0;
        int end=x+5+(int)Math.round(fraction*track);
        g.fill(x+5,y+height-5,x+width-5,y+height-3,0xff111c26);
        g.fill(x+5,y+height-5,end,y+height-3,color);
        g.fill(end-2,y+height-7,end+3,y+height-1,RIM);
        g.fill(end-1,y+height-7,end+2,y+height-2,COPPER);
    }
    public static void keyboardFocus(GuiGraphics g,int x,int y,int w,int h){
        if(w<8||h<8)return;
        g.fill(x,y,x+w,y+1,INK);g.fill(x,y+h-1,x+w,y+h,INK);
        g.fill(x,y+1,x+1,y+h-1,INK);g.fill(x+w-1,y+1,x+w,y+h-1,INK);
    }
    private static void cutBox(GuiGraphics g,int x,int y,int w,int h,int color){
        if(w<3||h<3)return;
        g.fill(x+1,y,x+w-1,y+h,color);
        g.fill(x,y+1,x+w,y+h-1,color);
    }
    public static final class ActionButton extends Button {
        private final boolean prominent,leftAligned;
        private final BooleanSupplier selected;
        public ActionButton(int x,int y,int w,int h,String label,Runnable action){this(x,y,w,h,label,action,false,false,()->false);}
        public ActionButton(int x,int y,int w,int h,Component label,Runnable action){this(x,y,w,h,label,b->action.run(),false,false,()->false);}
        public ActionButton(int x,int y,int w,int h,String label,Runnable action,boolean prominent,boolean leftAligned,BooleanSupplier selected){
            this(x,y,w,h,Component.literal(label),b->action.run(),prominent,leftAligned,selected);
        }
        private ActionButton(int x,int y,int w,int h,Component label,Button.OnPress action,boolean prominent,boolean leftAligned,BooleanSupplier selected){
            super(x,y,w,h,label,action,DEFAULT_NARRATION);
            this.prominent=prominent;this.leftAligned=leftAligned;this.selected=selected;
        }
        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial) {
            boolean marked=selected.getAsBoolean(),hover=isHoveredOrFocused();
            int border=!active?0xff3d4d5c:marked?COPPER:hover?0xff9cb7ca:prominent?0xff6b9eab:OUTLINE;
            int body=!active?0xff26333f:marked?0xff3a5266:hover?0xff425e73:prominent?0xff315c69:0xff304454;
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            cutBox(g,x,y,w,h,RIM);cutBox(g,x+1,y+1,w-2,h-2,border);
            g.fill(x+2,y+2,x+w-2,y+h-2,body);
            if(h>14)g.fill(x+3,y+2,x+w-3,y+3,active?0xff607d91:0xff3b4c5a);
            if(marked&&w>12)g.fill(x+2,y+3,x+4,y+h-3,COPPER);
            // Focus is not merely a different hover color: a bright full perimeter is visible
            // when navigating by keyboard, independently of the selected indicator.
            if(active&&isFocused())keyboardFocus(g,x,y,w,h);
            Font font=Minecraft.getInstance().font;
            String text=font.plainSubstrByWidth(getMessage().getString(),w-(leftAligned?14:6));
            int tx=leftAligned?x+7:x+(w-font.width(text))/2;
            g.drawString(font,text,tx,y+(h-8)/2,active?INK:0xff8e9ba7,false);
        }
    }
}
