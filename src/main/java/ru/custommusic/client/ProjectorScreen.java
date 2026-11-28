package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
public final class ProjectorScreen extends AbstractContainerScreen<ProjectorMenu> {
 public ProjectorScreen(ProjectorMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=294;imageHeight=244;}
 private Component tr(String key,Object...args){return Component.translatable("projector.custommusic."+key,args);}
 private void action(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
 private void button(int x,int y,int width,Component text,int id){addRenderableWidget(new StudioUi.ActionButton(leftPos+x,topPos+y,width,18,text.getString(),()->action(id)));}
 protected void init(){super.init();button(10,24,132,tr("power"),0);button(150,24,134,tr("aspect"),1);for(int row=0;row<5;row++){int command=2+row*2;button(10,49+row*23,28,Component.literal("−"),command);button(256,49+row*23,28,Component.literal("+"),command+1);}button(10,166,86,tr("reset"),12);button(100,166,86,Component.translatable("display.custommusic.source"),14);addRenderableWidget(new StudioUi.ActionButton(leftPos+10,topPos+190,274,18,Component.translatable("shared.custommusic.open").getString(),()->minecraft.setScreen(new SharedVideoScreen(this,menu.projector()))));}
 protected void renderBg(GuiGraphics g,float partial,int x,int y){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
 protected void renderLabels(GuiGraphics g,int mx,int my){g.drawString(font,title,10,8,StudioUi.INK,false);var p=menu.projector();if(p==null)return;String[] ratios={Component.translatable("display.custommusic.auto").getString(),"16:9","21:9","4:3","9:16"};String[] labels={tr("distance",p.distance).getString(),tr("scale",p.scale).getString(),tr("offset_x",p.offsetX/4d).getString(),tr("offset_y",p.offsetY/4d).getString(),tr("brightness",p.brightness).getString()};for(int i=0;i<5;i++)StudioUi.centered(g,font,labels[i],147,54+i*23,StudioUi.INK);g.drawString(font,tr(p.enabled?"on":"off").getString()+" · "+ratios[p.aspect]+" · "+Component.translatable("display.custommusic.route."+p.route).getString(),10,216,StudioUi.GREEN,false);g.drawString(font,font.plainSubstrByWidth(tr("status."+p.projection).getString(),274),10,229,StudioUi.MUTED,false);}
 public void render(GuiGraphics g,int x,int y,float partial){super.render(g,x,y,partial);renderTooltip(g,x,y);}
}
