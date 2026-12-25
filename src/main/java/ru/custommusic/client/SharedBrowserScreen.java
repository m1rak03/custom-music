package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
/** Interactive mirror of a server-side guest desktop. Personal browser profiles are never exported. */
public final class SharedBrowserScreen extends Screen {
 private final Screen parent;private final ComputerEntity computer;private Button back;private UiViewport ui=UiViewport.fit(360,240,360,240,100);private int uiW(){return ui.width();}private int uiH(){return ui.height();}
 public SharedBrowserScreen(Screen parent,ComputerEntity computer){super(Component.translatable("remote.custommusic.title"));this.parent=parent;this.computer=computer;}
 protected void init(){ui=UiViewport.fit(width,height,360,240,ClientUiConfig.scale());back=addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(uiW()-80,2,76,18).build());}
 public void tick(){RemoteBrowserClient.observe(computer,null);}
 private BrowserScreen browser(){var s=RemoteBrowserClient.session(computer.id);return s==null?null:s.browser;}
 public void render(GuiGraphics g,int mx,int my,float p){
  g.pose().pushPose();try{g.pose().scale(ui.scale(),ui.scale(),1);renderPanel(g,(int)ui.logical(mx),(int)ui.logical(my),p);}finally{g.pose().popPose();}
  StudioUi.renderClippedTooltip(g,font,children(),(int)ui.logical(mx),(int)ui.logical(my),mx,my,ui.scale());
 }
 private void renderPanel(GuiGraphics g,int mx,int my,float p){
  StudioUi.background(g,uiW(),uiH());
  g.fill(0,23,uiW(),24,StudioUi.OUTLINE);
  StudioUi.label(g,font,title,5,7,uiW()-92,StudioUi.INK);
  var b=browser();
  if(b!=null){
   g.flush();g.pose().pushPose();
   try{g.pose().translate(0,24,0);g.pose().scale(uiW()/640f,(uiH()-24)/360f,1);b.render(g,(int)(mx*640d/uiW()),(int)((my-24)*360d/(uiH()-24)),p);g.flush();}
   finally{g.pose().popPose();}
  }else{
   StudioUi.panel(g,8,28,uiW()-16,uiH()-36);
   StudioUi.centeredLabel(g,font,Component.translatable("remote.custommusic."+RemoteBrowserClient.error(computer.id)),uiW()/2,uiH()/2,uiW()-30,StudioUi.AMBER);
  }
  for(var widget:renderables)widget.render(g,mx,my,p);
 }
 private double x(double x){return x*640/uiW();}private double y(double y){return (y-24)*360/(uiH()-24);}
 public boolean mouseClicked(double x,double y,int b){x=ui.logical(x);y=ui.logical(y);if(y<24)return super.mouseClicked(x,y,b);setFocused(null);var web=browser();return web!=null&&web.mouseClicked(x(x),y(y),b);}
 public boolean mouseReleased(double x,double y,int b){x=ui.logical(x);y=ui.logical(y);var web=browser();return web!=null&&web.mouseReleased(x(x),y(y),b);}
 public void mouseMoved(double x,double y){x=ui.logical(x);y=ui.logical(y);var web=browser();if(web!=null&&y>=24)web.mouseMoved(x(x),y(y));}
 public boolean mouseDragged(double x,double y,int b,double dx,double dy){x=ui.logical(x);y=ui.logical(y);dx=ui.logical(dx);dy=ui.logical(dy);var web=browser();return web!=null&&web.mouseDragged(x(x),y(y),b,dx*640/uiW(),dy*360/(uiH()-24));}
 public boolean mouseScrolled(double x,double y,double dx,double dy){x=ui.logical(x);y=ui.logical(y);var web=browser();return web!=null&&web.mouseScrolled(x(x),y(y),dx,dy);}
 public boolean keyPressed(int k,int scan,int mods){if(k==256){onClose();return true;}if(k==org.lwjgl.glfw.GLFW.GLFW_KEY_F6){setFocused(back);return true;}if(getFocused()==back)return super.keyPressed(k,scan,mods);var b=browser();return b!=null&&b.keyPressed(k,scan,mods);}
 public boolean keyReleased(int k,int scan,int mods){var b=browser();return b!=null&&b.keyReleased(k,scan,mods);}
 public boolean charTyped(char ch,int mods){var b=browser();return b!=null&&b.charTyped(ch,mods);}
 public void onClose(){minecraft.setScreen(parent);}public boolean isPauseScreen(){return false;}
}
