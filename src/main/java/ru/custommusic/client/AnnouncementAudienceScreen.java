package ru.custommusic.client;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;
import ru.custommusic.AnnouncementAudienceNetwork.*;

/** Opening is entirely local. Query only lists eligible nearby invitations; Join/Leave are separate clicks. */
final class AnnouncementAudienceScreen extends Screen {
 private static final AtomicLong NONCE=new AtomicLong();
 private final Object player,level,connection;private MediaNetworkMapViewState.Layout layout;
 private List<Invitation> offers=List.of();private long pending,sentAt,last=-1000000,received;private int pendingOp=-1;private boolean active;
 private Component status;
 AnnouncementAudienceScreen(){super(tr("listener_key"));var mc=Minecraft.getInstance();player=mc.player;level=mc.level;connection=mc.getConnection();}
 private static Component tr(String key,Object...args){return Component.translatable("announce.custommusic."+key,args);}
 private boolean current(){return minecraft!=null&&minecraft.screen==this&&player!=null&&player==minecraft.player&&level==minecraft.level&&connection==minecraft.getConnection();}
 @Override protected void init(){
  boolean first=layout==null;layout=MediaNetworkMapViewState.Layout.fit(width,height,ClientUiConfig.scale());rebuild();if(first&&current())ask(AnnouncementAudienceNetwork.QUERY,null);
 }
 private void ask(int op,UUID token){
  if(!current()||op!=AnnouncementAudienceNetwork.LEAVE&&pending!=0)return;long now=SharedPlayback.now();
  if(op!=AnnouncementAudienceNetwork.LEAVE&&now-last<400)return;
  long nonce=NONCE.incrementAndGet();pending=nonce;pendingOp=op;sentAt=last=now;status=null;
  if(op==AnnouncementAudienceNetwork.JOIN)AnnouncementAudienceClient.expect(nonce);
  if(op==AnnouncementAudienceNetwork.LEAVE)AnnouncementAudienceClient.releaseLocally();
  try{AnnouncementAudienceNetwork.send(switch(op){case AnnouncementAudienceNetwork.JOIN->Request.join(nonce,token);case AnnouncementAudienceNetwork.LEAVE->Request.leave(nonce);default->Request.query(nonce);});}
  catch(RuntimeException e){AnnouncementAudienceClient.clearExpected();pending=0;status=tr("listener_stale");}
  rebuild();
 }
 void accept(Reply reply){
  if(!current()||pending==0||reply.nonce()!=pending)return;pending=0;received=SharedPlayback.now();
  active=reply.state()==AnnouncementAudienceNetwork.LISTENING;offers=reply.offers();
  if(active&&!AnnouncementAudienceClient.listening()){ // server accepted, but missing/stale local output identity never activates
   active=false;AnnouncementAudienceClient.clearExpected();ask(AnnouncementAudienceNetwork.LEAVE,null);return;
  }
  if(reply.state()==AnnouncementAudienceNetwork.DENIED){AnnouncementAudienceClient.clearExpected();status=tr("listener_stale");}
  else if(active)status=tr("listener_active");else if(reply.state()==AnnouncementAudienceNetwork.LEFT)status=tr("listener_left");else status=offers.isEmpty()?tr("listener_empty"):null;
  rebuild();
 }
 @Override public void tick(){
  if(!current()){onClose();return;}long now=SharedPlayback.now();
  if(pending!=0&&now-sentAt>6000){pending=0;offers=List.of();AnnouncementAudienceClient.clearExpected();status=tr("listener_stale");rebuild();}
  if(pending==0&&active&&!AnnouncementAudienceClient.listening()&&now-received>2000){active=false;ask(AnnouncementAudienceNetwork.QUERY,null);}
  if(pending==0&&!offers.isEmpty()&&now-received>=4500){offers=List.of();status=tr("listener_refresh");rebuild();}
 }
 private void button(Component text,int x,int y,int w,boolean enabled,Runnable run){var b=addRenderableWidget(StudioUi.button(text,z->run.run()).bounds(x,y,w,20).tooltip(Tooltip.create(text)).build());b.active=enabled;}
 private void rebuild(){
  if(layout==null)return;clearWidgets();int x=layout.x(),w=layout.content(),h=layout.height();
  boolean ready=current()&&pending==0;
  for(int i=0;i<offers.size();i++){var invite=offers.get(i);button(tr("listener_join",invite.host(),invite.speakers(),(invite.remaining()+19)/20),x,94+i*30,w,ready&&!active,()->ask(AnnouncementAudienceNetwork.JOIN,invite.token()));}
  int half=(w-4)/2;
  button(tr("listener_refresh"),x,h-59,half,ready,()->ask(AnnouncementAudienceNetwork.QUERY,null));button(tr("listener_leave"),x+half+4,h-59,w-half-4,current()&&(active||AnnouncementAudienceClient.listening()||pendingOp==AnnouncementAudienceNetwork.JOIN&&pending!=0),()->ask(AnnouncementAudienceNetwork.LEAVE,null));
  button(Component.translatable("gui.done"),x,h-30,w,true,this::onClose);
 }
 @Override public void render(GuiGraphics g,int mx,int my,float part){
  if(layout==null)return;g.fill(0,0,width,height,StudioUi.DARK);int lx=(int)(mx/layout.scale()),ly=(int)(my/layout.scale());var pose=g.pose();pose.pushPose();try{pose.scale(layout.scale(),layout.scale(),1);StudioUi.background(g,layout.width(),layout.height());int x=layout.x(),w=layout.content(),h=layout.height();
  StudioUi.label(g,font,title,x,9,w,StudioUi.INK);StudioUi.wrapLabel(g,font,tr("listener_scope"),x,28,w,5,StudioUi.MUTED);StudioUi.panel(g,x,80,w,154);
  var label=pending!=0?Component.translatable("groups.custommusic.loading"):status;if(label!=null)StudioUi.wrapLabel(g,font,label,x,h-102,w,4,StudioUi.INK);
  for(var button:renderables)button.render(g,lx,ly,part);
  }finally{pose.popPose();StudioUi.renderClippedTooltip(g,font,children(),lx,ly,mx,my,layout.scale());}
 }
 @Override public boolean mouseClicked(double x,double y,int b){if(layout==null)return false;boolean handled=super.mouseClicked(x/layout.scale(),y/layout.scale(),b);if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return handled;}
 @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
 @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
 @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
 @Override public boolean isPauseScreen(){return false;}
}
