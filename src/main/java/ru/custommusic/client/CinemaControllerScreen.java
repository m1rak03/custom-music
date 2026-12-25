package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class CinemaControllerScreen extends ScalableControlMenuScreen<CinemaControllerMenu> {
 private boolean scenes,schedule,tickets,mirrors;private int pending,previousPhase=-1,previousAuto=-1,ticketView=-1,mirrorView=-1;private Button save,apply,delete,fade;private final Button[] slots=new Button[4];
 public CinemaControllerScreen(CinemaControllerMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=288;imageHeight=210;}
 private Component tr(String key,Object...args){return Component.translatable("cinema.custommusic."+key,args);}
 private Component group(String key){return Component.translatable("groups.custommusic."+key);}
 private void command(int value){if(minecraft.gameMode!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,value);}
 private Button button(Component name,int x,int y,int w,Runnable click){return addRenderableWidget(StudioUi.button(name,b->click.run()).bounds(leftPos+x,topPos+y,w,18).build());}
 private void confirm(int action){pending=action;rebuildWidgets();}
 private void toggle(){scenes=!scenes;mirrors=schedule=tickets=false;pending=0;rebuildWidgets();}
 private void scheduleTab(){schedule=!schedule;mirrors=scenes=tickets=false;pending=0;previousPhase=-1;rebuildWidgets();}
 private void ticketTab(){tickets=!tickets;mirrors=scenes=schedule=false;pending=0;rebuildWidgets();}
 private void mirrorTab(){mirrors=!mirrors;scenes=schedule=tickets=false;pending=0;rebuildWidgets();}
 private int role(){return menu.ticketData(0);}
 private int version(){return java.util.Arrays.hashCode(java.util.stream.IntStream.range(0,7).map(menu::ticketData).toArray());}
 @Override protected void init(){
  imageHeight=210;super.init();save=apply=delete=fade=null;ticketView=version();var mirrorController=menu.controller();mirrorView=mirrorController==null?0:mirrorController.mirrorCount();
  if(mirrors){
   button(Component.translatable("gui.back"),174,4,104,this::mirrorTab);
   if(menu.ticketData(1)!=1)return;
   if(pending!=0){button(group("confirm"),10,100,130,()->{command(pending);confirm(0);});button(group("cancel"),148,100,130,()->confirm(0));}
   else button(tr(mirrorView==0?"mirror_link":"mirror_unlink"),10,78,268,()->confirm(mirrorView==0?60:61));return;
  }
  if(tickets){
   button(Component.translatable("gui.back"),174,4,104,this::ticketTab);
   boolean owner=menu.ticketData(1)==1,locked=menu.ticketData(2)==1;int mine=menu.ticketData(4),selected=menu.ticketData(6);
   if(pending!=0){button(group("confirm"),10,104,130,()->{command(pending);confirm(0);});button(group("cancel"),148,104,130,()->confirm(0));return;}
   if(owner){
    button(tr("ticket_lock",Component.translatable("access.custommusic."+(locked?"on":"off"))),10,50,268,()->confirm(50));
    if(locked){button(tr("ticket_next"),10,76,268,()->command(52));if(selected==1){button(tr("ticket_guest"),10,104,130,()->confirm(53));button(tr("ticket_host"),148,104,130,()->confirm(54));}
    if(selected!=0)button(tr("ticket_revoke"),10,128,268,()->confirm(55));}
   }else if(locked){button(tr(mine>=2?"ticket_collect":"ticket_request"),10,60,268,()->command(51));if(mine==1)button(group("cancel"),10,85,268,()->confirm(56));}
   return;
  }
  if(schedule){
   button(Component.translatable("gui.back"),174,4,104,this::scheduleTab);var c=menu.controller();int phase=c==null?0:c.programPhase();previousPhase=phase;previousAuto=menu.autoState();
   if(role()<3)return;
   if(pending!=0){button(group("confirm"),10,103,130,()->{command(pending);confirm(0);});button(group("cancel"),148,103,130,()->confirm(0));}
   else if(phase==0){String[] at={"06:00","12:00","18:00","00:00"};for(int i=0;i<4;i++){int a=40+i;button(Component.literal(at[i]),10+(i%2)*138,48+(i/2)*24,130,()->confirm(a));}}
   else {if(phase==1&&menu.ticketData(1)==1){
     int state=menu.autoState();
     if(state==1){button(tr("auto_arm"),10,77,130,()->command(48));button(group("cancel"),148,77,130,()->command(49));}
     else button(tr(state==2?"auto_disarm":"auto_preview"),10,77,268,()->command(state==2?49:47));
    }if(phase==2)button(tr("schedule_ack"),10,103,130,()->confirm(44));button(group("cancel"),148,103,130,()->confirm(45));}
   return;
  }
  if(scenes)button(Component.translatable("gui.back"),174,4,104,this::toggle);
  else {button(tr("tickets"),75,4,65,this::ticketTab);button(tr("schedule"),144,4,66,this::scheduleTab);button(tr("scenes"),214,4,64,this::toggle);}
  if(scenes){
   if(role()==0)return;for(int i=0;i<4;i++){int n=i;slots[i]=button(Component.literal(""+(i+1)),10+68*i,28,64,()->{if(pending!=0)confirm(0);command(30+n);});}
   if(pending!=0){
    button(group("confirm"),10,118,130,()->{command(pending);confirm(0);});
    button(group("cancel"),148,118,130,()->confirm(0));
   }else{
    if(role()>=3)save=button(group("save"),10,118,85,()->{if(menu.sceneData(1)!=0)confirm(35);else command(35);});
    if(role()>=2)apply=button(tr("scene_apply"),101,118,85,()->command(36));
    if(role()>=3)delete=button(group("delete"),192,118,86,()->confirm(37));
   }availability();return;
  }
  if(role()<2)return;if(role()>=3)button(tr("bind"),10,26,menu.ticketData(1)==1?166:268,()->command(0));if(menu.ticketData(1)==1)button(tr("mirrors"),184,26,94,this::mirrorTab);button(tr("start"),10,49,130,()->command(1));button(tr("stop"),148,49,130,()->command(2));
  fade=button(tr("fade",""),10,117,268,()->command(38));
  for(int i=0;i<2;i++){int action=3+i*2;button(Component.literal("−"),10,74+i*22,25,()->command(action));button(Component.literal("+"),253,74+i*22,25,()->command(action+1));}
 }
 private void availability(){if(!scenes){if(fade!=null){var c=menu.controller();fade.active=c!=null&&!c.running&&!c.lightBusy();if(c!=null)fade.setMessage(tr("fade",Component.translatable("access.custommusic."+(c.gradualLight?"on":"off"))));}return;}int n=menu.sceneData(0);if(save!=null)save.active=n>0&&menu.sceneData(7)==1;if(apply!=null)apply.active=n>0&&menu.sceneData(8)==1;if(delete!=null)delete.active=n>0&&menu.sceneData(1)==1;}
 @Override protected void containerTick(){super.containerTick();if(ticketView!=version()){pending=0;rebuildWidgets();}if(mirrors&&menu.controller()!=null&&mirrorView!=menu.controller().mirrorCount()){pending=0;rebuildWidgets();}if(schedule&&menu.controller()!=null&&(previousPhase!=menu.controller().programPhase()||previousAuto!=menu.autoState())){pending=0;rebuildWidgets();}availability();}
 @Override public boolean keyPressed(int key,int scan,int modifiers){if(key==256&&mirrors){if(pending!=0)confirm(0);else mirrorTab();return true;}if(key==256&&tickets){if(pending!=0)confirm(0);else ticketTab();return true;}if(key==256&&schedule){if(pending!=0)confirm(0);else scheduleTab();return true;}if(key==256&&scenes){if(pending!=0)confirm(0);else toggle();return true;}return super.keyPressed(key,scan,modifiers);}
 protected void renderBg(GuiGraphics g,float p,int x,int y){
  StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
  if(mirrors||tickets||schedule||scenes){
   StudioUi.panel(g,leftPos+6,topPos+24,276,116);
   StudioUi.panel(g,leftPos+6,topPos+141,276,45);
  }else{
   StudioUi.panel(g,leftPos+6,topPos+24,276,112);
   StudioUi.panel(g,leftPos+6,topPos+138,276,45);
  }
 }
 private void row(GuiGraphics g,Component value,int y,int color){StudioUi.label(g,font,value,10,y,268,color);}
 private String delta(int i){return "Δ("+menu.sceneData(i)+", "+menu.sceneData(i+1)+", "+menu.sceneData(i+2)+")";}
 protected void renderLabels(GuiGraphics g,int x,int y){
  StudioUi.label(g,font,mirrors?tr("mirrors"):tickets?tr("tickets"):schedule?tr("schedule"):scenes?tr("scenes"):title,10,9,scenes||schedule||tickets||mirrors?157:60,StudioUi.INK);var c=menu.controller();if(c==null)return;
  if(mirrors){row(g,tr("mirror_count",c.mirrorCount()),30,StudioUi.INK);row(g,tr("mirror_local"),45,StudioUi.MUTED);row(g,tr("mirror_audio"),60,StudioUi.MUTED);
   if(pending!=0)row(g,tr(pending==60?"mirror_link":"mirror_unlink"),80,StudioUi.COPPER);
   row(g,menu.scheduleDenied()?tr("mirror_denied"):tr("mirror_session"),144,menu.scheduleDenied()?StudioUi.RED:StudioUi.MUTED);return;
  }
  if(tickets){int my=menu.ticketData(4),selected=menu.ticketData(6),code=menu.ticketData(1)==1?menu.ticketData(5):menu.ticketData(3);String[] roles={"ticket_locked","ticket_guest","ticket_host","ticket_owner","ticket_open"};
   row(g,tr(roles[Math.clamp(role(),0,4)]),28,StudioUi.INK);
   if(pending!=0){
    var action=switch(pending){case 50->tr("ticket_lock",Component.translatable("access.custommusic."+(menu.ticketData(2)==0?"on":"off")));case 53->tr("ticket_guest");case 54->tr("ticket_host");case 55->tr("ticket_revoke");default->group("cancel");};
    row(g,Component.literal((code==0?"":"#"+code+" · ")+action.getString()),70,StudioUi.COPPER);if(pending==50&&menu.ticketData(2)==1)row(g,tr("ticket_reset"),84,StudioUi.RED);
   }
   else if(code!=0){int state=menu.ticketData(1)==1?selected:my;row(g,Component.literal("#"+code+" · "+tr(state==1?"ticket_pending":state==2?"ticket_guest":"ticket_host").getString()),menu.ticketData(1)==1?94:45,StudioUi.COPPER);}
   row(g,menu.ticketData(7)==2?tr("ticket_denied"):tr("ticket_scope"),155,menu.ticketData(7)==2?StudioUi.RED:StudioUi.MUTED);return;
  }
  if(role()==0){row(g,tr("ticket_locked"),55,StudioUi.COPPER);row(g,tr("ticket_scope"),73,StudioUi.MUTED);return;}
  if(schedule){int phase=c.programPhase();row(g,phase==0?tr("schedule_pick"):CinemaWaitingCard.line(phase,c.programDue(),c.getLevel().getDayTime()),30,StudioUi.INK);
   if(pending>=40&&pending<=43){String[] at={"06:00","12:00","18:00","00:00"};row(g,Component.literal(at[pending-40]),67,StudioUi.COPPER);}
   else if(pending!=0)row(g,pending==44?tr("schedule_ack"):group("cancel"),67,StudioUi.COPPER);
   if(phase==1&&pending==0&&menu.autoState()==1)row(g,Component.literal(menu.autoLabel()),56,StudioUi.COPPER);
   row(g,menu.scheduleDenied()?tr("schedule_denied"):tr(menu.autoState()==2?"auto_armed":"schedule_safe"),139,menu.scheduleDenied()?StudioUi.RED:StudioUi.MUTED);return;}
  if(scenes){
   int n=menu.sceneData(0);if(n>0)g.fill(10+68*(n-1),47,74+68*(n-1),48,StudioUi.COPPER);
   if(menu.sceneData(8)==1){
    String[] ratios={Component.translatable("display.custommusic.auto").getString(),"16:9","21:9","4:3","9:16"};
    row(g,tr("target",delta(10)),54,StudioUi.INK);row(g,tr("scene_source",delta(13)),67,StudioUi.MUTED);
    row(g,Component.literal(tr("idle_light",menu.sceneData(2)).getString()+" · "+tr("show_light",menu.sceneData(3)).getString()),80,StudioUi.MUTED);
    row(g,Component.literal(Component.translatable("projector.custommusic.brightness",menu.sceneData(4)).getString()+" · "+ratios[Math.clamp(menu.sceneData(5),0,4)]),93,StudioUi.MUTED);
   }else row(g,n==0?tr("scene_select"):menu.sceneData(1)==0?tr("scene_empty"):tr("scene_unavailable"),55,StudioUi.MUTED);
   if(pending!=0)row(g,pending==35?tr("scene_overwrite"):tr("scene_delete"),105,StudioUi.COPPER);
   int result=menu.sceneData(6);row(g,result==1?Component.translatable("gui.done"):result==2?group("stale"):tr("scene_note"),145,result==2?StudioUi.RED:StudioUi.GREEN);return;
  }
  if(role()==1)row(g,tr("ticket_guest"),38,StudioUi.MUTED);StudioUi.centeredLabel(g,font,tr("show_light",c.showLight),144,79,210,StudioUi.INK);StudioUi.centeredLabel(g,font,tr("idle_light",c.idleLight),144,101,210,StudioUi.INK);
  row(g,tr(c.running?"running":"idle"),140,StudioUi.GREEN);String target=c.target==null?"—":c.target.getX()+", "+c.target.getY()+", "+c.target.getZ();row(g,tr("target",target),153,StudioUi.MUTED);if(imageHeight>=189)row(g,tr("redstone"),169,StudioUi.MUTED);
 }
 @Override protected void beforePanelRender(){availability();}
}
