package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

public final class CinemaControllerScreen extends AbstractContainerScreen<CinemaControllerMenu> {
 private boolean scenes,schedule;private int pending,previousPhase=-1;private Button save,apply,delete,fade;private final Button[] slots=new Button[4];
 public CinemaControllerScreen(CinemaControllerMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=288;imageHeight=210;}
 private Component tr(String key,Object...args){return Component.translatable("cinema.custommusic."+key,args);}
 private Component group(String key){return Component.translatable("groups.custommusic."+key);}
 private void command(int value){if(minecraft.gameMode!=null&&minecraft.player!=null&&minecraft.player.containerMenu==menu)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,value);}
 private Button button(Component name,int x,int y,int w,Runnable click){return addRenderableWidget(StudioUi.button(name,b->click.run()).bounds(leftPos+x,topPos+y,w,18).build());}
 private void confirm(int action){pending=action;rebuildWidgets();}
 private void toggle(){scenes=!scenes;schedule=false;pending=0;rebuildWidgets();}
 private void scheduleTab(){schedule=!schedule;scenes=false;pending=0;previousPhase=-1;rebuildWidgets();}
 @Override protected void init(){
  imageHeight=Math.max(170,Math.min(210,height-6));super.init();save=apply=delete=fade=null;
  if(schedule){
   button(Component.translatable("gui.back"),174,4,104,this::scheduleTab);var c=menu.controller();int phase=c==null?0:c.programPhase();previousPhase=phase;
   if(pending!=0){button(group("confirm"),10,103,130,()->{command(pending);confirm(0);});button(group("cancel"),148,103,130,()->confirm(0));}
   else if(phase==0){String[] at={"06:00","12:00","18:00","00:00"};for(int i=0;i<4;i++){int a=40+i;button(Component.literal(at[i]),10+(i%2)*138,48+(i/2)*24,130,()->confirm(a));}}
   else {if(phase==2)button(tr("schedule_ack"),10,103,130,()->confirm(44));button(group("cancel"),148,103,130,()->confirm(45));}
   return;
  }
  if(scenes)button(Component.translatable("gui.back"),174,4,104,this::toggle);
  else {button(tr("schedule"),112,4,82,this::scheduleTab);button(tr("scenes"),196,4,82,this::toggle);}
  if(scenes){
   for(int i=0;i<4;i++){int n=i;slots[i]=button(Component.literal(""+(i+1)),10+68*i,28,64,()->{if(pending!=0)confirm(0);command(30+n);});}
   if(pending!=0){
    button(group("confirm"),10,118,130,()->{command(pending);confirm(0);});
    button(group("cancel"),148,118,130,()->confirm(0));
   }else{
    save=button(group("save"),10,118,85,()->{if(menu.sceneData(1)!=0)confirm(35);else command(35);});
    apply=button(tr("scene_apply"),101,118,85,()->command(36));
    delete=button(group("delete"),192,118,86,()->confirm(37));
   }availability();return;
  }
  button(tr("bind"),10,26,268,()->command(0));button(tr("start"),10,49,130,()->command(1));button(tr("stop"),148,49,130,()->command(2));
  fade=button(tr("fade",""),10,117,268,()->command(38));
  for(int i=0;i<2;i++){int action=3+i*2;button(Component.literal("−"),10,74+i*22,25,()->command(action));button(Component.literal("+"),253,74+i*22,25,()->command(action+1));}
 }
 private void availability(){if(!scenes){if(fade!=null){var c=menu.controller();fade.active=c!=null&&!c.running&&!c.lightBusy();if(c!=null)fade.setMessage(tr("fade",Component.translatable("access.custommusic."+(c.gradualLight?"on":"off"))));}return;}int n=menu.sceneData(0);if(save!=null){save.active=n>0&&menu.sceneData(7)==1;apply.active=n>0&&menu.sceneData(8)==1;delete.active=n>0&&menu.sceneData(1)==1;}}
 @Override protected void containerTick(){super.containerTick();if(schedule&&menu.controller()!=null&&previousPhase!=menu.controller().programPhase()){pending=0;rebuildWidgets();}availability();}
 @Override public boolean keyPressed(int key,int scan,int modifiers){if(key==256&&schedule){if(pending!=0)confirm(0);else scheduleTab();return true;}if(key==256&&scenes){if(pending!=0)confirm(0);else toggle();return true;}return super.keyPressed(key,scan,modifiers);}
 protected void renderBg(GuiGraphics g,float p,int x,int y){StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);}
 private void row(GuiGraphics g,Component value,int y,int color){g.drawString(font,font.plainSubstrByWidth(value.getString(),268),10,y,color,false);}
 private String delta(int i){return "Δ("+menu.sceneData(i)+", "+menu.sceneData(i+1)+", "+menu.sceneData(i+2)+")";}
 protected void renderLabels(GuiGraphics g,int x,int y){
  g.drawString(font,font.plainSubstrByWidth((schedule?tr("schedule"):scenes?tr("scenes"):title).getString(),scenes||schedule?157:99),10,9,StudioUi.INK,false);var c=menu.controller();if(c==null)return;
  if(schedule){int phase=c.programPhase();row(g,phase==0?tr("schedule_pick"):CinemaWaitingCard.line(phase,c.programDue(),c.getLevel().getDayTime()),30,StudioUi.INK);
   if(pending>=40&&pending<=43){String[] at={"06:00","12:00","18:00","00:00"};row(g,Component.literal(at[pending-40]),67,StudioUi.COPPER);}
   else if(pending!=0)row(g,pending==44?tr("schedule_ack"):group("cancel"),67,StudioUi.COPPER);
   row(g,menu.scheduleDenied()?tr("schedule_denied"):tr("schedule_safe"),139,menu.scheduleDenied()?StudioUi.RED:StudioUi.MUTED);return;}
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
  g.drawCenteredString(font,tr("show_light",c.showLight),144,79,StudioUi.INK);g.drawCenteredString(font,tr("idle_light",c.idleLight),144,101,StudioUi.INK);
  row(g,tr(c.running?"running":"idle"),140,StudioUi.GREEN);String target=c.target==null?"—":c.target.getX()+", "+c.target.getY()+", "+c.target.getZ();row(g,tr("target",target),153,StudioUi.MUTED);if(imageHeight>=189)row(g,tr("redstone"),169,StudioUi.MUTED);
 }
 public void render(GuiGraphics g,int x,int y,float p){availability();super.render(g,x,y,p);renderTooltip(g,x,y);}
}
