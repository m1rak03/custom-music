package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.core.BlockPos;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

public final class WebDevicesScreen extends ScalableMenuScreen {
 private final ComputerScreen desktop;
 private final BlockPos computer;
 private final Runnable close;
 private int ticks,page,total,pages=1,visibleRows;
 public WebDevicesScreen(ComputerScreen desktop,BlockPos computer,Runnable close){
  super(Component.translatable("computer.custommusic.app.web_display"));this.desktop=desktop;this.computer=computer;this.close=close;
 }
 protected void init(){
  fitViewport(300,240);int y=38;
  var list=WebWallClient.loadedWalls().stream().filter(this::connected).toList();
  total=list.size();int per=Math.max(1,(viewHeight()-100)/26);pages=Math.max(1,(total+per-1)/per);
  page=Math.clamp(page,0,pages-1);visibleRows=0;
  for(var e:list.stream().skip((long)page*per).limit(per).toList()){
   if(y>viewHeight()-60)break;
   String name=e.width+"×"+e.height+" • "+e.anchor.getX()+", "+e.anchor.getY()+", "+e.anchor.getZ();
   addRenderableWidget(StudioUi.button(Component.literal(name),b->desktop.openWebWall(e.anchor)).bounds(12,y,viewWidth()-24,22).build());
   y+=26;visibleRows++;
  }
  var previous=addRenderableWidget(StudioUi.button(Component.literal("←"),b->{page=Math.max(0,page-1);rebuildKeepingFocus();}).bounds(viewWidth()-100,viewHeight()-33,40,22).build());previous.active=page>0;
  var next=addRenderableWidget(StudioUi.button(Component.literal("→"),b->{page++;rebuildKeepingFocus();}).bounds(viewWidth()-52,viewHeight()-33,40,22).build());next.active=page+1<pages;
  addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(12,viewHeight()-33,100,22).build());
 }
 private boolean connected(WebDisplayEntity wall){
  if(minecraft.level==null||!(minecraft.level.getBlockEntity(computer) instanceof ComputerEntity c))return false;
  for(var tag:c.devices)if(tag instanceof net.minecraft.nbt.CompoundTag row){
   var pos=BlockPos.of(row.getLong("Pos"));
   if(minecraft.level.hasChunkAt(pos)&&minecraft.level.getBlockEntity(pos) instanceof WebDisplayEntity tile&&tile.surface.equals(wall.surface))return true;
  }
  return false;
 }
 public void tick(){if(++ticks%20==0)rebuildKeepingFocus();}
 protected void renderScaled(GuiGraphics g,int x,int y,float p){
  StudioUi.background(g,viewWidth(),viewHeight());
  StudioUi.label(g,font,title,12,10,viewWidth()-100,StudioUi.INK);
  StudioUi.label(g,font,Component.literal(String.valueOf(total)),viewWidth()-72,10,60,StudioUi.COPPER);
  StudioUi.panel(g,8,31,viewWidth()-16,viewHeight()-75);
  for(int row=0;row<visibleRows;row++)StudioUi.panel(g,10,36+row*26,viewWidth()-20,26);
  for(var w:renderables)w.render(g,x,y,p);
  if(total==0)StudioUi.wrapLabel(g,font,Component.translatable("webwall.custommusic.connect_computer"),14,45,viewWidth()-28,Math.max(1,(viewHeight()-100)/10),StudioUi.MUTED);
  StudioUi.centeredLabel(g,font,Component.literal((page+1)+" / "+pages),(112+viewWidth()-100)/2,viewHeight()-25,Math.max(1,viewWidth()-224),StudioUi.MUTED);
 }
 public void onClose(){close.run();}
 public boolean isPauseScreen(){return false;}
}
