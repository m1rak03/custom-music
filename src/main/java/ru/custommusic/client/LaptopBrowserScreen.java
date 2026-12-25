package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Explicitly launched blank personal Chromium; guard its lifetime with the original held-item menu. */
final class LaptopBrowserScreen extends Screen {
    private final PortableLaptopScreen parent;
    private final BrowserScreen browser;
    private boolean closing;private UiViewport ui=UiViewport.fit(360,240,360,240,100);
    LaptopBrowserScreen(PortableLaptopScreen p){
        super(Component.translatable("computer.custommusic.app.browser"));parent=p;
        browser=new BrowserScreen(p,"data:text/html,%3Ctitle%3ENew%20tab%3C%2Ftitle%3E",this::onClose);
    }
    private boolean valid(){return parent.current()&&parent.getMenu().powered();}
    @Override protected void init(){if(valid()){ui=UiViewport.fit(width,height,360,240,ru.custommusic.ClientUiConfig.scale());browser.init(minecraft,ui.width(),ui.height());}}
    @Override public void tick(){if(!valid()){onClose();return;}browser.tick();}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){if(valid()){g.pose().pushPose();try{g.pose().scale(ui.scale(),ui.scale(),1);browser.render(g,(int)ui.logical(mx),(int)ui.logical(my),partial);}finally{g.pose().popPose();}}}
    @Override public boolean mouseClicked(double x,double y,int b){return valid()&&browser.mouseClicked(ui.logical(x),ui.logical(y),b);}
    @Override public boolean mouseReleased(double x,double y,int b){return valid()&&browser.mouseReleased(ui.logical(x),ui.logical(y),b);}
    @Override public void mouseMoved(double x,double y){if(valid())browser.mouseMoved(ui.logical(x),ui.logical(y));}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return valid()&&browser.mouseDragged(ui.logical(x),ui.logical(y),b,ui.logical(dx),ui.logical(dy));}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return valid()&&browser.mouseScrolled(ui.logical(x),ui.logical(y),dx,dy);}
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
