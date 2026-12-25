package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import ru.custommusic.ClientUiConfig;

/** Fixed-size slotless device panels. An actual slot inventory always uses vanilla's coordinate system. */
abstract class ScalableControlMenuScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M>{
 private ControlPanelGeometry geometry=new ControlPanelGeometry(1,0,0);
 protected ScalableControlMenuScreen(M menu,Inventory inv,Component title){super(menu,inv,title);}
 @Override protected void init(){
   super.init();
   geometry=ControlPanelGeometry.fit(width,height,imageWidth,imageHeight,ClientUiConfig.scale(),!menu.slots.isEmpty());
   leftPos=geometry.left();topPos=geometry.top();
 }
 protected void beforePanelRender(){}
 @Override public final void render(GuiGraphics g,int x,int y,float p){
   beforePanelRender();
   int mx=(int)Math.floor(geometry.logical(x)),my=(int)Math.floor(geometry.logical(y));
   g.pose().pushPose();
   try{g.pose().scale(geometry.scale(),geometry.scale(),1);super.render(g,mx,my,p);renderTooltip(g,mx,my);}
   finally{g.pose().popPose();}
   // Long translated labels are readable even when the button itself must be truncated.
   if(menu.slots.isEmpty())for(var c:children())if(c instanceof Button b&&b.visible&&
       (b.isMouseOver(mx,my)||b.isFocused())&&font.width(b.getMessage())>b.getWidth()-6){
     g.renderTooltip(font,b.getMessage(),x,y);break;
   }
 }
 @Override public boolean mouseClicked(double x,double y,int b){
   boolean ok=super.mouseClicked(geometry.logical(x),geometry.logical(y),b);
   if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return ok;
 }
 @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(geometry.logical(x),geometry.logical(y),b);}
 @Override public void mouseMoved(double x,double y){super.mouseMoved(geometry.logical(x),geometry.logical(y));}
 @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){
   return super.mouseDragged(geometry.logical(x),geometry.logical(y),b,geometry.logical(dx),geometry.logical(dy));
 }
 @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(geometry.logical(x),geometry.logical(y),dx,dy);}
}
