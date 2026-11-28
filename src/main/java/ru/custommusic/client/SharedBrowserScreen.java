package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
/** Interactive mirror of a server-side guest desktop. Personal browser profiles are never exported. */
public final class SharedBrowserScreen extends Screen {
 private final Screen parent;private final ComputerEntity computer;
 public SharedBrowserScreen(Screen parent,ComputerEntity computer){super(Component.translatable("remote.custommusic.title"));this.parent=parent;this.computer=computer;}
 protected void init(){addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(width-80,2,76,18).build());}
 public void tick(){RemoteBrowserClient.observe(computer,null);}
 private BrowserScreen browser(){var s=RemoteBrowserClient.session(computer.id);return s==null?null:s.browser;}
 public void render(GuiGraphics g,int mx,int my,float p){StudioUi.background(g,width,height);g.drawString(font,title,5,6,StudioUi.INK,false);var b=browser();if(b!=null){g.flush();g.pose().pushPose();g.pose().translate(0,24,0);g.pose().scale(width/640f,(height-24)/360f,1);b.render(g,(int)(mx*640d/width),(int)((my-24)*360d/(height-24)),p);g.flush();g.pose().popPose();}else g.drawCenteredString(font,Component.translatable("remote.custommusic."+RemoteBrowserClient.error(computer.id)),width/2,height/2,0xffccbc9c);for(var w:renderables)w.render(g,mx,my,p);}
 private double x(double x){return x*640/width;}private double y(double y){return (y-24)*360/(height-24);}
 public boolean mouseClicked(double x,double y,int b){if(y<24)return super.mouseClicked(x,y,b);var web=browser();return web!=null&&web.mouseClicked(x(x),y(y),b);}
 public boolean mouseReleased(double x,double y,int b){var web=browser();return web!=null&&web.mouseReleased(x(x),y(y),b);}
 public void mouseMoved(double x,double y){var web=browser();if(web!=null&&y>=24)web.mouseMoved(x(x),y(y));}
 public boolean mouseDragged(double x,double y,int b,double dx,double dy){var web=browser();return web!=null&&web.mouseDragged(x(x),y(y),b,dx*640/width,dy*360/(height-24));}
 public boolean mouseScrolled(double x,double y,double dx,double dy){var web=browser();return web!=null&&web.mouseScrolled(x(x),y(y),dx,dy);}
 public boolean keyPressed(int k,int scan,int mods){if(k==256){onClose();return true;}var b=browser();return b!=null&&b.keyPressed(k,scan,mods);}
 public boolean keyReleased(int k,int scan,int mods){var b=browser();return b!=null&&b.keyReleased(k,scan,mods);}
 public boolean charTyped(char ch,int mods){var b=browser();return b!=null&&b.charTyped(ch,mods);}
 public void onClose(){minecraft.setScreen(parent);}public boolean isPauseScreen(){return false;}
}
