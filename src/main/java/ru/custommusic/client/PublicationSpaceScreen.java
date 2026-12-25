package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

/** Private publication inspection only: no playback, selection, removal or quota editing. */
final class PublicationSpaceScreen extends Screen {
 private static final AtomicLong IDS=new AtomicLong();
 private final ComputerScreen desktop;private final ComputerMenu menu;private final ComputerEntity computer;
 private final UUID device;private final Object level,player,connection;
 private PublicationSpaceNetwork.Result result;
 private long pending,sent,scanAfter;private boolean initialized,lost;private int page;private String notice="wait";
 private float scale;private int w,h,rows;
 private Button scan,refresh,previous,next;
 PublicationSpaceScreen(ComputerScreen d,ComputerMenu m,ComputerEntity c){
  super(tr("title"));desktop=d;menu=m;computer=c;device=c.id;
  var mc=Minecraft.getInstance();level=mc.level;player=mc.player;connection=mc.getConnection();
 }
 private static Component tr(String key,Object... params){return Component.translatable("space.custommusic."+key,params);}
 private boolean current(){
  var mc=Minecraft.getInstance();
  return !lost&&mc.screen==desktop&&desktop.spaceOpen(this)&&mc.level!=null&&mc.level==level&&mc.player!=null&&mc.player==player&&mc.getConnection()==connection
      &&mc.player.containerMenu==menu&&mc.level.hasChunkAt(menu.pos)&&mc.level.getBlockEntity(menu.pos)==computer&&!computer.isRemoved()&&menu.computer()==computer
      &&computer.powered&&computer.id.equals(device)&&menu.stillValid(mc.player)&&computer.allowed(mc.player);
 }
 static void receive(PublicationSpaceNetwork.Result r){if(Minecraft.getInstance().screen instanceof ComputerScreen desktop)desktop.spaceReply(r);}
 void accept(PublicationSpaceNetwork.Result r){
  if(!current()){invalidate();return;}
  if(pending==0||r.nonce()!=pending||r.menuId()!=menu.containerId||!r.pos().equals(menu.pos)||!r.device().equals(device))return;
  pending=0;page=0;result=r;notice=switch(r.status()){case QUOTA->"hint";case SCANNED->r.matches().isEmpty()?"none":"matches";case DISABLED->"disabled";case BUSY->"busy";case ERROR->"error";};
 }
 private void invalidate(){lost=true;pending=0;result=null;notice="context";}
 private void query(boolean doScan){
  long now=System.nanoTime();if(!current()||pending!=0||initialized&&sent!=0&&now-sent<300_000_000L||doScan&&scanAfter!=0&&now-scanAfter<0)return;
  pending=IDS.incrementAndGet();sent=now;if(doScan)scanAfter=now+30_000_000_000L;
  page=0;result=null;notice="wait";
  try{PublicationSpaceNetwork.send(new PublicationSpaceNetwork.Query(menu.pos,device,menu.containerId,pending,doScan));}
  catch(RuntimeException ex){pending=0;notice="error";}
 }
 private Button button(Component name,int x,int y,int width,Runnable run){return addRenderableWidget(StudioUi.button(name,b->run.run()).bounds(x,y,width,20).build());}
 @Override protected void init(){
  var viewport=UiViewport.fit(width,height,440,250,ClientUiConfig.scale());scale=viewport.scale();w=viewport.width();h=viewport.height();
  rows=Math.max(1,(h-158)/17);
  int half=(w-30)/2;
  refresh=button(tr("quota"),10,h-56,half,()->query(false));scan=button(tr("scan"),20+half,h-56,half,()->query(true));
  previous=button(Component.literal("‹"),10,h-28,38,()->page=Math.max(0,page-1));
  next=button(Component.literal("›"),52,h-28,38,()->page++);
  button(Component.translatable("gui.back"),w-100,h-28,90,this::onClose);
  if(!initialized){initialized=true;query(false);}controls();
 }
 private void controls(){
  if(!current())invalidate();
  long now=System.nanoTime();
  if(pending!=0&&now-sent>120_000_000_000L){pending=0;result=null;notice="error";}
  int n=result==null?0:result.matches().size();page=Math.min(page,Math.max(0,(n-1)/rows));boolean active=!lost&&pending==0&&now-sent>=300_000_000L;
  scan.active=active&&(scanAfter==0||now-scanAfter>=0);refresh.active=active;previous.active=page>0;next.active=(page+1)*rows<n;
 }
 @Override public void tick(){controls();}
 private static String units(long bytes){return bytes<1024?bytes+" B":bytes<1048576?String.format(Locale.ROOT,"%.2f KiB",bytes/1024.0):String.format(Locale.ROOT,"%.2f MiB",bytes/1048576.0);}
 private void text(GuiGraphics g,Component c,int y,int color){
  int actual=font.width(c);float f=actual<=w-20?1f:Math.max(0.70f,(w-20f)/Math.max(1,actual));
  g.pose().pushPose();g.pose().translate(10,y,0);g.pose().scale(f,f,1);
  g.drawString(font,font.plainSubstrByWidth(c.getString(),(int)((w-20)/f)),0,0,color,false);g.pose().popPose();
 }
 @Override public void render(GuiGraphics g,int mx,int my,float dt){
  controls();g.pose().pushPose();g.pose().scale(scale,scale,1);StudioUi.background(g,w,h);text(g,title,10,StudioUi.INK);
  if(result!=null&&result.status()!=PublicationSpaceNetwork.Status.DISABLED){
   long free=Math.max(0,result.byteLimit()-result.used()-result.reserved());
   text(g,tr("bytes",units(result.used()),units(result.byteLimit()),units(result.reserved()),units(free)),29,StudioUi.MUTED);
   text(g,tr("files",result.files(),result.pending(),result.fileLimit()-result.files()-result.pending(),result.fileLimit()),43,StudioUi.MUTED);
  }
  text(g,tr(notice),62,StudioUi.COPPER);
  if(result!=null&&result.status()==PublicationSpaceNetwork.Status.SCANNED){
   text(g,tr("unknown",result.unknown()),76,StudioUi.MUTED);
   for(int i=0;i<rows&&page*rows+i<result.matches().size();i++){var m=result.matches().get(page*rows+i);text(g,Component.literal("#"+m.group()+"   "+m.title()+"   ·   "+units(m.bytes())),93+17*i,StudioUi.INK);}
  }
  for(var widget:renderables)widget.render(g,(int)(mx/scale),(int)(my/scale),dt);g.pose().popPose();
 }
 @Override public boolean mouseClicked(double x,double y,int b){boolean ok=super.mouseClicked(x/scale,y/scale,b);if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return ok;}
 @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/scale,y/scale,b);}
 @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/scale,y/scale,b,dx/scale,dy/scale);}
 @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x/scale,y/scale,dx,dy);}
 @Override public void mouseMoved(double x,double y){super.mouseMoved(x/scale,y/scale);}
 @Override public void onClose(){invalidate();desktop.closeSpace(this);}
 @Override public boolean isPauseScreen(){return false;}
}
