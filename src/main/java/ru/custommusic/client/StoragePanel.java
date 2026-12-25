package ru.custommusic.client;
import ru.custommusic.*;import java.nio.file.*;import java.util.*;import net.minecraft.core.BlockPos;import net.minecraft.network.chat.Component;import net.minecraft.client.gui.*;import net.minecraft.client.gui.screens.Screen;
/** Browsing/selecting/uploading is side-effect free. Playback needs an explicit control action. */
public final class StoragePanel extends ScalableMenuScreen {
 private final BlockPos context;private final Runnable close;private final boolean computer;
 private List<ServerStorageNetwork.Asset> rows=List.of();private Path chosen;private UUID selected;private int page,ticks;private long blocks;private int vw,vh;private ServerStorageNetwork.PlaybackInfo state;
 public StoragePanel(BlockPos context,boolean computer,Runnable close){super(Component.translatable("storage.custommusic.title"));this.context=context.immutable();this.computer=computer;this.close=close;}
 private Component tr(String key){return Component.translatable("storage.custommusic."+key);}private int visible(){return Math.max(1,Math.min(10,(vh-230)/22));}
 private void request(int action,UUID file,long value){ServerStorageNetwork.send(new ServerStorageNetwork.Request(context,file,action,value,"",new byte[0]));}
 private void button(int x,int y,int w,String text,Runnable action){addRenderableWidget(StudioUi.button(tr(text),b->action.run()).bounds(x,y,w,20).build());}
 public void refresh(){request(ServerStorageNetwork.LIST,ServerStorageNetwork.ZERO,(long)page*visible());request(ServerStorageNetwork.STATUS,ServerStorageNetwork.ZERO,0);}
 protected void init(){fitViewport(400,320);vw=viewWidth();vh=viewHeight();int w=(vw-32)/3;button(8,vh-133,w,"previous",()->step(-1));button(16+w,vh-133,w,"start",()->control(ServerStorageNetwork.PLAY));button(24+2*w,vh-133,w,"next",()->step(1));button(8,vh-109,w,"pause",()->control(ServerStorageNetwork.PAUSE));button(16+w,vh-109,w,"resume",()->control(ServerStorageNetwork.RESUME));button(24+2*w,vh-109,w,"stop",()->control(ServerStorageNetwork.STOP));button(8,vh-85,w,"rewind",()->seek(-10000));button(16+w,vh-85,w,"forward",()->seek(10000));button(24+2*w,vh-85,w,"refresh",this::refresh);
 if(!computer){button(8,vh-61,(vw-24)/2,"choose",()->MediaFilePicker.choose(f->{if(f!=null){chosen=f;StorageClient.status="";}}));button(16+(vw-24)/2,vh-61,(vw-24)/2,"upload",()->{if(chosen!=null)StorageClient.upload(chosen,context);});}button(8,vh-29,68,"page_previous",()->{selected=null;page=Math.max(0,page-1);refresh();});button(84,vh-29,68,"page_next",()->{if(rows.size()>visible()){selected=null;rows=List.of();page++;refresh();}});button(vw-104,vh-29,96,"back",this::onClose);refresh();}
 private void control(int action){if(action==ServerStorageNetwork.PLAY&&selected==null)return;request(action,selected==null?ServerStorageNetwork.ZERO:selected,0);}
 private void seek(long delta){if(state!=null)request(ServerStorageNetwork.SEEK,ServerStorageNetwork.ZERO,Math.max(0,state.position()+delta));}
 private void step(int direction){if(rows.isEmpty())return;int at=-1;for(int i=0;i<rows.size();i++)if(rows.get(i).id().equals(selected))at=i;if(at<0&&direction<0)at=0;selected=rows.get(Math.floorMod(at+direction,Math.min(rows.size(),visible()))).id();control(ServerStorageNetwork.PLAY);}
 public void receive(ServerStorageNetwork.Reply r){if(r.offset()<0)return;if(r.action()==ServerStorageNetwork.LIST){blocks=r.offset();var a=new com.google.gson.Gson().fromJson(r.text(),ServerStorageNetwork.Asset[].class);rows=a==null?List.of():List.of(a);if(selected!=null&&rows.stream().limit(visible()).noneMatch(v->v.id().equals(selected)))selected=null;}else if(r.action()==ServerStorageNetwork.STATUS)state=new com.google.gson.Gson().fromJson(r.text(),ServerStorageNetwork.PlaybackInfo.class);else if(r.action()==ServerStorageNetwork.COMMIT)refresh();}
 public void tick(){if(++ticks%100==0)refresh();else if(ticks%20==0)request(ServerStorageNetwork.STATUS,ServerStorageNetwork.ZERO,0);}
 public void onFilesDrop(List<Path> files){if(!computer&&!files.isEmpty()){chosen=files.getFirst();StorageClient.status="";}}
 protected void renderScaled(GuiGraphics g,int mx,int my,float p){
    StudioUi.frame(g,3,3,vw-6,vh-6);
    StudioUi.panel(g,6,27,vw-12,43);
    StudioUi.panel(g,6,73,vw-12,vh-229);
    StudioUi.panel(g,6,vh-155,vw-12,121);
    StudioUi.panel(g,6,vh-32,vw-12,26);
    StudioUi.label(g,font,title,10,10,vw-20,StudioUi.INK);
    StudioUi.label(g,font,Component.translatable("storage.custommusic.capacity",blocks,blocks*16),10,32,vw-20,StudioUi.MUTED);
    String info=state==null?tr("idle").getString():Component.translatable("shared.custommusic.mode."+state.mode()).getString()+" • "+state.title()+" • "+(state.position()/60000)+":"+String.format("%02d",state.position()/1000%60);
    StudioUi.label(g,font,Component.literal(info),10,53,vw-20,StudioUi.GREEN);
    for(int i=0;i<Math.min(rows.size(),visible());i++){
      var a=rows.get(i);int y=76+i*22;boolean marked=a.id().equals(selected);
      g.fill(8,y,vw-8,y+20,marked?StudioUi.OUTLINE:StudioUi.INSET);
      if(marked)g.fill(8,y,10,y+20,StudioUi.COPPER);
      StudioUi.label(g,font,Component.literal((a.name().toLowerCase(Locale.ROOT).endsWith(".mp3")?"♪ ":"▶ ")+a.name()),14,y+6,vw-30,StudioUi.INK);
    }
    String message=StorageClient.status.isBlank()?tr(computer?"computer_hint":"drop").getString():Component.translatable(StorageClient.status).getString();
    if(chosen!=null&&StorageClient.status.isBlank())message=chosen.getFileName()+" • "+tr("upload").getString();
    StudioUi.label(g,font,Component.literal(message+StorageClient.progress()),10,vh-154,vw-20,StudioUi.COPPER);
    for(var widget:renderables)widget.render(g,mx,my,p);
 }
 public boolean mouseClicked(double x,double y,int b){int i=ControlPanelGeometry.row(viewport(),x,y,Math.min(rows.size(),visible()));if(b==0&&i>=0){selected=rows.get(i).id();setFocused(null);return true;}return super.mouseClicked(x,y,b);}public boolean keyPressed(int key,int scan,int mods){
   if((getFocused()==null||hasControlDown())&&(key==org.lwjgl.glfw.GLFW.GLFW_KEY_UP||key==org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN)){
     int count=Math.min(rows.size(),visible()),at=-1;for(int i=0;i<count;i++)if(rows.get(i).id().equals(selected)){at=i;break;}
     int next=ControlPanelGeometry.keyboardRow(at,count,key==org.lwjgl.glfw.GLFW.GLFW_KEY_UP?-1:1);
     if(next>=0){var a=rows.get(next);selected=a.id();minecraft.getNarrator().sayNow(Component.literal(a.name()));return true;}
   }
   return super.keyPressed(key,scan,mods);
 }
 public void onClose(){close.run();}public boolean isPauseScreen(){return false;}
}