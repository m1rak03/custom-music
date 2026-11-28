package ru.custommusic.client;
import net.minecraft.client.gui.screens.Screen;import net.minecraft.client.gui.GuiGraphics;import net.minecraft.network.chat.Component;
/** Full browser viewport with existing tabs, address bar, proxy and native context. */
public final class ExpandedBrowserScreen extends Screen {
 private final ComputerScreen parent;private final ComputerScreen.App app;private final BrowserScreen browser;private boolean closing;
 public ExpandedBrowserScreen(ComputerScreen parent,ComputerScreen.App app,BrowserScreen browser){super(Component.translatable("computer.custommusic.app.browser"));this.parent=parent;this.app=app;this.browser=browser;}
 protected void init(){browser.rebindClose(this::onClose);browser.init(minecraft,width,height);browser.setBrowserVisible(true);}
 public void tick(){if(parent.getMenu().computer()==null||!parent.getMenu().stillValid(minecraft.player)){closing=true;DesktopLocalCapture.clear();browser.removed();if(minecraft.player!=null)minecraft.player.closeContainer();minecraft.setScreen(null);return;}if(!DesktopLocalCapture.owns(browser))browser.tick();}
 public void render(GuiGraphics g,int mx,int my,float p){browser.render(g,mx,my,p);}
 public boolean mouseClicked(double x,double y,int b){return browser.mouseClicked(x,y,b);}public boolean mouseReleased(double x,double y,int b){return browser.mouseReleased(x,y,b);}public void mouseMoved(double x,double y){browser.mouseMoved(x,y);}public boolean mouseDragged(double x,double y,int b,double dx,double dy){return browser.mouseDragged(x,y,b,dx,dy);}public boolean mouseScrolled(double x,double y,double dx,double dy){return browser.mouseScrolled(x,y,dx,dy);}public boolean keyPressed(int k,int s,int m){if(k==256){onClose();return true;}return browser.keyPressed(k,s,m);}public boolean keyReleased(int k,int s,int m){return browser.keyReleased(k,s,m);}public boolean charTyped(char c,int m){return browser.charTyped(c,m);}
 public void onClose(){if(closing)return;closing=true;browser.relinquishInputFocus();minecraft.setScreen(parent);parent.returnBrowser(app,browser);}public void removed(){browser.relinquishInputFocus();}public boolean isPauseScreen(){return false;}
}
