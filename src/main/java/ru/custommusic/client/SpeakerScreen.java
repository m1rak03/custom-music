package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
public final class SpeakerScreen extends AbstractContainerScreen<SpeakerMenu>{
 private Button power,source,unlink,group,prev,pause,next,video,channel,test,redstone;
 private SpeakerEntity probeTarget;
 private SpeakerWiringProbe.Observation observation;
 private WireContinuity.Face probeFace=WireContinuity.Face.EAST;
 private final Button[] faceButtons=new Button[6];
 private int probeTicks;
 private boolean lostProbe;
 private static final String[] AXES={"Y−","Y+","Z−","Z+","X−","X+"};
 private static Component probe(String k,Object... args){return Component.translatable("cabletest.custommusic."+k,args);}
 private boolean probeCurrent(){return !lostProbe&&minecraft!=null&&minecraft.screen==this&&SpeakerWiringProbe.current(minecraft.player,menu,probeTarget);}
 private void invalidateProbe(){
     lostProbe=true;observation=null;
     for(var b:faceButtons)if(b!=null)b.active=false;
 }
 private void readProbe(){
     if(!probeCurrent()){invalidateProbe();return;}
     observation=SpeakerWiringProbe.read(minecraft.player,menu,probeTarget,probeFace);
     if(observation==null)invalidateProbe();else probeTicks=10;
 }
 private void openProbe(){
     var target=menu.speaker();
     if(minecraft==null||!SpeakerWiringProbe.current(minecraft.player,menu,target))return;
     probeTarget=target;probeFace=WireContinuity.Face.EAST;lostProbe=false;rebuildWidgets();
 }
 private void backFromProbe(){
     if(!probeCurrent()){super.onClose();return;}
     probeTarget=null;observation=null;rebuildWidgets();
 }
 private void initProbe(){
     for(var face:WireContinuity.Face.values()){
         int i=face.ordinal();
         faceButtons[i]=addRenderableWidget(StudioUi.button(Component.literal(AXES[i]),b->{
             if(!probeCurrent()){invalidateProbe();return;}
             probeFace=face;readProbe();for(var f:WireContinuity.Face.values())faceButtons[f.ordinal()].active=!lostProbe&&f!=probeFace;
         }).bounds(leftPos+9+45*i,topPos+35,42,18).tooltip(net.minecraft.client.gui.components.Tooltip.create(probe("side").copy().append(": "+AXES[i]))).build());
         faceButtons[i].active=!lostProbe&&face!=probeFace;
     }
     addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->backFromProbe()).bounds(leftPos+imageWidth-87,topPos+153,78,18).build());
     readProbe();
 }
 private void lines(GuiGraphics g,Component c,int x,int y,int color,int count){
     var rows=font.split(c,imageWidth-x-10);for(int i=0;i<Math.min(rows.size(),count);i++)g.drawString(font,rows.get(i),x,y+9*i,color,false);
 }
 private void drawProbe(GuiGraphics g){
     if(!probeCurrent())invalidateProbe();
     lines(g,probe("title"),9,6,StudioUi.INK,1);lines(g,probe("side"),9,23,StudioUi.MUTED,1);
     var o=observation;if(o==null){lines(g,probe("unknown"),9,61,StudioUi.COPPER,2);return;}
     var line=o.trace();
     Component summary=switch(line.state()){
       case CONTACT->Component.translatable(line.family()==WireContinuity.Family.MEDIA?"block.custommusic.media_cable":"block.custommusic.audio_cable").append(" · ").append(probe("segments",line.segments()));
       case NO_CABLE->probe("none");case UNKNOWN->probe("unknown");case NO_CONTACT->probe("no_contact");};
     lines(g,summary,9,58,line.state()==WireContinuity.State.CONTACT?StudioUi.GREEN:StudioUi.COPPER,2);
     if(line.state()==WireContinuity.State.CONTACT&&(line.limited()||line.unseen()))lines(g,probe("partial"),9,78,StudioUi.COPPER,2);
     lines(g,Component.translatable("cinema.custommusic.channel."+o.channel().name().toLowerCase(java.util.Locale.ROOT)),9,97,StudioUi.INK,1);
     Component route=o.route()==SpeakerWiringProbe.Route.UNLINKED?Component.translatable("speaker.custommusic.network.unlinked")
         :Component.translatable("topology.custommusic.status."+o.route().name().toLowerCase(java.util.Locale.ROOT));
     lines(g,probe("route",route),9,109,StudioUi.MUTED,2);
     lines(g,probe("scope"),9,129,StudioUi.MUTED,3);
 }
 @Override public boolean keyPressed(int key,int scan,int mods){
    if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE&&probeTarget!=null){backFromProbe();return true;}
    return super.keyPressed(key,scan,mods);
 }
 private final Button[] minus=new Button[6],plus=new Button[6];
 public SpeakerScreen(SpeakerMenu m,Inventory i,Component t){super(m,i,t);imageWidth=290;imageHeight=238;}
 private String tr(String k){return Component.translatable("audio.custommusic."+k).getString();}
 private void action(int id){if(probeTarget==null&&minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
 private Button button(int x,int y,int width,String label,int id){return addRenderableWidget(new StudioUi.ActionButton(leftPos+x,topPos+y,width,18,label,()->action(id)));}
 protected void init(){imageHeight=probeTarget!=null?176:238;super.init();if(probeTarget!=null){initProbe();return;}
     redstone=addRenderableWidget(StudioUi.button(Component.translatable("speaker.redstone.custommusic.off"),b->action(21)).bounds(leftPos+166,topPos+3,114,18).build());
     power=button(10,24,140,"…",0);
     test=addRenderableWidget(StudioUi.button(probe("title"),b->openProbe()).bounds(leftPos+156,topPos+24,124,18).tooltip(net.minecraft.client.gui.components.Tooltip.create(probe("scope"))).build());for(int row=0;row<6;row++){int id=row==0?1:row==1?5:row==2?7:row==3?9:row==4?11:13;minus[row]=button(10,47+row*22,25,"−",id);plus[row]=button(255,47+row*22,25,"+",id+1);}source=button(10,184,130,tr("source"),3);unlink=button(150,184,130,tr("unlink"),4);group=button(10,184,270,tr("group"),15);prev=button(10,207,70,"<",17);pause=button(85,207,120,tr("pause"),16);next=button(210,207,70,">",18);video=button(10,207,130,Component.translatable("cinema.custommusic.video_input").getString(),20);channel=button(150,207,130,"…",19);containerTick();}
 protected void containerTick(){super.containerTick();
     if(probeTarget!=null){if(!probeCurrent())invalidateProbe();else if(--probeTicks<=0)readProbe();return;}
     if(power==null)return;var w=menu.speaker();boolean emits=w==null||w.equipment().emits(),control=w!=null&&w.equipment().transport();boolean dj=w!=null&&w.equipment()==AudioEquipment.DJ;
     redstone.visible=w!=null&&emits;redstone.active=redstone.visible;
     if(redstone.visible){
         String key="speaker.redstone.custommusic."+w.redstoneMode().name().toLowerCase(java.util.Locale.ROOT);
         redstone.setMessage(Component.translatable("speaker.redstone.custommusic.mode",Component.translatable(key)));
         redstone.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(key+"_tip")));
     }
     test.visible=w!=null&&emits;test.active=test.visible;power.setWidth(test.visible?140:270);source.visible=emits||dj;unlink.visible=emits;group.visible=!emits;group.setX(leftPos+(dj?150:10));group.setWidth(dj?130:270);prev.visible=pause.visible=next.visible=control;video.visible=channel.visible=emits;if(w!=null){channel.setMessage(Component.translatable("cinema.custommusic.channel."+w.mediaRole.name().toLowerCase()));source.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("speaker.custommusic.network."+w.networkState)));}minus[1].active=plus[1].active=emits;minus[5].active=plus[5].active=w!=null&&(w.equipment()==AudioEquipment.SUB||!emits);if(w!=null)power.setMessage(Component.translatable(w.enabled?"speaker.custommusic.on":"speaker.custommusic.off"));}
 protected void renderBg(GuiGraphics g,float p,int x,int y){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
 protected void renderLabels(GuiGraphics g,int x,int y){if(probeTarget!=null){drawProbe(g);return;}g.drawString(font,font.plainSubstrByWidth(title.getString(),redstone!=null&&redstone.visible?148:imageWidth-20),10,7,StudioUi.INK,false);var w=menu.speaker();if(w==null)return;String[] lines={tr("volume")+": "+w.volumePercent+"%",tr("range")+": "+(w.equipment().emits()?w.soundRange:"—"),tr("bass")+": "+w.bassDb+" "+Component.translatable("unit.custommusic.db").getString(),tr("mid")+": "+w.midDb+" "+Component.translatable("unit.custommusic.db").getString(),tr("treble")+": "+w.trebleDb+" "+Component.translatable("unit.custommusic.db").getString(),tr("cutoff")+": "+w.cutoff+" "+Component.translatable("unit.custommusic.hz").getString()};for(int i=0;i<6;i++)StudioUi.centered(g,font,lines[i],145,52+i*22,StudioUi.INK);}
 public void render(GuiGraphics g,int x,int y,float p){super.render(g,x,y,p);renderTooltip(g,x,y);}
}
