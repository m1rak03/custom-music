package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
public final class CinemaControllerScreen extends AbstractContainerScreen<CinemaControllerMenu> {
 public CinemaControllerScreen(CinemaControllerMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=288;imageHeight=210;}
 private Component tr(String key,Object...args){return Component.translatable("cinema.custommusic."+key,args);}
 private void command(int value){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,value);}
 protected void init(){super.init();addRenderableWidget(StudioUi.button(tr("bind"),b->command(0)).bounds(leftPos+10,topPos+29,268,20).build());addRenderableWidget(StudioUi.button(tr("start"),b->command(1)).bounds(leftPos+10,topPos+55,130,20).build());addRenderableWidget(StudioUi.button(tr("stop"),b->command(2)).bounds(leftPos+148,topPos+55,130,20).build());for(int i=0;i<2;i++){int action=3+i*2;addRenderableWidget(StudioUi.button(Component.literal("−"),b->command(action)).bounds(leftPos+10,topPos+93+i*30,25,20).build());addRenderableWidget(StudioUi.button(Component.literal("+"),b->command(action+1)).bounds(leftPos+253,topPos+93+i*30,25,20).build());}}
 protected void renderBg(GuiGraphics g,float p,int x,int y){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
 protected void renderLabels(GuiGraphics g,int x,int y){g.drawString(font,title,10,9,StudioUi.INK,false);var c=menu.controller();if(c==null)return;g.drawCenteredString(font,tr("show_light",c.showLight),144,99,StudioUi.INK);g.drawCenteredString(font,tr("idle_light",c.idleLight),144,129,StudioUi.INK);g.drawString(font,tr(c.running?"running":"idle"),10,157,StudioUi.GREEN,false);String target=c.target==null?"—":c.target.getX()+", "+c.target.getY()+", "+c.target.getZ();g.drawString(font,tr("target",target),10,173,StudioUi.MUTED,false);g.drawString(font,tr("redstone"),10,189,StudioUi.MUTED,false);}
 public void render(GuiGraphics g,int x,int y,float p){super.render(g,x,y,p);renderTooltip(g,x,y);}
}
