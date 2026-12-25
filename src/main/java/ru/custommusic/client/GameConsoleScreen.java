package ru.custommusic.client;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.*;
import ru.custommusic.console.*;
/** Server-driven preview of the same pixels seen on the TV. No local simulation or record writes. */
public final class GameConsoleScreen extends ScalableControlMenuScreen<GameConsoleMenu>{
 private int sequence,ticks;
 private final Button[] games=new Button[3],stages=new Button[3];
 private Button launcher,connect,disconnect,reset,revoke,view;
 private boolean resetArmed,menuFocus,tvView,tvKeyDown;
 public GameConsoleScreen(GameConsoleMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=282;imageHeight=224;}
 private static Component tr(String k,Object... args){return Component.translatable("console.custommusic."+k,args);}
 private void action(int n){if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,n);}
 private Button button(int x,int y,int w,Component label,Runnable press){return addRenderableWidget(StudioUi.button(label,b->press.run()).bounds(leftPos+x,topPos+y,w,18).build());}
 @Override protected void init(){
  super.init();connect=button(10,24,84,menu.guest()?Component.translatable("console.dual.join"):tr("connect"),()->action(0));
  disconnect=button(98,24,84,menu.guest()?Component.translatable("console.dual.leave"):tr("disconnect"),()->action(31));
  revoke=button(186,24,86,Component.translatable("console.dual.revoke"),()->action(32));
  revoke.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("console.dual.revoke")));
  for(int i=0;i<3;i++){final int id=i;games[i]=button(10+i*88,46,84,tr("game"+i),()->action(10+id));stages[i]=button(10+i*44,166,40,Component.literal(""+(i+1)),()->action(20+id));}
  view=button(12,96,61,tr("tv_key"),this::toggleTvView);
  view.setTooltip(net.minecraft.client.gui.components.Tooltip.create(tr("tv_view")));
  launcher=button(144,166,128,tr("launcher"),()->action(1));
  reset=button(10,190,128,tr("reset"),()->{if(resetArmed){action(30);resetArmed=false;}else resetArmed=true;});
  button(144,190,128,Component.translatable("gui.done"),this::onClose);
  update();
 }
 private boolean key(int a,int b){long w=minecraft.getWindow().getWindow();return GLFW.glfwGetKey(w,a)==GLFW.GLFW_PRESS||GLFW.glfwGetKey(w,b)==GLFW.GLFW_PRESS;}
 @Override protected void containerTick(){
  super.containerTick();update();
  if(++ticks%2!=0||minecraft.screen!=this||!minecraft.isWindowActive()||!menu.stillValid(minecraft.player))return;
  var c=menu.console();if(c==null||c.menuFrame()==null||c.gameId()<0||menu.guest()&&!c.guestConnected())return;
  int mask=menuFocus?0:((key(GLFW.GLFW_KEY_LEFT,GLFW.GLFW_KEY_A)?ConsoleGame.LEFT:0)|(key(GLFW.GLFW_KEY_RIGHT,GLFW.GLFW_KEY_D)?ConsoleGame.RIGHT:0)|
   (key(GLFW.GLFW_KEY_UP,GLFW.GLFW_KEY_W)?ConsoleGame.UP:0)|(key(GLFW.GLFW_KEY_DOWN,GLFW.GLFW_KEY_S)?ConsoleGame.DOWN:0)|
   (key(GLFW.GLFW_KEY_SPACE,GLFW.GLFW_KEY_Z)?ConsoleGame.A:0)|(key(GLFW.GLFW_KEY_X,GLFW.GLFW_KEY_LEFT_SHIFT)?ConsoleGame.B:0));
  GameConsoleNetwork.send(menu,sequence++,mask);
 }
 /** Tab deliberately enters menu navigation; F6 or a click on the game preview returns to gameplay.
  * Gameplay keys must never act on an accidentally focused launch/reset button. */
 private boolean gameActive(){var c=menu.console();return c!=null&&c.menuFrame()!=null&&c.gameId()>=0;}
 private void toggleTvView(){
  if(!tvView&&!gameActive())return;
  tvView=!tvView;menuFocus=false;setFocused(null);update();
 }
 @Override public boolean keyPressed(int key,int scan,int mods){
  if(key==GLFW.GLFW_KEY_F8){if(!tvKeyDown)toggleTvView();tvKeyDown=true;return true;}
  if(tvView&&(key==GLFW.GLFW_KEY_TAB||key==GLFW.GLFW_KEY_F6))return true;
  if(key==GLFW.GLFW_KEY_F6){menuFocus=!menuFocus;setFocused(null);return true;}
  if(key==GLFW.GLFW_KEY_TAB){menuFocus=true;return super.keyPressed(key,scan,mods);}
  if(gameActive()&&!menuFocus&&switch(key){case GLFW.GLFW_KEY_LEFT,GLFW.GLFW_KEY_RIGHT,GLFW.GLFW_KEY_UP,GLFW.GLFW_KEY_DOWN,
      GLFW.GLFW_KEY_A,GLFW.GLFW_KEY_D,GLFW.GLFW_KEY_W,GLFW.GLFW_KEY_S,GLFW.GLFW_KEY_SPACE,GLFW.GLFW_KEY_Z,GLFW.GLFW_KEY_X,GLFW.GLFW_KEY_LEFT_SHIFT->true;default->false;})return true;
  return super.keyPressed(key,scan,mods);
 }
 @Override public boolean keyReleased(int key,int scan,int mods){
  if(key==GLFW.GLFW_KEY_F8){tvKeyDown=false;return true;}
  return super.keyReleased(key,scan,mods);
 }
 @Override protected boolean panelMouseDragged(double x,double y,int button,double dx,double dy){
  if(tvView){
   if((button==0||button==1)&&minecraft.player!=null)minecraft.player.turn(Math.clamp(dx,-120d,120d)*3,Math.clamp(dy,-120d,120d)*3);
   return true;
  }
  return super.panelMouseDragged(x,y,button,dx,dy);
 }
 @Override protected boolean panelMouseClicked(double x,double y,int b){
  if(tvView)return true;
  if(b==0&&gameActive()&&x>=leftPos+77&&x<leftPos+205&&y>=topPos+70&&y<topPos+142){menuFocus=false;setFocused(null);return true;}
  return super.panelMouseClicked(x,y,b);
 }
 private void update(){
  if(connect==null)return;var c=menu.console();boolean live=c!=null&&c.menuFrame()!=null;int game=live?c.gameId():-1;
  boolean guest=menu.guest(),joined=live&&c.guestConnected();
  connect.active=guest?live&&game==2&&!joined:!live;disconnect.active=guest?joined:live;launcher.active=!guest&&live&&game>=0;
  if(tvView&&game<0)tvView=false;
  for(var widget:children())if(widget instanceof Button b)b.visible=!tvView;
  view.visible=!tvView&&game>=0;
  revoke.visible=!tvView&&!guest;revoke.active=!guest;
  for(int i=0;i<3;i++){
   games[i].active=!guest&&live&&ConsoleGames.available(i)&&game!=i;
   int slot=game==0?i:game==1?4+i:8+i;
   stages[i].active=!guest&&live&&game>=0&&(i==0||c.best(slot-1)>0);
   var stageTip=game==0?tr("race_track"+i):game==1?Component.translatable("console.runner.stage"+i):game==2?Component.translatable("console.workshop.stage"+i):tr("stage",i+1);
   stages[i].setTooltip(net.minecraft.client.gui.components.Tooltip.create(stageTip));
  }
  reset.active=!guest&&live&&(game<0||c.finished());reset.setMessage(tr(resetArmed?"reset_confirm":"reset"));
  if(!reset.active)resetArmed=false;
 }
 /** Keep the validated server menu and sampled controller input, not its opaque panel.
  * In this mode the world itself is the display, with no replacement local simulation. */
 @Override protected void renderPanel(GuiGraphics g,int mx,int my,float partial){
  if(!tvView){super.renderPanel(g,mx,my,partial);return;}
  var line=tr("tv_return");int w=font.width(line),x=width/2,y=height-14;
  g.fill(x-w/2-4,y-2,x+(w+1)/2+4,y+10,0xb0111722);
  g.drawCenteredString(font,line,x,y,0xffeaf0ec);
 }
 @Override protected void panelTooltips(GuiGraphics g,int mx,int my,int x,int y){
  if(!tvView)super.panelTooltips(g,mx,my,x,y);
 }
 @Override protected void renderBg(GuiGraphics g,float p,int mx,int my){
  StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);StudioUi.panel(g,leftPos+8,topPos+68,266,77);
  var c=menu.console();var f=c==null?null:c.menuFrame();if(f!=null){
   int px=leftPos+77,py=topPos+70;
   for(int y=0;y<ConsoleFrame.H;y++)for(int x=0;x<ConsoleFrame.W;){
    int color=f.get(x,y),end=x+1;while(end<ConsoleFrame.W&&f.get(end,y)==color)end++;
    g.fill(px+x*2,py+y*2,px+end*2,py+y*2+2,0xff000000|ConsoleFrame.PALETTE[color]);x=end;
   }
  }
 }
 @Override protected void renderLabels(GuiGraphics g,int mx,int my){
  g.drawString(font,font.plainSubstrByWidth(title.getString(),250),10,7,StudioUi.INK,false);
  var c=menu.console();
  if(c==null||c.menuFrame()==null){g.drawCenteredString(font,tr("offline"),imageWidth/2,104,StudioUi.MUTED);return;}
  if(c.gameId()>=0){
   var metric=tr("stats",c.stage()+1,c.elapsed()/20,c.progress());g.drawCenteredString(font,font.plainSubstrByWidth(metric.getString(),260),imageWidth/2,146,StudioUi.INK);
   int slot=c.gameId()==0?c.stage():c.gameId()==1?4+c.stage():8+c.stage();int best=c.best(slot);
   if(best>0)g.drawString(font,tr("best",String.format(java.util.Locale.ROOT,"%.2f",best/20.0)),10,156,StudioUi.GREEN,false);
   if(c.finished())g.drawCenteredString(font,tr(c.progress()==100?"race_finish":"race_timeout"),imageWidth/2,104,StudioUi.GREEN);
  }else g.drawCenteredString(font,tr("signal"),imageWidth/2,146,StudioUi.MUTED);
  var controls=c.gameId()==2?(c.guestConnected()?Component.translatable(menu.guest()?"console.dual.guest_controls":"console.dual.owner_controls"):Component.translatable("console.workshop.controls")):
   c.gameId()==1?Component.translatable("console.runner.controls"):tr("controls");
  g.drawCenteredString(font,font.plainSubstrByWidth((menuFocus?"[F6 ▷] ":"[Tab ▣] ")+controls.getString(),266),imageWidth/2,211,StudioUi.MUTED);
  if(c.gameId()==2&&c.guestConnected())g.drawString(font,Component.literal(menu.guest()?"P2":"P1"),245,8,StudioUi.GREEN,false);
 }
}
