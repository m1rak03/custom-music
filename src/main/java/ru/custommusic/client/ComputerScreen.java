package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.*;

/** Windowed desktop; Chromium is the existing BrowserScreen, composed as a child surface. */
public final class ComputerScreen extends AbstractContainerScreen<ComputerMenu> {
 public enum App { BROWSER,MUSIC,DEVICES,VIDEO,SETTINGS }
 private final List<DesktopWindow> windows=new ArrayList<>();
 private final List<Hit> hits=new ArrayList<>();
 private EditBox home;
 private String notice="";
 private DesktopWindow dragging,resizing;
 private double grabX,grabY;
 private int devicePage;
 private boolean wasPowered;
 private record Hit(DesktopWindow window,int x,int y,int width,int height,Runnable action){boolean contains(double px,double py){return px>=x&&px<x+width&&py>=y&&py<y+height;}}
 private static final class DesktopWindow {
  final App app;int x,y,w,h;boolean minimized;BrowserScreen browser;
  DesktopWindow(App app,int x,int y,int w,int h){this.app=app;this.x=x;this.y=y;this.w=w;this.h=h;}
  boolean contains(double px,double py){return !minimized&&px>=x&&px<x+w&&py>=y&&py<y+h;}
 }
 public ComputerScreen(ComputerMenu menu,Inventory inv,Component title){super(menu,inv,title);imageWidth=0;imageHeight=0;}
 private Component tr(String k,Object...args){return Component.translatable("computer.custommusic."+k,args);}
 private void command(int id){var c=menu.computer();if(c==null||!c.allowed(minecraft.player)){notice=tr("permission").getString();return;}if(minecraft.gameMode!=null)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id);}
 @Override protected void renderBg(GuiGraphics g,float partial,int x,int y){}
 @Override protected void init(){super.init();home=new EditBox(font,0,0,180,18,tr("home"));home.setMaxLength(256);var c=menu.computer();if(c!=null)home.setValue(c.home);for(var w:windows){clamp(w);if(w.browser!=null)w.browser.init(minecraft,w.w-8,w.h-26);}}
 private void clamp(DesktopWindow w){w.w=Math.clamp(w.w,Math.min(240,width-16),width-16);w.h=Math.clamp(w.h,Math.min(150,height-44),height-44);w.x=Math.clamp(w.x,4,Math.max(4,width-w.w-4));w.y=Math.clamp(w.y,4,Math.max(4,height-w.h-26));}
 public void launch(App app){var c=menu.computer();if(c==null||!c.powered)return;DesktopWindow existing=windows.stream().filter(w->w.app==app).findFirst().orElse(null);if(existing!=null){existing.minimized=false;windows.remove(existing);windows.add(existing);return;}int offset=windows.size()*9;DesktopWindow w=new DesktopWindow(app,70+offset,18+offset,Math.min(width-80,370),Math.min(height-48,238));if(app==App.BROWSER){w.w=width-16;w.h=height-44;w.x=8;w.y=8;}clamp(w);windows.add(w);if(app==App.BROWSER){String initial;try{initial=BrowserScreenBridge.normalize(c.home);}catch(IllegalArgumentException e){initial=BrowserScreenBridge.HOME;}createBrowser(w,initial);}if(app==App.SETTINGS)home.setValue(c.home);if(app==App.DEVICES||app==App.MUSIC)command(1);}
 public void launchBrowser(String url){launch(App.BROWSER);DesktopWindow w=windows.stream().filter(a->a.app==App.BROWSER).findFirst().orElse(null);if(w!=null){if(w.browser!=null)w.browser.removed();createBrowser(w,url);}}
 private void createBrowser(DesktopWindow w,String url){w.browser=new BrowserScreen(this,url,()->close(w));w.browser.init(minecraft,w.w-8,w.h-26);}
 public BrowserScreen embeddedBrowser(){return windows.stream().filter(w->w.browser!=null).map(w->w.browser).findFirst().orElse(null);}
 private void saveHome(){var c=menu.computer();if(c==null||!c.allowed(minecraft.player)){notice=tr("permission").getString();return;}try{String url=BrowserScreenBridge.normalize(home.getValue());if(url.length()>256)throw new IllegalArgumentException(ru.custommusic.Texts.tr("legacy.custommusic.m080"));Network.send(Network.packet(8,menu.pos,"",url,0,new byte[0]));notice=tr("saved").getString();}catch(IllegalArgumentException e){notice=e.getMessage();}} private void close(DesktopWindow w){if(w.browser!=null){w.browser.removed();w.browser=null;}windows.remove(w);}
 private void closeAll(){for(var w:List.copyOf(windows))close(w);}
 @Override protected void containerTick(){super.containerTick();var c=menu.computer();if(c==null)return;if(!c.powered&&wasPowered)closeAll();wasPowered=c.powered;for(var w:List.copyOf(windows))if(w.browser!=null)w.browser.tick();}
 private void button(GuiGraphics g,DesktopWindow w,int x,int y,int width,String label,Runnable action){g.fill(x,y,x+width,y+18,0xff15231d);g.fill(x+1,y+1,x+width-1,y+17,0xff405a42);g.drawString(font,font.plainSubstrByWidth(label,width-6),x+3,y+5,StudioUi.INK,false);hits.add(new Hit(w,x,y,width,18,action));}
 @Override public void render(GuiGraphics g,int mx,int my,float partial){
  hits.clear();var c=menu.computer();int theme=c==null?0:c.theme;int color=theme==0?0xff18382f:theme==1?0xff24334b:0xff403029;g.fill(0,0,width,height,color);for(int x=0;x<width;x+=24)g.fill(x,0,x+1,height,0x153f8b64);g.drawString(font,title,8,8,StudioUi.INK,false);
  if(c!=null&&c.powered){int row=0;for(App app:App.values()){int y=30+row++*32;g.fill(10,y,30,y+20,app==App.BROWSER?StudioUi.COPPER:StudioUi.GREEN);g.drawString(font,tr("short."+app.name().toLowerCase()),16,y+6,StudioUi.DARK,false);g.drawString(font,font.plainSubstrByWidth(tr("app."+app.name().toLowerCase()).getString(),66),8,y+21,StudioUi.INK,false);hits.add(new Hit(null,7,y,66,30,()->launch(app)));}int layer=0;for(var w:List.copyOf(windows))if(!w.minimized){g.flush();g.pose().pushPose();g.pose().translate(0,0,layer+=400);renderWindow(g,w,mx,my,partial);g.flush();g.pose().popPose();}
  }else{g.drawCenteredString(font,tr("off"),width/2,height/2-10,StudioUi.INK);}
  g.fill(0,height-23,width,height,0xff101b17);button(g,null,5,height-21,65,tr(c!=null&&c.powered?"shutdown":"power").getString(),()->command(0));int bw=Math.max(35,Math.min(58,(width-80)/5));int n=0;if(c!=null&&c.powered)for(App app:App.values()){button(g,null,75+(n++)*bw,height-21,bw-3,tr("short."+app.name().toLowerCase()).getString(),()->launch(app));}
 }
 private void renderWindow(GuiGraphics g,DesktopWindow w,int mx,int my,float partial){
  StudioUi.frame(g,w.x,w.y,w.w,w.h);g.drawString(font,tr("app."+w.app.name().toLowerCase()),w.x+9,w.y+7,StudioUi.INK,false);g.drawString(font,"_",w.x+w.w-31,w.y+5,StudioUi.COPPER,false);g.drawString(font,"×",w.x+w.w-15,w.y+5,StudioUi.RED,false);g.fill(w.x+w.w-7,w.y+w.h-7,w.x+w.w-3,w.y+w.h-3,StudioUi.COPPER);
  int x=w.x+10,y=w.y+28,usable=w.w-20;
  g.enableScissor(w.x+4,w.y+22,w.x+w.w-4,w.y+w.h-4);
  if(w.app==App.BROWSER&&w.browser!=null){g.pose().pushPose();g.pose().translate(w.x+4,w.y+22,0);w.browser.render(g,mx-w.x-4,my-w.y-22,partial);g.pose().popPose();}
  else if(w.app==App.MUSIC){var c=menu.computer();String title=c==null?"":c.music.getString("Title");g.drawString(font,font.plainSubstrByWidth(title.isEmpty()?tr(c!=null&&c.music.contains("Volume")?"empty_disc":"no_source").getString():title,usable),x,y,StudioUi.GREEN,false);boolean playing=c!=null&&c.music.getBoolean("Playing");g.drawString(font,tr(playing?"playing":"paused"),x,y+18,StudioUi.MUTED,false);int small=(usable-8)/3;button(g,w,x,y+40,small,"|<",()->command(11));button(g,w,x+small+4,y+40,small,tr("pause").getString(),()->command(10));button(g,w,x+2*(small+4),y+40,small,">|",()->command(12));button(g,w,x,y+63,(usable-4)/2,tr("rewind").getString(),()->command(16));button(g,w,x+(usable+4)/2,y+63,(usable-4)/2,tr("forward").getString(),()->command(17));button(g,w,x,y+86,small,"−",()->command(13));g.drawString(font,tr("volume",c==null?0:c.music.getInt("Volume")),x+small+6,y+91,StudioUi.INK,false);button(g,w,x+2*(small+4),y+86,small,"+",()->command(14));button(g,w,x,y+109,small,"−",()->command(18));g.drawString(font,tr("bass",c==null?0:c.music.getInt("Bass")),x+small+6,y+114,StudioUi.INK,false);button(g,w,x+2*(small+4),y+109,small,"+",()->command(19));button(g,w,x,y+132,usable,tr("next_source").getString(),()->command(15));}
  else if(w.app==App.DEVICES){var c=menu.computer();int count=c==null?0:c.devices.size(),rows=Math.max(1,(w.h-80)/18);devicePage=Math.clamp(devicePage,0,Math.max(0,(count-1)/rows));g.drawString(font,tr("devices",count),x,y,StudioUi.GREEN,false);for(int i=0;i<rows&&devicePage*rows+i<count;i++){var row=c.devices.getCompound(devicePage*rows+i);var pos=net.minecraft.core.BlockPos.of(row.getLong("Pos"));String label=Component.translatable(row.getString("Name")).getString()+"  "+pos.getX()+", "+pos.getY()+", "+pos.getZ();g.drawString(font,font.plainSubstrByWidth(label,usable),x,y+19+i*18,StudioUi.INK,false);}button(g,w,x,w.y+w.h-25,40,"<",()->devicePage=Math.max(0,devicePage-1));button(g,w,x+44,w.y+w.h-25,usable-88,tr("refresh").getString(),()->command(1));button(g,w,x+usable-40,w.y+w.h-25,40,">",()->devicePage++);}
  else if(w.app==App.SETTINGS){g.drawString(font,tr("home"),x,y,StudioUi.INK,false);home.setX(x);home.setY(y+17);home.setWidth(usable);home.render(g,mx,my,partial);button(g,w,x,y+42,usable,tr("save").getString(),this::saveHome);button(g,w,x,y+68,usable,tr("theme").getString(),()->command(2));if(!notice.isEmpty())g.drawString(font,font.plainSubstrByWidth(notice,usable),x,y+91,StudioUi.GREEN,false);g.drawWordWrap(font,tr("local_browser"),x,y+107,usable,StudioUi.MUTED);}
  else if(w.app==App.VIDEO){g.drawWordWrap(font,tr("future_video"),x,y,usable,StudioUi.MUTED);g.drawWordWrap(font,tr("video_interface"),x,y+55,usable,StudioUi.GREEN);}
  g.disableScissor();
 }
 private DesktopWindow under(double x,double y){for(int i=windows.size()-1;i>=0;i--)if(windows.get(i).contains(x,y))return windows.get(i);return null;}
 @Override public boolean mouseClicked(double x,double y,int b){
  if(y>=height-23){for(int i=hits.size()-1;i>=0;i--){var h=hits.get(i);if(h.window==null&&h.contains(x,y)){h.action.run();return true;}}return true;}
  DesktopWindow w=under(x,y);if(w!=null){windows.remove(w);windows.add(w);if(y<w.y+22){if(x>=w.x+w.w-21){close(w);return true;}if(x>=w.x+w.w-40){w.minimized=true;return true;}dragging=w;grabX=x-w.x;grabY=y-w.y;return true;}if(x>w.x+w.w-12&&y>w.y+w.h-12){resizing=w;return true;}if(w.browser!=null)return w.browser.mouseClicked(x-w.x-4,y-w.y-22,b);if(w.app==App.SETTINGS&&home.mouseClicked(x,y,b))return true;for(int i=hits.size()-1;i>=0;i--){var h=hits.get(i);if(h.window==w&&h.contains(x,y)){h.action.run();return true;}}return true;}
  for(int i=hits.size()-1;i>=0;i--){var h=hits.get(i);if(h.window==null&&h.contains(x,y)){h.action.run();return true;}}return true;
 }
 @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){if(dragging!=null){dragging.x=(int)(x-grabX);dragging.y=(int)(y-grabY);clamp(dragging);return true;}if(resizing!=null){resizing.w=(int)(x-resizing.x);resizing.h=(int)(y-resizing.y);clamp(resizing);return true;}var w=under(x,y);return w!=null&&w.browser!=null&&w.browser.mouseDragged(x-w.x-4,y-w.y-22,b,dx,dy);}
 @Override public boolean mouseReleased(double x,double y,int b){dragging=null;if(resizing!=null&&resizing.browser!=null)resizing.browser.init(minecraft,resizing.w-8,resizing.h-26);resizing=null;var w=under(x,y);if(w!=null&&w.browser!=null)return w.browser.mouseReleased(x-w.x-4,y-w.y-22,b);return true;}
 @Override public void mouseMoved(double x,double y){var w=under(x,y);if(w!=null&&w.browser!=null)w.browser.mouseMoved(x-w.x-4,y-w.y-22);}
 @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){var w=under(x,y);return w!=null&&w.browser!=null&&w.browser.mouseScrolled(x-w.x-4,y-w.y-22,horizontal,vertical);}
 private DesktopWindow top(){for(int i=windows.size()-1;i>=0;i--)if(!windows.get(i).minimized)return windows.get(i);return null;}
 @Override public boolean keyPressed(int key,int scan,int mods){var w=top();if(w!=null&&w.browser!=null)return w.browser.keyPressed(key,scan,mods);if(w!=null&&w.app==App.SETTINGS&&home.isFocused()&&key!=256)return home.keyPressed(key,scan,mods)||home.canConsumeInput();if(key==256&&w!=null){close(w);return true;}return super.keyPressed(key,scan,mods);}
 @Override public boolean keyReleased(int key,int scan,int mods){var w=top();return w!=null&&w.browser!=null&&w.browser.keyReleased(key,scan,mods);}
 @Override public boolean charTyped(char c,int mods){var w=top();if(w!=null&&w.browser!=null)return w.browser.charTyped(c,mods);return w!=null&&w.app==App.SETTINGS&&home.charTyped(c,mods);}
 @Override public boolean isPauseScreen(){return false;}
 @Override public void removed(){closeAll();super.removed();}
}
