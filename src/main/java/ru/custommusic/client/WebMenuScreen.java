package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.network.chat.Component;

/** The native menu stays open while a detached panel handles web controls. */
public final class WebMenuScreen extends AbstractContainerScreen<WebMenu>{
 private WebControlScreen panel;
 public WebMenuScreen(WebMenu m,Inventory i,Component t){super(m,i,t);imageWidth=imageHeight=0;}
 protected void init(){
  super.init();
  if(panel==null)panel=new WebControlScreen(menu.target,this::onClose);
  panel.init(minecraft,width,height);
 }
 protected void containerTick(){super.containerTick();if(panel!=null)panel.tick();}
 protected void renderBg(GuiGraphics g,float p,int x,int y){}
 public void render(GuiGraphics g,int x,int y,float p){
  if(panel!=null)panel.render(g,x,y,p);
  else StudioUi.unavailablePanel(g,font,width,height,Component.translatable("wallcontrol.custommusic.unavailable"));
 }
 public boolean mouseClicked(double x,double y,int b){return panel!=null&&panel.mouseClicked(x,y,b);}
 public boolean mouseReleased(double x,double y,int b){return panel!=null&&panel.mouseReleased(x,y,b);}
 public void mouseMoved(double x,double y){if(panel!=null)panel.mouseMoved(x,y);}
 public boolean mouseDragged(double x,double y,int b,double dx,double dy){return panel!=null&&panel.mouseDragged(x,y,b,dx,dy);}
 public boolean mouseScrolled(double x,double y,double dx,double dy){return panel!=null&&panel.mouseScrolled(x,y,dx,dy);}
 public boolean keyPressed(int k,int scan,int m){
  if(panel!=null)return panel.keyPressed(k,scan,m);
  if(k==256){onClose();return true;}
  return false;
 }
 public boolean keyReleased(int k,int s,int m){return panel!=null&&panel.keyReleased(k,s,m);}
 public boolean charTyped(char c,int mods){return panel!=null&&panel.charTyped(c,mods);}
 public void removed(){
  if(minecraft!=null&&minecraft.level!=null&&minecraft.level.getBlockEntity(menu.target) instanceof WebDisplayEntity e)WebWallClient.release(e);
  super.removed();
 }
}
