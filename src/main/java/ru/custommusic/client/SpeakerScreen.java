package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
public final class SpeakerScreen extends AbstractContainerScreen<SpeakerMenu>{
 private Button power,source,unlink,group,prev,pause,next,video,channel;
 private final Button[] minus=new Button[6],plus=new Button[6];
 public SpeakerScreen(SpeakerMenu m,Inventory i,Component t){super(m,i,t);imageWidth=290;imageHeight=238;}
 private String tr(String k){return Component.translatable("audio.custommusic."+k).getString();}
 private void action(int id){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
 private Button button(int x,int y,int width,String label,int id){return addRenderableWidget(new StudioUi.ActionButton(leftPos+x,topPos+y,width,18,label,()->action(id)));}
 protected void init(){super.init();power=button(10,24,270,"…",0);for(int row=0;row<6;row++){int id=row==0?1:row==1?5:row==2?7:row==3?9:row==4?11:13;minus[row]=button(10,47+row*22,25,"−",id);plus[row]=button(255,47+row*22,25,"+",id+1);}source=button(10,184,130,tr("source"),3);unlink=button(150,184,130,tr("unlink"),4);group=button(10,184,270,tr("group"),15);prev=button(10,207,70,"<",17);pause=button(85,207,120,tr("pause"),16);next=button(210,207,70,">",18);video=button(10,207,130,Component.translatable("cinema.custommusic.video_input").getString(),20);channel=button(150,207,130,"…",19);containerTick();}
 protected void containerTick(){super.containerTick();if(power==null)return;var w=menu.speaker();boolean emits=w==null||w.equipment().emits(),control=w!=null&&w.equipment().transport();boolean dj=w!=null&&w.equipment()==AudioEquipment.DJ;source.visible=emits||dj;unlink.visible=emits;group.visible=!emits;group.setX(leftPos+(dj?150:10));group.setWidth(dj?130:270);prev.visible=pause.visible=next.visible=control;video.visible=channel.visible=emits;if(w!=null){channel.setMessage(Component.translatable("cinema.custommusic.channel."+w.mediaRole.name().toLowerCase()));source.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("speaker.custommusic.network."+w.networkState)));}minus[1].active=plus[1].active=emits;minus[5].active=plus[5].active=w!=null&&(w.equipment()==AudioEquipment.SUB||!emits);if(w!=null)power.setMessage(Component.translatable(w.enabled?"speaker.custommusic.on":"speaker.custommusic.off"));}
 protected void renderBg(GuiGraphics g,float p,int x,int y){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
 protected void renderLabels(GuiGraphics g,int x,int y){g.drawString(font,title,10,7,StudioUi.INK,false);var w=menu.speaker();if(w==null)return;String[] lines={tr("volume")+": "+w.volumePercent+"%",tr("range")+": "+(w.equipment().emits()?w.soundRange:"—"),tr("bass")+": "+w.bassDb+" "+Component.translatable("unit.custommusic.db").getString(),tr("mid")+": "+w.midDb+" "+Component.translatable("unit.custommusic.db").getString(),tr("treble")+": "+w.trebleDb+" "+Component.translatable("unit.custommusic.db").getString(),tr("cutoff")+": "+w.cutoff+" "+Component.translatable("unit.custommusic.hz").getString()};for(int i=0;i<6;i++)StudioUi.centered(g,font,lines[i],145,52+i*22,StudioUi.INK);}
 public void render(GuiGraphics g,int x,int y,float p){super.render(g,x,y,p);renderTooltip(g,x,y);}
}
