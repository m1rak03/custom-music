package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
public final class ProjectorScreen extends ScalableControlMenuScreen<ProjectorMenu> {
 public ProjectorScreen(ProjectorMenu m,Inventory inv,Component title){super(m,inv,title);imageWidth=294;imageHeight=244;}
 private Component tr(String key,Object...args){return Component.translatable("projector.custommusic."+key,args);}
 private void action(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
 private void button(int x,int y,int width,Component text,int id){addRenderableWidget(new StudioUi.ActionButton(leftPos+x,topPos+y,width,18,text.getString(),()->action(id)));}
 protected void init(){super.init();button(10,24,132,tr("power"),0);button(150,24,134,tr("aspect"),1);for(int row=0;row<5;row++){int command=2+row*2;button(10,49+row*23,28,Component.literal("−"),command);button(256,49+row*23,28,Component.literal("+"),command+1);}button(10,166,86,tr("reset"),12);button(100,166,86,Component.translatable("display.custommusic.source"),14);addRenderableWidget(new StudioUi.ActionButton(leftPos+10,topPos+190,274,18,Component.translatable("shared.custommusic.open").getString(),()->minecraft.setScreen(new SharedVideoScreen(this,menu.projector()))));}
 protected void renderBg(GuiGraphics g,float partial,int x,int y){
     StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
     StudioUi.panel(g,leftPos+6,topPos+45,282,118);
     for(int i=1;i<5;i++)g.fill(leftPos+41,topPos+45+i*23,leftPos+253,topPos+46+i*23,StudioUi.OUTLINE);
     StudioUi.panel(g,leftPos+6,topPos+164,282,46);
     StudioUi.panel(g,leftPos+6,topPos+212,282,28);
 }
 protected void renderLabels(GuiGraphics g,int mx,int my){StudioUi.label(g,font,title,10,8,imageWidth-20,StudioUi.INK);var p=menu.projector();if(p==null)return;String[] ratios={Component.translatable("display.custommusic.auto").getString(),"16:9","21:9","4:3","9:16"};String[] labels={tr("distance",p.distance).getString(),tr("scale",p.scale).getString(),tr("offset_x",p.offsetX/4d).getString(),tr("offset_y",p.offsetY/4d).getString(),tr("brightness",p.brightness).getString()};for(int i=0;i<5;i++)StudioUi.centeredLabel(g,font,Component.literal(labels[i]),147,54+i*23,210,StudioUi.INK);StudioUi.label(g,font,Component.literal(tr(p.enabled?"on":"off").getString()+" · "+ratios[p.aspect]+" · "+Component.translatable("display.custommusic.route."+p.route).getString()),10,216,imageWidth-20,p.enabled?StudioUi.GREEN:StudioUi.MUTED);StudioUi.label(g,font,tr("status."+p.projection),10,229,imageWidth-20,StudioUi.MUTED);}

 @Override protected void panelTooltips(GuiGraphics g,int mx,int my,int sx,int sy){
  super.panelTooltips(g,mx,my,sx,sy);var p=menu.projector();if(p==null)return;
  var status=tr("status."+p.projection);
  if(font.width(status)>imageWidth-20&&isHovering(10,229,imageWidth-20,10,mx,my))g.renderTooltip(font,status,sx,sy);
 }

}
