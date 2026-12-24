package ru.custommusic.client;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;

/** Viewer-local controls. File import is bounded and installed only if the admitted session is still current. */
final class LocalSubtitleScreen extends Screen{
 private final Screen parent;private final DisplayEntity display;
 private float uiScale=1;private int viewWidth,viewHeight;private Button load,enable,size,position,remove;private boolean busy;private String status="";
 LocalSubtitleScreen(Screen parent,DisplayEntity d){super(Component.translatable("subtitle.custommusic.title"));this.parent=parent;display=d;}
 private Component tr(String key,Object...a){return Component.translatable("subtitle.custommusic."+key,a);}
 @Override protected void init(){
  uiScale=Math.min(1f,Math.min(width/320f,height/215f));viewWidth=(int)(width/uiScale);viewHeight=(int)(height/uiScale);int w=Math.min(viewWidth-12,300),x=(viewWidth-w)/2,split=(w-6)/2;
  load=addRenderableWidget(StudioUi.button(tr("load"),b->choose()).bounds(x,42,w,20).build());
  enable=addRenderableWidget(StudioUi.button(tr("enabled",""),b->{LocalSubtitleClient.toggle(display);refresh();}).bounds(x,68,w,20).build());
  size=addRenderableWidget(StudioUi.button(tr("size",100),b->{LocalSubtitleClient.changeSize(display);refresh();}).bounds(x,94,split,20).build());
  position=addRenderableWidget(StudioUi.button(tr("position",""),b->{LocalSubtitleClient.flipPosition(display);refresh();}).bounds(x+split+6,94,w-split-6,20).build());
  remove=addRenderableWidget(StudioUi.button(tr("remove"),b->{LocalSubtitleClient.unload(display);status="";refresh();}).bounds(x,120,split,20).build());
  addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x+split+6,120,w-split-6,20).build());
  refresh();
 }
 private void refresh(){
  if(load==null)return;boolean loaded=LocalSubtitleClient.loaded(display);
  load.active=!busy&&LocalSubtitleClient.capture(display)!=null;enable.active=size.active=position.active=remove.active=loaded&&!busy;
  enable.setMessage(tr("enabled",Component.translatable("access.custommusic."+(LocalSubtitleClient.enabled(display)?"on":"off"))));
  size.setMessage(tr("size",LocalSubtitleClient.percent(display)));position.setMessage(tr("position",tr(LocalSubtitleClient.top(display)?"top":"bottom")));
 }
 private void choose(){
  if(busy)return;var ticket=LocalSubtitleClient.capture(display);if(ticket==null)return;
  busy=true;status="loading";refresh();
  LocalSubtitlePicker.choose(title.getString(),tr("files").getString(),path->{
   if(minecraft.screen!=this){busy=false;return;}
   if(path==null){busy=false;status="";refresh();return;}
   if(!LocalSubtitleClient.stillValid(ticket,display)){busy=false;status="stale";refresh();return;}
   CompletableFuture.supplyAsync(()->{
    try{return LocalSubtitleTrack.read(path);}catch(java.io.IOException|RuntimeException ex){return null;}
   },net.minecraft.Util.nonCriticalIoPool()).thenAccept(track->minecraft.execute(()->{
    busy=false;if(minecraft.screen!=this)return;
    if(track==null)status="invalid";else status=LocalSubtitleClient.install(ticket,display,track)?"":"stale";refresh();
   }));
  });
 }
 @Override public void tick(){SharedVideoClient.observe(display);refresh();}
 @Override public void render(GuiGraphics g,int mx,int my,float p){
  StudioUi.background(g,width,height);g.pose().pushPose();g.pose().scale(uiScale,uiScale,1);mx=(int)(mx/uiScale);my=(int)(my/uiScale);g.drawCenteredString(font,title,viewWidth/2,12,StudioUi.INK);
  String key=!status.isEmpty()?status:LocalSubtitleClient.capture(display)==null?"stale":"local_only";
  int w=Math.min(viewWidth-12,300),x=(viewWidth-w)/2;g.drawWordWrap(font,tr(key),x,149,w,StudioUi.MUTED);
  if(LocalSubtitleClient.loaded(display)){g.drawCenteredString(font,tr("count",LocalSubtitleClient.count(display)),viewWidth/2,179,StudioUi.GREEN);
   var lines=LocalSubtitleClient.lines(display);if(!lines.isEmpty())g.drawCenteredString(font,font.plainSubstrByWidth(lines.getFirst(),w-8),viewWidth/2,196,StudioUi.INK);}
  super.render(g,mx,my,p);g.pose().popPose();
 }
 @Override public boolean mouseClicked(double x,double y,int b){return super.mouseClicked(x/uiScale,y/uiScale,b);}
 @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/uiScale,y/uiScale,b);}
 @Override public void mouseMoved(double x,double y){super.mouseMoved(x/uiScale,y/uiScale);}
 @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/uiScale,y/uiScale,b,dx/uiScale,dy/uiScale);}
 @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x/uiScale,y/uiScale,dx,dy);}
 @Override public void onClose(){minecraft.setScreen(parent);}
 @Override public boolean isPauseScreen(){return false;}
}
