package ru.custommusic.client;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;

/** Viewer-local controls. File import is bounded and installed only if the admitted session is still current. */
final class LocalSubtitleScreen extends ScalableMenuScreen{
 private final Screen parent;private final DisplayEntity display;
 private int panelX,panelW;private Button load,enable,size,position,remove;private boolean busy;private String status="";
 LocalSubtitleScreen(Screen parent,DisplayEntity d){super(Component.translatable("subtitle.custommusic.title"));this.parent=parent;display=d;}
 private Component tr(String key,Object...a){return Component.translatable("subtitle.custommusic."+key,a);}
 @Override protected void init(){
  fitViewport(340,254);int w=Math.min(viewWidth()-24,320),x=(viewWidth()-w)/2,split=(w-6)/2;panelX=x;panelW=w;
  load=addRenderableWidget(StudioUi.button(tr("load"),b->choose()).bounds(x,46,w,20).build());
  enable=addRenderableWidget(StudioUi.button(tr("enabled",""),b->{LocalSubtitleClient.toggle(display);refresh();}).bounds(x,73,w,20).build());
  size=addRenderableWidget(StudioUi.button(tr("size",100),b->{LocalSubtitleClient.changeSize(display);refresh();}).bounds(x,100,split,20).build());
  position=addRenderableWidget(StudioUi.button(tr("position",""),b->{LocalSubtitleClient.flipPosition(display);refresh();}).bounds(x+split+6,100,w-split-6,20).build());
  remove=addRenderableWidget(StudioUi.button(tr("remove"),b->{LocalSubtitleClient.unload(display);status="";refresh();}).bounds(x,127,split,20).build());
  addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x+split+6,127,w-split-6,20).build());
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
 @Override protected void renderScaled(GuiGraphics g,int mx,int my,float p){
  int x=panelX,w=panelW;
  StudioUi.frame(g,x-6,6,w+12,242);
  StudioUi.centeredLabel(g,font,title,viewWidth()/2,15,w-12,StudioUi.INK);
  StudioUi.panel(g,x,38,w,115);
  StudioUi.panel(g,x,158,w,81);
  String key=!status.isEmpty()?status:LocalSubtitleClient.capture(display)==null?"stale":"local_only";
  StudioUi.wrapLabel(g,font,tr(key),x+6,165,w-12,3,StudioUi.MUTED);
  if(LocalSubtitleClient.loaded(display)){
   StudioUi.centeredLabel(g,font,tr("count",LocalSubtitleClient.count(display)),viewWidth()/2,195,w-12,StudioUi.GREEN);
   var lines=LocalSubtitleClient.lines(display);
   if(!lines.isEmpty())StudioUi.wrapLabel(g,font,Component.literal(lines.getFirst()),x+6,207,w-12,2,StudioUi.INK);
  }
  for(var widget:renderables)widget.render(g,mx,my,p);
 }
 @Override public void onClose(){minecraft.setScreen(parent);}
 @Override public boolean isPauseScreen(){return false;}
}
