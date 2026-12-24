package ru.custommusic.client;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;

/** Shared client-side current-menu/lifecycle gate for both new media panels. */
abstract class PrivateMediaOverlay extends Screen{
    final ComputerScreen desktop;final ComputerMenu menu;final ComputerEntity pc;final UUID device;
    private final Object player,connection,level;
    boolean closed;int w,h;float scale;
    PrivateMediaOverlay(Component title,ComputerScreen desktop,ComputerMenu menu,ComputerEntity pc){
        super(title);this.desktop=desktop;this.menu=menu;this.pc=pc;device=pc.id;
        var mc=Minecraft.getInstance();player=mc.player;connection=mc.getConnection();level=mc.level;
    }
    final boolean current(){
        var mc=Minecraft.getInstance();
        return !closed&&mc.screen==desktop&&desktop.privateMediaOpen(this)&&mc.level!=null&&mc.level==level&&mc.player!=null&&mc.player==player&&mc.getConnection()==connection
            &&mc.player.containerMenu==menu&&mc.level.hasChunkAt(menu.pos)&&mc.level.getBlockEntity(menu.pos)==pc&&menu.computer()==pc&&!pc.isRemoved()&&pc.powered&&device.equals(pc.id)&&menu.stillValid(mc.player)&&pc.allowed(mc.player);
    }
    final void fit(int minW,int minH){scale=Math.min(1f,Math.min(Math.max(1,width)/(float)minW,Math.max(1,height)/(float)minH));w=Math.max(minW,Math.round(width/scale));h=Math.max(minH,Math.round(height/scale));}
    final Button button(Component label,int x,int y,int width,Runnable action){return addRenderableWidget(StudioUi.button(label,b->action.run()).bounds(x,y,width,18).build());}
    final EditBox field(Component label,int x,int y,int width,int max,String value){
        var box=addRenderableWidget(new EditBox(font,x,y,width,18,label));box.setMaxLength(max);box.setValue(value);box.setHint(label);return box;
    }
    final void line(GuiGraphics g,Component label,int x,int y,int width,int color){g.drawString(font,font.plainSubstrByWidth(label.getString(),Math.max(1,width)),x,y,color,false);}
    final void paintWidgets(GuiGraphics g,int mx,int my,float dt){for(var part:renderables)part.render(g,(int)(mx/scale),(int)(my/scale),dt);}
    @Override public boolean mouseClicked(double x,double y,int b){return super.mouseClicked(x/scale,y/scale,b);}
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/scale,y/scale,b);}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/scale,y/scale,b,dx/scale,dy/scale);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/scale,y/scale);}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void removed(){closed=true;super.removed();}
    @Override public void onClose(){boolean back=current();closed=true;desktop.closePrivateMedia(this,back);}
}
