package ru.custommusic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import java.util.function.BooleanSupplier;

/** Copper Workshop native controls. All geometry is in Minecraft logical GUI pixels. */
public final class StudioUi {
    public static final int INK=CopperUiPalette.INK, MUTED=CopperUiPalette.MUTED, COPPER=CopperUiPalette.COPPER;
    public static final int GREEN=CopperUiPalette.GREEN, AMBER=CopperUiPalette.AMBER, RED=CopperUiPalette.RED;
    public static final int DARK=CopperUiPalette.DARK, FRAME=CopperUiPalette.FRAME, PANEL=CopperUiPalette.PANEL;
    public static final int INSET=CopperUiPalette.INSET, OUTLINE=CopperUiPalette.OUTLINE, FOCUS=CopperUiPalette.FOCUS;
    private static final int BUTTON=CopperUiPalette.BUTTON, BUTTON_EDGE=CopperUiPalette.BUTTON_BORDER;
    private static final int HOVER=CopperUiPalette.HOVER, HOVER_EDGE=CopperUiPalette.HOVER_BORDER;
    private static final int SELECTED=CopperUiPalette.SELECTED, DISABLED=CopperUiPalette.DISABLED;
    private static final int DISABLED_INK=CopperUiPalette.DISABLED_INK, DISABLED_EDGE=CopperUiPalette.DISABLED_BORDER;
    private static final FormattedText ELLIPSIS=FormattedText.of("…");
    private StudioUi() {}

    /** Draw before the actual content, never after it through a vanilla blur pass. */
    public static void background(GuiGraphics g,int width,int height){
        if(width<=0||height<=0)return;
        g.fill(0,0,width,height,DARK);
        int head=Math.min(height,27),foot=Math.max(head,height-34);
        g.fill(0,0,width,head,FRAME);
        if(head>0)g.fill(0,head-1,width,head,OUTLINE);
        if(foot<height){g.fill(0,foot,width,height,FRAME);g.fill(0,foot,width,foot+1,OUTLINE);}
        if(width>=24&&head>=4)g.fill(8,head-2,22,head-1,COPPER);
    }

    /** A mod may cancel ScreenEvent.Init.Pre. Never force it to run again just
     * to draw controls; keep the outer screen escapable with a bounded fallback. */
    static void unavailablePanel(GuiGraphics g,Font font,int width,int height,Component reason){
        background(g,width,height);
        int y=Math.max(4,height/2-9),budget=Math.max(0,width-16);
        centeredLabel(g,font,reason,width/2,y,budget,RED);
        centeredLabel(g,font,Component.literal("Esc · ").append(Component.translatable("gui.back")),width/2,y+13,budget,MUTED);
    }

    /** Drop-in styled builder; the actual Button API and action stay native. */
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

    public static void frame(GuiGraphics g,int x,int y,int w,int h){
        if(w<12||h<20)return;
        // Entire frame, including the one-pixel bevel, stays inside the existing hit rectangle.
        cutBox(g,x,y,w,h,OUTLINE);
        cutBox(g,x+1,y+1,w-2,h-2,FRAME);
        g.fill(x+3,y+3,x+w-3,y+4,BUTTON_EDGE);
        g.fill(x+4,y+5,x+w-4,y+18,PANEL);
        g.fill(x+4,y+18,x+w-4,y+19,OUTLINE);
        g.fill(x+4,y+18,Math.min(x+12,x+w-4),y+19,COPPER);
    }
    public static void panel(GuiGraphics g,int x,int y,int w,int h){
        if(w<3||h<3)return;
        g.fill(x,y,x+w,y+h,OUTLINE);
        g.fill(x+1,y+1,x+w-1,y+h-1,PANEL);
    }
    /** Vanilla item slot remains exactly 16x16 and the exterior border remains 18x18. */
    public static void slot(GuiGraphics g,int x,int y,boolean selected){
        g.fill(x-1,y-1,x+17,y+17,selected?COPPER:OUTLINE);
        g.fill(x,y,x+16,y+16,INSET);
        g.fill(x+1,y+1,x+15,y+2,DARK);
        g.fill(x+1,y+15,x+15,y+16,FRAME);
    }
    public static void lamp(GuiGraphics g,int x,int y,int color){
        g.fill(x-1,y-1,x+4,y+4,OUTLINE);g.fill(x,y,x+3,y+3,color);g.fill(x,y,x+1,y+1,FOCUS);
    }
    public static void centered(GuiGraphics g,Font font,String value,int center,int y,int color){
        g.drawString(font,value,center-font.width(value)/2,y,color,false);
    }

    /** Minecraft's real glyph widths and styles, including bidirectional shaping. */
    public static FormattedCharSequence fitLabel(Font font,Component label,int maxWidth){
        return fitText(font,label,maxWidth,false);
    }
    private static FormattedCharSequence fitText(Font font,FormattedText label,int maxWidth,boolean more){
        if(maxWidth<=0)return FormattedCharSequence.EMPTY;
        if(!more&&font.width(label)<=maxWidth)return Language.getInstance().getVisualOrder(label);
        int suffix=font.width(ELLIPSIS);
        if(suffix>maxWidth)return FormattedCharSequence.EMPTY;
        FormattedText head=font.substrByWidth(label,maxWidth-suffix);
        return Language.getInstance().getVisualOrder(FormattedText.composite(head,ELLIPSIS));
    }
    public static void label(GuiGraphics g,Font font,Component label,int x,int y,int maxWidth,int color){
        g.drawString(font,fitLabel(font,label,maxWidth),x,y,color,false);
    }
    public static void centeredLabel(GuiGraphics g,Font font,Component label,int center,int y,int maxWidth,int color){
        var line=fitLabel(font,label,maxWidth);g.drawString(font,line,center-font.width(line)/2,y,color,false);
    }
    /** Draw at most maxLines logical font lines; return the number of lines drawn.
     * An overflowing last line contains an actual ellipsis rather than painting into the next control. */
    public static int wrapLabel(GuiGraphics g,Font font,Component label,int x,int y,int width,int maxLines,int color){
        if(width<=0||maxLines<=0)return 0;
        var lines=font.getSplitter().splitLines(label,width,Style.EMPTY);
        int count=Math.min(maxLines,lines.size());
        for(int i=0;i<count;i++)g.drawString(font,fitText(font,lines.get(i),width,i+1==count&&count<lines.size()),x,y+i*font.lineHeight,color,false);
        return count;
    }

    public static void progress(GuiGraphics g,int x,int y,int width,double fraction,int color){
        if(width<1)return;
        double amount=Double.isFinite(fraction)?Math.clamp(fraction,0,1):0;
        g.fill(x,y,x+width,y+4,INSET);
        int end=x+(int)Math.round(amount*width);
        if(end>x){g.fill(x,y,end,y+4,color);g.fill(x,y,end,y+1,0x55ffffff);}
    }
    public static void arrow(GuiGraphics g,int x,int y,int color){
        g.fill(x,y+3,x+15,y+6,color);for(int i=0;i<5;i++)g.fill(x+11+i,y+i,x+12+i,y+9-i,color);
    }
    public static void slider(GuiGraphics g,int x,int y,int width,int height,double value,String label,boolean focused,int color){
        panel(g,x,y,width,height);
        if(focused)keyboardFocus(g,x,y,width,height);
        Font font=Minecraft.getInstance().font;
        centeredLabel(g,font,Component.literal(label),x+width/2,y+2,Math.max(0,width-10),INK);
        int track=Math.max(0,width-10);
        double fraction=Double.isFinite(value)?Math.clamp(value,0,1):0;
        int end=x+5+(int)Math.round(fraction*track);
        g.fill(x+5,y+height-5,x+width-5,y+height-3,INSET);
        if(end>x+5)g.fill(x+5,y+height-5,end,y+height-3,color);
        g.fill(end-2,y+height-7,end+3,y+height-1,FRAME);
        g.fill(end-1,y+height-7,end+2,y+height-2,COPPER);
    }
    public static void keyboardFocus(GuiGraphics g,int x,int y,int w,int h){
        if(w<8||h<8)return;
        g.fill(x,y,x+w,y+1,FOCUS);g.fill(x,y+h-1,x+w,y+h,FOCUS);
        g.fill(x,y+1,x+1,y+h-1,FOCUS);g.fill(x+w-1,y+1,x+w,y+h-1,FOCUS);
    }
    private static void cutBox(GuiGraphics g,int x,int y,int w,int h,int color){
        if(w<3||h<3)return;
        g.fill(x+1,y,x+w-1,y+h,color);
        g.fill(x,y+1,x+w,y+h-1,color);
    }

    /** Invoke only on the physical GUI canvas, after undoing any logical-scale pose.
     * Full native button labels remain available both by pointer and by keyboard. */
    public static void renderClippedTooltip(GuiGraphics g,Font font,Iterable<? extends GuiEventListener> children,
            int mouseLogicalX,int mouseLogicalY,int mousePhysicalX,int mousePhysicalY,float scale){
        Button focused=null;
        for(var child:children)if(child instanceof Button b&&b.visible){
            int limit=b instanceof ActionButton a?a.labelWidth():Math.max(0,b.getWidth()-6);
            if(font.width(b.getMessage())<=limit)continue;
            // Disabled controls remain readable; the tooltip does not activate a hit.
            if(mouseLogicalX>=b.getX()&&mouseLogicalX<b.getX()+b.getWidth()
                    &&mouseLogicalY>=b.getY()&&mouseLogicalY<b.getY()+b.getHeight()){
                g.renderTooltip(font,b.getMessage(),mousePhysicalX,mousePhysicalY);return;
            }
            if(b.isFocused())focused=b;
        }
        if(focused!=null&&Float.isFinite(scale)&&scale>0){
            int x=(int)Math.floor((focused.getX()+focused.getWidth()/2d)*scale);
            int y=(int)Math.floor((focused.getY()+focused.getHeight())*scale);
            g.renderTooltip(font,focused.getMessage(),x,y);
        }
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
        private int labelLeft(boolean rail){return leftAligned||rail?7:4;}
        private int labelWidth(boolean rail){return Math.max(0,getWidth()-labelLeft(rail)-4);}
        private int labelWidth(){return labelWidth(selected.getAsBoolean()&&getWidth()>12&&getHeight()>6);}
        @Override protected void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial){
            boolean marked=selected.getAsBoolean(),hover=isHoveredOrFocused();
            int border=!active?DISABLED_EDGE:marked?COPPER:hover?HOVER_EDGE:prominent?COPPER:BUTTON_EDGE;
            int body=!active?DISABLED:marked?SELECTED:prominent?(hover?CopperUiPalette.COPPER_HOVER:COPPER):hover?HOVER:BUTTON;
            int text=!active?DISABLED_INK:prominent&&!marked?FRAME:INK;
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            cutBox(g,x,y,w,h,border);
            cutBox(g,x+1,y+1,w-2,h-2,body);
            boolean rail=marked&&w>12&&h>6;
            if(rail)g.fill(x+2,y+3,x+4,y+h-3,active?COPPER:DISABLED_INK);
            if(active&&isFocused())keyboardFocus(g,x,y,w,h);
            Font font=Minecraft.getInstance().font;
            int left=labelLeft(rail),budget=labelWidth(rail);
            var line=fitLabel(font,getMessage(),budget);
            int tx=leftAligned?x+left:x+left+(budget-font.width(line))/2;
            g.drawString(font,line,tx,y+(h-font.lineHeight)/2,text,false);
        }
    }
}
