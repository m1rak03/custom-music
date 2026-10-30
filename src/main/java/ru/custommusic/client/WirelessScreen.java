package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
public final class WirelessScreen extends AbstractContainerScreen<WirelessMenu>{
 private EditBox value,range,uuid; private boolean hydrated;
 public WirelessScreen(WirelessMenu m,Inventory i,Component t){super(m,i,t);imageWidth=290;imageHeight=190;}
 private Component tr(String k){return Component.translatable("wireless.custommusic."+k);}
 protected void init(){super.init();var w=menu.device();uuid=addRenderableWidget(new EditBox(font,leftPos+12,topPos+28,266,18,Component.literal("UUID")));uuid.setMaxLength(36);uuid.setValue(w==null?"":w.network.toString());uuid.setEditable(false);value=addRenderableWidget(new EditBox(font,leftPos+12,topPos+67,266,18,tr("value")));value.setMaxLength(w!=null&&w.transmitter()?48:36);value.setValue(w==null?"":w.transmitter()?w.name:w.bound==null?"":w.bound.toString());range=addRenderableWidget(new EditBox(font,leftPos+12,topPos+108,58,18,tr("range")));range.setMaxLength(3);range.setValue(w==null?"64":""+w.range);range.visible=w!=null&&w.transmitter();addRenderableWidget(new StudioUi.ActionButton(leftPos+12,topPos+143,130,20,tr("apply").getString(),()->{int r;try{r=Integer.parseInt(range.getValue());}catch(NumberFormatException e){return;}Network.send(Network.packet(7,menu.pos,"",value.getValue(),r,new byte[0]));}));addRenderableWidget(new StudioUi.ActionButton(leftPos+150,topPos+143,128,20,tr("unlink").getString(),()->{if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);}));}
 @Override protected void containerTick(){super.containerTick();var w=menu.device();if(w==null||value==null)return;if(!hydrated){uuid.setValue(w.transmitter()?w.network.toString():w.bound==null?"":w.bound.toString());value.setMaxLength(w.transmitter()?48:36);value.setValue(w.transmitter()?w.name:w.bound==null?"":w.bound.toString());range.setValue(""+w.range);range.visible=w.transmitter();hydrated=true;}value.active=w.allowed(minecraft.player);range.active=w.allowed(minecraft.player);for(var child:children())if(child instanceof Button b)b.active=w.allowed(minecraft.player);} protected void renderBg(GuiGraphics g,float p,int x,int y){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
 protected void renderLabels(GuiGraphics g,int x,int y){g.drawString(font,title,10,7,StudioUi.INK,false);var w=menu.device();if(w==null)return;g.drawString(font,tr(w.transmitter()?"name":"bind"),12,55,StudioUi.MUTED,false);if(w.transmitter())g.drawString(font,tr("range"),12,96,StudioUi.MUTED,false);g.drawString(font,tr(w.allowed(minecraft.player)?"owner":"readonly"),12,174,w.allowed(minecraft.player)?StudioUi.GREEN:StudioUi.RED,false);}
 public void render(GuiGraphics g,int x,int y,float p){super.render(g,x,y,p);renderTooltip(g,x,y);}
}
