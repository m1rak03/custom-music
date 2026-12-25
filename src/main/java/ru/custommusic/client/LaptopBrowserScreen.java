package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Explicitly launched blank personal Chromium; guard its lifetime with the original held-item menu. */
final class LaptopBrowserScreen extends Screen {
    private final PortableLaptopScreen parent;
    private final BrowserScreen browser;
    private boolean closing;
    LaptopBrowserScreen(PortableLaptopScreen p){
        super(Component.translatable("computer.custommusic.app.browser"));parent=p;
        browser=new BrowserScreen(p,"data:text/html,%3Ctitle%3ENew%20tab%3C%2Ftitle%3E",this::onClose);
    }
    private boolean valid(){return parent.current()&&parent.getMenu().powered();}
    @Override protected void init(){if(valid())browser.init(minecraft,width,height);}
    @Override public void tick(){if(!valid()){onClose();return;}browser.tick();}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){if(valid())browser.render(g,mx,my,partial);}
    @Override public boolean mouseClicked(double x,double y,int b){return valid()&&browser.mouseClicked(x,y,b);}
    @Override public boolean mouseReleased(double x,double y,int b){return valid()&&browser.mouseReleased(x,y,b);}
    @Override public void mouseMoved(double x,double y){if(valid())browser.mouseMoved(x,y);}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return valid()&&browser.mouseDragged(x,y,b,dx,dy);}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return valid()&&browser.mouseScrolled(x,y,dx,dy);}
    @Override public boolean keyPressed(int k,int scan,int mods){if(k==256){onClose();return true;}return valid()&&browser.keyPressed(k,scan,mods);}
    @Override public boolean keyReleased(int k,int scan,int mods){return valid()&&browser.keyReleased(k,scan,mods);}
    @Override public boolean charTyped(char c,int mods){return valid()&&browser.charTyped(c,mods);}
    @Override public void onClose(){
        if(closing)return;closing=true;
        if(parent.current())minecraft.setScreen(parent);
        else{if(minecraft.player!=null&&minecraft.player.containerMenu==parent.getMenu())minecraft.player.closeContainer();minecraft.setScreen(null);}
    }
    @Override public void removed(){browser.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
