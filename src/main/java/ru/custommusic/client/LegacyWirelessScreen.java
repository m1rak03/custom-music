package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.UUID;
import java.util.List;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;

/** Collaborative wireless pairing. UUID labels identify a device; they are not passwords. */
public final class LegacyWirelessScreen extends AbstractContainerScreen<WirelessMenu> {
 private EditBox value,range,headset;private boolean hydrated;
 private record Nearby(UUID id,String name,int distance){}
 private List<Nearby> nearby=List.of();private int choice;
 private Button prev,next,scan,connect;
 private UUID awaiting;private int waitTicks;private String notice="";
 private UUID pendingHeadset;private boolean pendingShouldExist;private int headsetWaitTicks;private int headsetChoice;
 private void selectHeadset(int step){
  var w=menu.device();if(w==null||w.headphones.isEmpty()){headset.setValue("");headsetChoice=0;return;}
  var paired=w.headphones.ids();headsetChoice=Math.floorMod(headsetChoice+step,paired.size());headset.setValue(paired.get(headsetChoice).toString());
 }
 private void requestHeadset(UUID id,boolean add){
  if(id==null){notice=tr("invalid_id").getString();return;}
  var w=menu.device();
  if(add&&w!=null&&w.headphones.size()>=HeadphonePairings.MAX_LISTENERS&&!w.headphones.contains(id)){
   notice=tr("headset_full").getString();return;
  }
  pendingHeadset=id;pendingShouldExist=add;headsetWaitTicks=60;
  apply(add?"headphones:"+id:"headphones:remove:"+id,range());
  notice=tr("pair_sent").getString();
 }
 /** Only visible loaded blocks are inspected; no forced chunk loads or extra network packets. */
 private void discover(){
  var level=minecraft.level;if(level==null)return;
  List<Nearby> found=new ArrayList<>();Set<UUID> seen=new HashSet<>();var origin=menu.pos;
  // The client index is maintained on chunk/block-entity lifecycle events.
  // Avoid thousands of getBlockEntity calls each time the player presses Refresh.
  for(var tx:MediaClientIndex.wireless()){
   if(!tx.transmitter()||tx.network==null)continue;
   var at=tx.getBlockPos();int dx=at.getX()-origin.getX(),dy=at.getY()-origin.getY(),dz=at.getZ()-origin.getZ();
   if(Math.abs(dx)>12||Math.abs(dy)>5||Math.abs(dz)>12)continue;
   int squared=dx*dx+dy*dy+dz*dz;
   if(squared>tx.range*tx.range||!seen.add(tx.network))continue;
   int distance=(int)Math.round(Math.sqrt(squared));
   found.add(new Nearby(tx.network,tx.name==null||tx.name.isBlank()?tr("unnamed").getString():tx.name,distance));
  }
  found.sort(Comparator.comparingInt(Nearby::distance).thenComparing(Nearby::name));
  UUID selected=nearby.isEmpty()?null:nearby.get(choice).id();
  nearby=List.copyOf(found.stream().limit(64).toList());choice=0;
  if(selected!=null)for(int i=0;i<nearby.size();i++)if(nearby.get(i).id().equals(selected)){choice=i;break;}
  notice=nearby.isEmpty()?tr("none_nearby").getString():tr("found").getString()+" "+nearby.size();
  updateDiscovery();
 }
 private void updateDiscovery(){
  if(connect==null)return;
  connect.active=!nearby.isEmpty();
  if(prev!=null)prev.active=nearby.size()>1;
  if(next!=null)next.active=nearby.size()>1;
 }

 public LegacyWirelessScreen(WirelessMenu m,Inventory inv,Component name){super(m,inv,name);imageWidth=302;imageHeight=232;}
 private Component tr(String k){return Component.translatable("wireless.custommusic."+k);}
 private void apply(String input,int desiredRange){Network.send(Network.packet(7,menu.pos,"",input,desiredRange,new byte[0]));}
 private int range(){try{return Math.clamp(Integer.parseInt(range.getValue().strip()),1,128);}catch(Exception ex){return 64;}}
 private static UUID uuid(String text){try{return UUID.fromString(text.strip());}catch(Exception e){return null;}}
 @Override protected void init(){super.init();var device=menu.device();boolean tx=device!=null&&device.transmitter();
  addRenderableWidget(new StudioUi.ActionButton(leftPos+190,topPos+8,100,18,tr("copy").getString(),()->{var w=menu.device();if(w!=null)minecraft.keyboardHandler.setClipboard(w.network.toString());}));
  value=addRenderableWidget(new EditBox(font,leftPos+12,topPos+57,278,18,tr(tx?"name":"bind")));value.setMaxLength(tx?48:36);
  addRenderableWidget(new StudioUi.ActionButton(leftPos+194,topPos+84,96,18,tr(tx?"apply":"paste").getString(),()->{
   if(tx)apply(value.getValue(),range());else{String text=minecraft.keyboardHandler.getClipboard();if(uuid(text)!=null)value.setValue(text.strip());}
  }));
  range=addRenderableWidget(new EditBox(font,leftPos+12,topPos+84,64,18,tr("range")));range.setMaxLength(3);range.visible=tx;
  if(!tx)addRenderableWidget(new StudioUi.ActionButton(leftPos+85,topPos+84,100,18,tr("apply").getString(),()->{if(uuid(value.getValue())!=null){awaiting=uuid(value.getValue());waitTicks=60;notice=tr("connecting").getString();apply(value.getValue(),64);}else notice=tr("invalid_id").getString();}));
  headset=addRenderableWidget(new EditBox(font,leftPos+12,topPos+148,198,18,tr("headset")));headset.setMaxLength(36);headset.visible=tx;
  var pasteHeadset=addRenderableWidget(new StudioUi.ActionButton(leftPos+213,topPos+148,77,18,tr("paste").getString(),()->{
    String clip=minecraft.keyboardHandler.getClipboard();if(uuid(clip)!=null)headset.setValue(clip.strip());else notice=tr("invalid_id").getString();
  }));pasteHeadset.visible=tx;
  var pair=addRenderableWidget(new StudioUi.ActionButton(leftPos+12,topPos+173,86,20,tr("pair_headset").getString(),()->requestHeadset(uuid(headset.getValue()),true)));pair.visible=tx;
  var removeHeadset=addRenderableWidget(new StudioUi.ActionButton(leftPos+102,topPos+173,85,20,tr("remove_headset").getString(),()->requestHeadset(uuid(headset.getValue()),false)));removeHeadset.visible=tx;
  var cycleHeadset=addRenderableWidget(new StudioUi.ActionButton(leftPos+191,topPos+173,99,20,tr("next_headset").getString(),()->selectHeadset(1)));cycleHeadset.visible=tx;
  if(!tx){
   prev=addRenderableWidget(new StudioUi.ActionButton(leftPos+12,topPos+173,30,20,"◀",()->{if(!nearby.isEmpty()){choice=Math.floorMod(choice-1,nearby.size());updateDiscovery();}}));
   next=addRenderableWidget(new StudioUi.ActionButton(leftPos+45,topPos+173,30,20,"▶",()->{if(!nearby.isEmpty()){choice=(choice+1)%nearby.size();updateDiscovery();}}));
   connect=addRenderableWidget(new StudioUi.ActionButton(leftPos+78,topPos+173,89,20,tr("connect").getString(),()->{
    if(!nearby.isEmpty()){
     awaiting=nearby.get(choice).id();waitTicks=60;notice=tr("connecting").getString();apply(awaiting.toString(),64);
    }
   }));
   scan=addRenderableWidget(new StudioUi.ActionButton(leftPos+170,topPos+173,62,20,tr("rescan").getString(),this::discover));
   discover();
  }
  var unlink=addRenderableWidget(new StudioUi.ActionButton(leftPos+235,topPos+173,55,20,tr("unlink").getString(),()->{
    if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,0);
    awaiting=null;waitTicks=0;notice=tr("disconnecting").getString();
  }));unlink.visible=!tx;
  addRenderableWidget(new StudioUi.ActionButton(leftPos+12,topPos+203,278,20,Component.translatable("gui.done").getString(),this::onClose));
 }
 @Override protected void containerTick(){
  super.containerTick();var w=menu.device();if(w==null)return;
  if(!hydrated){value.setValue(w.transmitter()?w.name:w.bound==null?"":w.bound.toString());range.setValue(""+w.range);if(w.transmitter()&&headset!=null)selectHeadset(0);hydrated=true;}
  if(awaiting!=null){
   if(awaiting.equals(w.bound)){notice=tr("link_success").getString();awaiting=null;waitTicks=0;}
   else if(--waitTicks<=0){notice=tr("link_failed").getString();awaiting=null;}
  }
  if(pendingHeadset!=null){
   if(w.headphones.contains(pendingHeadset)==pendingShouldExist){
    notice=tr(pendingShouldExist?"headset_linked":"headset_removed").getString();
    if(!pendingShouldExist)selectHeadset(0);
    pendingHeadset=null;headsetWaitTicks=0;
   }else if(--headsetWaitTicks<=0){notice=tr("link_failed").getString();pendingHeadset=null;}
  }
 }
 @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
 @Override protected void renderLabels(GuiGraphics g,int x,int y){var device=menu.device();boolean tx=device!=null&&device.transmitter();g.drawString(font,title,10,8,StudioUi.INK,false);
  g.drawString(font,tr("device_id"),12,27,StudioUi.MUTED,false);
  if(device!=null)g.drawString(font,font.plainSubstrByWidth(device.network.toString(),275),12,38,StudioUi.GREEN,false);
  g.drawString(font,tr(tx?"name":"bind"),12,48,StudioUi.MUTED,false);
  if(tx){g.drawString(font,tr("range"),82,89,StudioUi.MUTED,false);g.drawString(font,tr("headset_hint"),12,113,StudioUi.MUTED,false);g.drawString(font,tr("headset").getString()+" "+device.headphones.size()+"/"+HeadphonePairings.MAX_LISTENERS,12,137,StudioUi.MUTED,false);}
  else{g.drawString(font,tr("receiver_hint"),12,113,StudioUi.MUTED,false);
   if(!nearby.isEmpty()){Nearby found=nearby.get(choice);String info=(choice+1)+"/"+nearby.size()+" · "+found.name()+" · "+found.distance()+"m";g.drawString(font,font.plainSubstrByWidth(info,275),12,137,StudioUi.INK,false);}
   else g.drawWordWrap(font,tr("receiver_help"),12,136,275,StudioUi.MUTED);
  }
  String message=notice.isBlank()?tr(tx?"public_note":device!=null&&device.bound!=null?"connected":"disconnected").getString():notice;
  g.drawString(font,font.plainSubstrByWidth(message,278),12,195,StudioUi.GREEN,false);
 }
 @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){super.render(g,mouseX,mouseY,partial);renderTooltip(g,mouseX,mouseY);}
}
