package ru.custommusic.client;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;
import ru.custommusic.AnnouncementSelectionNetwork.*;

/** Server-issued group and source indexes; never reads a source URI, file or private title. */
final class AnnouncementSelectionScreen extends Screen {
 private final ComputerScreen desktop;private final ComputerMenu menu;private final ComputerEntity anchor;private final UUID id;
 private NamedOutputGroupViewState.Layout layout;private MediaNetworkMapViewState session;private Reply state;
 private Request queued;private int mask,source=-1,groupsPage,sourcesPage;private long sentAt,lastSend=-10000;private boolean closed,lost;private Component status;
 AnnouncementSelectionScreen(ComputerScreen d,ComputerMenu m,ComputerEntity a){super(tr("title"));desktop=d;menu=m;anchor=a;id=a.id;}
 static Component tr(String k,Object...args){return Component.translatable("announce.custommusic."+k,args);}
 private static Component groups(String k,Object...args){return Component.translatable("groups.custommusic."+k,args);}
 private MediaNetworkMapViewState.Scope scope(){var mc=Minecraft.getInstance();return new MediaNetworkMapViewState.Scope(mc.level,mc.getConnection(),mc.player,mc.player==null?null:mc.player.containerMenu,mc.screen,anchor,menu.pos,id,menu.containerId);}
 private boolean current(){var mc=Minecraft.getInstance();return !closed&&!lost&&session!=null&&session.current(scope())&&mc.screen==desktop&&desktop.announcing(this)&&mc.level!=null&&mc.player!=null&&mc.level.hasChunkAt(menu.pos)&&mc.level.getBlockEntity(menu.pos)==anchor&&!anchor.isRemoved()&&id.equals(anchor.id)&&anchor.powered&&menu.stillValid(mc.player)&&anchor.allowed(mc.player)&&anchor.canSettings(mc.player);}
 protected void init(){boolean first=session==null;if(first)session=new MediaNetworkMapViewState(scope());layout=NamedOutputGroupViewState.Layout.fit(width,height,ClientUiConfig.scale());rebuild();if(first&&current())ask(AnnouncementSelectionNetwork.QUERY);}
 static void receive(Reply r){if(Minecraft.getInstance().screen instanceof ComputerScreen d)d.announcementReply(r);}
 void accept(Reply r){if(!current()||!session.accept(scope(),r.pos(),r.device(),r.menuId(),r.nonce(),SharedPlayback.now()))return;state=r;mask=r.mask();source=r.selected();groupsPage=sourcesPage=0;status=switch(r.phase()){case AnnouncementSelectionNetwork.ACTIVE->tr("active");case AnnouncementSelectionNetwork.SHARED->tr("shared_active",r.listeners());case AnnouncementSelectionNetwork.DENIED->groups("stale");case AnnouncementSelectionNetwork.ENDED->tr("ended");default->null;};rebuild();}
 private void ask(int op){
  if(!current()||queued!=null||session.waiting()||op!=AnnouncementSelectionNetwork.QUERY&&state==null)return;
  var t=session.begin(SharedPlayback.now());queued=new Request(menu.pos,id,menu.containerId,t.nonce(),op==AnnouncementSelectionNetwork.QUERY?0:state.token(),op,op==AnnouncementSelectionNetwork.PREVIEW?mask:0,op==AnnouncementSelectionNetwork.PREVIEW?source:-1);status=null;rebuild();send();
 }
 private void send(){if(queued==null)return;long now=SharedPlayback.now();if(now-lastSend<400)return;var r=queued;queued=null;sentAt=lastSend=now;
  try{AnnouncementSelectionNetwork.send(r);}catch(RuntimeException e){session.invalidate();state=null;status=groups("error");}rebuild();}
 @Override public void tick(){
  if(!current()){if(!lost){lost=true;session.invalidate();queued=null;state=null;status=groups("context_lost");rebuild();}return;}
  if(queued!=null){send();return;}long now=SharedPlayback.now();
  if(session.timedOut(now)){session.invalidate();state=null;status=groups("timeout");rebuild();}
  if(state!=null&&!session.waiting()){if((state.phase()==AnnouncementSelectionNetwork.ACTIVE||state.phase()==AnnouncementSelectionNetwork.SHARED)&&now-sentAt>2000)ask(AnnouncementSelectionNetwork.QUERY);
   else if(now-sentAt>27000){state=null;status=groups("expired");rebuild();}}
 }
 private void button(Component text,int x,int y,int w,boolean enabled,Runnable click){var b=addRenderableWidget(StudioUi.button(text,z->click.run()).bounds(x,y,w,18).tooltip(Tooltip.create(text)).build());b.active=enabled;}
 private Component name(Point p){var type=switch(p.kind()){case 0->Component.translatable("block.custommusic.multimedia_computer");case 1->groups("kind.display");case 2->groups("kind.projector");default->groups("kind.speaker");};return Component.literal(type.getString()+"  Δ("+p.x()+", "+p.y()+", "+p.z()+")");}
 private static int pages(int count,int rows){return Math.max(0,(count-1)/rows);}
 private void rebuild(){
  if(layout==null)return;clearWidgets();int x=layout.x(),w=layout.content(),left=layout.leftWidth(),rx=layout.rightX(),rw=layout.rightWidth(),n=layout.rows(),py=layout.pagesY();
  boolean ready=current()&&state!=null&&!session.waiting(),review=state!=null&&state.phase()==AnnouncementSelectionNetwork.REVIEW,active=state!=null&&(state.phase()==AnnouncementSelectionNetwork.ACTIVE||state.phase()==AnnouncementSelectionNetwork.SHARED);
  var list=state==null?List.<String>of():state.groups();var points=state==null?List.<Point>of():review?state.speakers():state.sources();
  groupsPage=Math.clamp(groupsPage,0,pages(list.size(),n));sourcesPage=Math.clamp(sourcesPage,0,pages(points.size(),n));
  for(int i=0;i<n&&groupsPage*n+i<list.size();i++){int idx=groupsPage*n+i;button(Component.literal(((mask&(1<<idx))!=0?"☑ ":"☐ ")+list.get(idx)),x+4,layout.rowY(i),left-8,ready&&!review&&!active,()->{mask^=1<<idx;rebuild();});}
  for(int i=0;i<n&&sourcesPage*n+i<points.size();i++){int idx=sourcesPage*n+i;var p=points.get(idx);button(Component.literal((!review&&source==idx?"● ":"")+name(p).getString()),rx+4,layout.rowY(i),rw-8,ready&&!review&&!active,()->{source=idx;rebuild();});}
  button(Component.literal("←"),x+4,py,36,groupsPage>0,()->{groupsPage--;rebuild();});button(Component.literal("→"),x+left-40,py,36,groupsPage<pages(list.size(),n),()->{groupsPage++;rebuild();});
  button(Component.literal("←"),rx+4,py,36,sourcesPage>0,()->{sourcesPage--;rebuild();});button(Component.literal("→"),rx+rw-40,py,36,sourcesPage<pages(points.size(),n),()->{sourcesPage++;rebuild();});
  int ay=layout.actionsY(),half=(w-4)/2;
  if(active)button(tr(state.phase()==AnnouncementSelectionNetwork.SHARED?"shared_stop":"stop"),x,ay,w,ready,()->ask(AnnouncementSelectionNetwork.STOP));
  else if(review){int third=(w-8)/3;button(tr("start"),x,ay,third,ready,()->ask(AnnouncementSelectionNetwork.CONFIRM));
   button(tr("shared_start"),x+third+4,ay,third,ready,()->ask(AnnouncementSelectionNetwork.CONFIRM_SHARED));
   button(Component.translatable("gui.cancel"),x+2*(third+4),ay,w-2*(third+4),ready,()->ask(AnnouncementSelectionNetwork.QUERY));}
  else button(tr("preview"),x,ay,w,ready&&mask!=0&&source>=0,()->ask(AnnouncementSelectionNetwork.PREVIEW));
  button(groups("refresh"),x,layout.footerY(),130,current()&&!session.waiting(),()->ask(AnnouncementSelectionNetwork.QUERY));button(Component.translatable("gui.back"),x+w-90,layout.footerY(),90,true,this::onClose);
 }
 private void line(GuiGraphics g,Component text,int x,int y,int max,int color){StudioUi.label(g,font,text,x,y,max,color);}
 @Override public void render(GuiGraphics g,int mx,int my,float part){
  if(layout==null)return;g.fill(0,0,width,height,StudioUi.DARK);int lx=(int)(mx/layout.scale()),ly=(int)(my/layout.scale());var pose=g.pose();pose.pushPose();try{pose.scale(layout.scale(),layout.scale(),1);StudioUi.background(g,layout.width(),layout.height());int x=layout.x(),w=layout.content(),rx=layout.rightX(),rw=layout.rightWidth(),left=layout.leftWidth(),py=layout.panelTop();
  line(g,title,x,6,w,StudioUi.INK);StudioUi.wrapLabel(g,font,tr("shared_scope"),x,23,w,3,StudioUi.MUTED);
  StudioUi.panel(g,x,py,left,layout.pagesY()+21-py);StudioUi.panel(g,rx,py,rw,layout.pagesY()+21-py);
  boolean review=state!=null&&state.phase()==AnnouncementSelectionNetwork.REVIEW;
  line(g,groups("groups"),x+5,py+5,left-10,StudioUi.INK);line(g,review?groups("kind.speaker"):tr("sources"),rx+5,py+5,rw-10,StudioUi.INK);
  if(state!=null){if(state.groups().isEmpty())line(g,groups("empty"),x+5,layout.rowY(0)+4,left-10,StudioUi.MUTED);if(!review&&state.sources().isEmpty())line(g,tr("no_source"),rx+5,layout.rowY(0)+4,rw-10,StudioUi.MUTED);
   if(review)line(g,Component.literal(name(state.sources().get(state.selected())).getString()+" · "+groups("chosen",state.speakers().size()).getString()+" · "+groups("hidden_count",state.excluded()).getString()),x,layout.editorY(),w,StudioUi.COPPER);
  }
  var note=status!=null?status:session.waiting()?groups("loading"):state!=null&&state.phase()==AnnouncementSelectionNetwork.REVIEW?tr("shared_hint"):null;if(note!=null)StudioUi.wrapLabel(g,font,note,x,layout.statusY(),w,4,StudioUi.INK);
  for(var widget:renderables)widget.render(g,lx,ly,part);
  }finally{pose.popPose();StudioUi.renderClippedTooltip(g,font,children(),lx,ly,mx,my,layout.scale());}
 }
 @Override public boolean mouseClicked(double x,double y,int b){if(layout==null)return false;boolean handled=super.mouseClicked(x/layout.scale(),y/layout.scale(),b);if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return handled;}
 @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
 @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
 @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
 @Override public void onClose(){desktop.closeAnnouncement(this);}
 @Override public void removed(){closed=true;queued=null;if(session!=null)session.invalidate();super.removed();}
 @Override public boolean isPauseScreen(){return false;}
}
