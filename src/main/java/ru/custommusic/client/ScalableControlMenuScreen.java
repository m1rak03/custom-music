package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import ru.custommusic.ClientUiConfig;

/** Fixed native panels. Only specifically opted-in mod inventories share the
 * render/input transform; vanilla slots, menu IDs, click types and packets are untouched. */
abstract class ScalableControlMenuScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M>{
 private ControlPanelGeometry geometry=new ControlPanelGeometry(1,0,0);
 private int logicalWidth=1,logicalHeight=1;
 private int physicalWidth=1,physicalHeight=1;
 private boolean rendering;
 protected ScalableControlMenuScreen(M menu,Inventory inv,Component title){super(menu,inv,title);}
 protected boolean scaleNativeSlots(){return false;}
 @Override protected void init(){
   int w=rendering?physicalWidth:width,h=rendering?physicalHeight:height;
   physicalWidth=w;physicalHeight=h;
   super.init();
   geometry=scaleNativeSlots()?ControlPanelGeometry.fitNative(w,h,imageWidth,imageHeight,ClientUiConfig.scale()):
      ControlPanelGeometry.fit(w,h,imageWidth,imageHeight,ClientUiConfig.scale(),!menu.slots.isEmpty());
   logicalWidth=Math.max(1,(int)Math.ceil(w/geometry.scale()));logicalHeight=Math.max(1,(int)Math.ceil(h/geometry.scale()));
   leftPos=geometry.left();topPos=geometry.top();
 }
 /** Replace the vanilla backdrop, not its call to the container's own background.
  * NeoForge draws widgets and slot items after this callback; frames, empty slots
  * and engineering ingredients must already be in place at that point. */
 @Override public final void renderBackground(GuiGraphics g,int x,int y,float partial){
   StudioUi.background(g,width,height);
   renderBg(g,partial,x,y);
 }
 protected void beforePanelRender(){}
 /** Render both vanilla slots and mod widgets on the same logical canvas. */
 protected void renderPanel(GuiGraphics g,int x,int y,float p){super.render(g,x,y,p);}
 /** Tooltip anchors remain in actual GUI coordinates, after undoing the panel transform. */
 protected void panelTooltips(GuiGraphics g,int mx,int my,int x,int y){renderTooltip(g,x,y);}
 @Override public final void render(GuiGraphics g,int x,int y,float p){
   beforePanelRender();
   int mx=(int)Math.floor(geometry.logical(x)),my=(int)Math.floor(geometry.logical(y));
   int oldW=width,oldH=height;
   rendering=true;width=logicalWidth;height=logicalHeight;
   g.pose().pushPose();
   try{g.pose().scale(geometry.scale(),geometry.scale(),1);renderPanel(g,mx,my,p);}
   finally{g.pose().popPose();width=oldW;height=oldH;rendering=false;}
   panelTooltips(g,mx,my,x,y);
   StudioUi.renderClippedTooltip(g,font,children(),mx,my,x,y,geometry.scale());
 }
 protected boolean panelMouseClicked(double x,double y,int b){return super.mouseClicked(x,y,b);}
 protected boolean panelMouseReleased(double x,double y,int b){return super.mouseReleased(x,y,b);}
 protected void panelMouseMoved(double x,double y){super.mouseMoved(x,y);}
 protected boolean panelMouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x,y,b,dx,dy);}
 protected boolean panelMouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x,y,dx,dy);}
 @Override public final boolean mouseClicked(double x,double y,int b){
   boolean ok=panelMouseClicked(geometry.logical(x),geometry.logical(y),b);
   if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return ok;
 }
 @Override public final boolean mouseReleased(double x,double y,int b){return panelMouseReleased(geometry.logical(x),geometry.logical(y),b);}
 @Override public final void mouseMoved(double x,double y){panelMouseMoved(geometry.logical(x),geometry.logical(y));}
 @Override public final boolean mouseDragged(double x,double y,int b,double dx,double dy){
   return panelMouseDragged(geometry.logical(x),geometry.logical(y),b,geometry.logical(dx),geometry.logical(dy));
 }
 @Override public final boolean mouseScrolled(double x,double y,double dx,double dy){return panelMouseScrolled(geometry.logical(x),geometry.logical(y),dx,dy);}
}
