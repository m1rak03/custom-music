package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;

/** Commands go to the server, not directly to the browser. Volume belongs to this viewer. */
public final class SharedVideoScreen extends Screen {
 private float uiScale=1;private int viewWidth,viewHeight;private final Screen parent;private final DisplayEntity display;private EditBox url,seek;private boolean urlLoaded;private Button tracks,loopButton,muteButton;private String notice="";
 public SharedVideoScreen(Screen parent,DisplayEntity display){super(Component.translatable("shared.custommusic.title"));this.parent=parent;this.display=display;}
 private Component tr(String key,Object...args){return Component.translatable("shared.custommusic."+key,args);}
 private void command(int action){long value=0;try{if(action==SharedVideoNetwork.SEEK){double seconds=Double.parseDouble(seek.getValue());if(!Double.isFinite(seconds)||seconds<0||seconds>SharedPlayback.MAX_POSITION/1000d)throw new NumberFormatException();value=(long)(seconds*1000);}String input=url.getValue().strip();
  if((action==SharedVideoNetwork.SOURCE||action==SharedVideoNetwork.ENQUEUE)&&ru.custommusic.media.MediaLink.likelyPage(input)){
   notice=Component.translatable("shared.custommusic.website_not_video").getString();
   return;
  }
  SharedVideoClient.command(display,action,ru.custommusic.media.MediaLink.unwrap(input),value);notice="";}catch(NumberFormatException ex){notice=tr("bad_seek").getString();}}
 protected void init(){
 var viewport=UiViewport.fit(width,height,400,382,ru.custommusic.ClientUiConfig.scale());uiScale=viewport.scale();viewWidth=viewport.width();viewHeight=viewport.height();
 int x=Math.max(8,viewWidth/2-180),w=Math.min(360,viewWidth-16),half=(w-4)/2;
 addRenderableWidget(StudioUi.button(Component.translatable("subtitle.custommusic.title"),b->minecraft.setScreen(new LocalSubtitleScreen(this,display))).bounds(x,36,half,20).build());
 addRenderableWidget(StudioUi.button(Component.translatable("queue.custommusic.title"),b->minecraft.setScreen(new VideoQueueScreen(this,display))).bounds(x+half+4,36,w-half-4,20).build());
 String urlDraft=url==null?null:url.getValue(),seekDraft=seek==null?"0":seek.getValue();
 url=addRenderableWidget(new EditBox(font,x,79,w,20,tr("url")));url.setMaxLength(2048);
 var s=SharedVideoClient.state(display.id);
 if(urlDraft!=null)url.setValue(urlDraft);else if(s!=null){url.setValue(s.source());urlLoaded=true;}
 int bw=(w-8)/3;
 addRenderableWidget(StudioUi.button(tr("apply"),b->command(SharedVideoNetwork.SOURCE)).bounds(x,104,bw,20).build());
 addRenderableWidget(StudioUi.button(tr("library"),b->minecraft.setScreen(new MediaLibraryScreen(this,display))).bounds(x+bw+4,104,bw,20).build());
 addRenderableWidget(StudioUi.button(tr("clear"),b->command(SharedVideoNetwork.CLEAR)).bounds(x+2*(bw+4),104,w-2*(bw+4),20).build());
 String[] labels={"play","pause","stop"};
 for(int i=0;i<3;i++){int action=2+i;addRenderableWidget(StudioUi.button(tr(labels[i]),b->command(action)).bounds(x+i*(bw+4),134,i==2?w-2*(bw+4):bw,20).build());}
 seek=addRenderableWidget(new EditBox(font,x,165,w-110,20,tr("seconds")));seek.setMaxLength(16);seek.setValue(seekDraft);
 addRenderableWidget(StudioUi.button(tr("seek"),b->command(SharedVideoNetwork.SEEK)).bounds(x+w-106,165,106,20).build());
 addRenderableWidget(StudioUi.button(tr("quieter"),b->SharedVideoClient.volume(display.id,SharedVideoClient.volume(display.id)-.1f)).bounds(x,196,63,20).build());
 addRenderableWidget(StudioUi.button(tr("louder"),b->SharedVideoClient.volume(display.id,SharedVideoClient.volume(display.id)+.1f)).bounds(x+67,196,63,20).build());
 tracks=addRenderableWidget(StudioUi.button(Component.translatable("cinema.custommusic.next_track"),b->{var nativeSession=VideoSessions.session(display.id);var state=SharedVideoClient.state(display.id);if(nativeSession!=null&&nativeSession.sharedTrackCount>1&&state!=null)SharedVideoClient.command(display,SharedVideoNetwork.TRACK,"",(state.track()+1)%nativeSession.sharedTrackCount);}).bounds(x+134,196,124,20).build());
 addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x+262,196,w-262,20).build());
 loopButton=addRenderableWidget(StudioUi.button(tr("loop_off"),b->{var state=SharedVideoClient.state(display.id);if(state!=null)SharedVideoClient.command(display,SharedVideoNetwork.SET_LOOP,"",state.loop()?0:1);}).bounds(x,220,half,20).build());
 muteButton=addRenderableWidget(StudioUi.button(tr("sound_on"),b->{var state=SharedVideoClient.state(display.id);if(state!=null)SharedVideoClient.command(display,SharedVideoNetwork.SET_MUTED,"",state.muted()?0:1);}).bounds(x+half+4,220,w-half-4,20).build());
 }
 public void tick(){SharedVideoClient.observe(display);var nativeSession=VideoSessions.session(display.id);if(tracks!=null){tracks.active=nativeSession!=null&&nativeSession.sharedTrackCount>1;tracks.setMessage(Component.translatable(nativeSession==null||nativeSession.sharedTrackCount==0?"cinema.custommusic.tracks_unavailable":nativeSession.sharedTrackCount==1?"cinema.custommusic.one_track":"cinema.custommusic.next_track"));}var s=SharedVideoClient.state(display.id);if(loopButton!=null){loopButton.active=s!=null;loopButton.setMessage(tr(s!=null&&s.loop()?"loop_on":"loop_off"));}if(muteButton!=null){muteButton.active=s!=null;muteButton.setMessage(tr(s!=null&&s.muted()?"sound_off":"sound_on"));}if(!urlLoaded&&s!=null&&!url.isFocused()){if(url.getValue().isEmpty())url.setValue(s.source());urlLoaded=true;}}
 public void render(GuiGraphics g,int mx,int my,float p){
  StudioUi.background(g,width,height);int px=mx,py=my;mx=(int)(mx/uiScale);my=(int)(my/uiScale);
  var tips=new MediaReadoutTips(font,mx,my);g.pose().pushPose();
  try{
   g.pose().scale(uiScale,uiScale,1);
   int x=Math.max(8,viewWidth/2-180),w=Math.min(360,viewWidth-16);
   StudioUi.frame(g,x-6,6,w+12,366);
   StudioUi.centeredLabel(g,font,title,viewWidth/2,15,w-12,StudioUi.INK);tips.line(title,x+6,15,w-12);
   StudioUi.panel(g,x-3,63,w+6,64);StudioUi.panel(g,x-3,130,w+6,114);StudioUi.panel(g,x-3,247,w+6,117);
   StudioUi.label(g,font,tr("url"),x,66,w,StudioUi.MUTED);StudioUi.label(g,font,tr("seconds"),x,155,w,StudioUi.MUTED);
   var s=SharedVideoClient.state(display.id);
   Component state=s==null?tr("connecting"):Component.literal(tr("mode."+s.mode()).getString()+" · "+format(SharedVideoClient.position(display.id))+" · "+Math.round(SharedVideoClient.volume(display.id)*100)+"%");
   StudioUi.label(g,font,state,x,253,w,StudioUi.GREEN);tips.line(state,x,253,w);
   var sync=SharedVideoClient.syncReading(display);
   if(sync==null){var unknown=tr("sync_unknown");StudioUi.label(g,font,unknown,x,267,w,StudioUi.MUTED);tips.line(unknown,x,267,w);}
   else{String delta=(sync.differenceMillis()>0?"+":"")+sync.differenceMillis();Component diff=tr("sync_delta",delta),position=tr("sync_positions",sync.decoderMillis(),sync.targetMillis());
    StudioUi.label(g,font,diff,x,267,w,StudioUi.INK);tips.line(diff,x,267,w);StudioUi.label(g,font,position,x,279,w,StudioUi.MUTED);tips.line(position,x,279,w);}
   Component scope=tr("sync_scope");StudioUi.wrapLabel(g,font,scope,x,292,w,3,StudioUi.MUTED);tips.wrap(scope,x,292,w,3);
   var videoSession=VideoSessions.session(display.id);
   Component error=videoSession!=null&&videoSession.sharedError==5?Component.translatable("tvguide.custommusic.stream_unavailable"):videoSession!=null&&videoSession.sharedAudioFallback?Component.translatable("cinema.custommusic.audio_fallback"):!notice.isEmpty()?Component.literal(notice):s!=null&&!s.error().isEmpty()?tr("error."+s.error()):SharedVideoClient.stale(display.id)?tr("connecting"):tr("hint");
   StudioUi.wrapLabel(g,font,error,x,325,w,4,StudioUi.MUTED);tips.wrap(error,x,325,w,4);
   for(var widget:renderables)widget.render(g,mx,my,p);
  }finally{g.pose().popPose();}
  if(!tips.render(g,px,py))StudioUi.renderClippedTooltip(g,font,children(),mx,my,px,py,uiScale);
 }
 private static String format(long ms){long s=ms/1000;return String.format("%02d:%02d:%02d",s/3600,s/60%60,s%60);}
 public boolean mouseClicked(double x,double y,int b){return super.mouseClicked(x/uiScale,y/uiScale,b);}
 public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/uiScale,y/uiScale,b);}
 public void mouseMoved(double x,double y){super.mouseMoved(x/uiScale,y/uiScale);}
 public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/uiScale,y/uiScale,b,dx/uiScale,dy/uiScale);}
 public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x/uiScale,y/uiScale,dx,dy);}
 @Override public void removed(){url=null;seek=null;urlLoaded=false;super.removed();}
 public void onClose(){minecraft.setScreen(parent);}public boolean isPauseScreen(){return false;}
}
