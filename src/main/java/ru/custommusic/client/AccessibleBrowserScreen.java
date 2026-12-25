package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import ru.custommusic.ClientUiConfig;

/** Scales only the mod-owned browser viewport/chrome and inverse maps input.
 * External URLs, DOM, content, zoom policy and media commands remain untouched. */
final class AccessibleBrowserScreen extends Screen {
    private final Screen parent;
    private final BrowserScreen browser;
    private UiViewport ui=UiViewport.fit(360,240,360,240,100);
    private boolean closing;
    AccessibleBrowserScreen(Screen parent,String initial){
        super(Component.translatable("computer.custommusic.app.browser"));this.parent=parent;
        browser=new BrowserScreen(parent,initial,this::onClose);
    }
    private boolean valid(){return !(parent instanceof AbstractContainerScreen<?> c)||minecraft.player!=null&&minecraft.player.containerMenu==c.getMenu();}
    @Override protected void init(){if(valid()){ui=UiViewport.fit(width,height,360,240,ClientUiConfig.scale());browser.init(minecraft,ui.width(),ui.height());}}
    @Override public void tick(){if(!valid()){onClose();return;}browser.tick();}
    @Override public void render(GuiGraphics g,int mx,int my,float p){if(valid()){g.pose().pushPose();try{g.pose().scale(ui.scale(),ui.scale(),1);browser.render(g,(int)ui.logical(mx),(int)ui.logical(my),p);}finally{g.pose().popPose();}}}
    @Override public boolean mouseClicked(double x,double y,int b){return valid()&&browser.mouseClicked(ui.logical(x),ui.logical(y),b);}
    @Override public boolean mouseReleased(double x,double y,int b){return valid()&&browser.mouseReleased(ui.logical(x),ui.logical(y),b);}
    @Override public void mouseMoved(double x,double y){if(valid())browser.mouseMoved(ui.logical(x),ui.logical(y));}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return valid()&&browser.mouseDragged(ui.logical(x),ui.logical(y),b,ui.logical(dx),ui.logical(dy));}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return valid()&&browser.mouseScrolled(ui.logical(x),ui.logical(y),dx,dy);}
    @Override public boolean keyPressed(int k,int scan,int mods){return valid()&&browser.keyPressed(k,scan,mods);}
    @Override public boolean keyReleased(int k,int scan,int mods){return valid()&&browser.keyReleased(k,scan,mods);}
    @Override public boolean charTyped(char c,int mods){return valid()&&browser.charTyped(c,mods);}
    @Override public void onClose(){if(closing)return;closing=true;MouseCaptureGuard.arm();minecraft.setScreen(valid()?parent:null);}
    @Override public void removed(){browser.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
