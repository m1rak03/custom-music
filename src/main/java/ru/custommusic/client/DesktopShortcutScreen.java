package ru.custommusic.client;
import java.util.*;import net.minecraft.client.gui.screens.Screen;import net.minecraft.client.gui.GuiGraphics;import net.minecraft.client.gui.components.*;import net.minecraft.network.chat.Component;
/** Embedded desktop editor: the current container and live media are retained. */
final class DesktopShortcutScreen extends ScalableMenuScreen {
 private static final List<String> APPS=List.of("WEB","BROWSER","MUSIC","VIDEO","FILES","DEVICES","SYSTEM","SETTINGS","WEB_DISPLAY","GUIDE");
 private static final List<String> ICONS=List.of("custommusic:web_display_panel","minecraft:compass","minecraft:music_disc_cat","minecraft:painting","minecraft:chest","custommusic:small_speaker","custommusic:circuit","custommusic:audio_controller","custommusic:guide_book","minecraft:amethyst_shard","minecraft:ender_eye","minecraft:globe_banner_pattern","minecraft:clock","minecraft:jukebox","minecraft:redstone","minecraft:emerald","minecraft:diamond");
 private final DesktopProfile profile;private final Runnable appearance,close;private int selected=-1,page,kind;private EditBox name,icon,url;private int left,top,w,h;private String error="";
 private final java.util.function.Supplier<DesktopPerformancePolicy.Stats> performanceStats;private Button performance;private Component performanceError;private int performanceWidth,lookWidth;
 DesktopShortcutScreen(DesktopProfile profile,Runnable appearance,Runnable close,java.util.function.Supplier<DesktopPerformancePolicy.Stats> performanceStats){super(Component.translatable("desktop.custommusic.customize"));this.profile=profile;this.appearance=appearance;this.close=close;this.performanceStats=performanceStats;}
 private static net.minecraft.network.chat.MutableComponent perf(String k,Object...args){return Component.translatable("performance.custommusic."+k,args);}
 private void togglePerformance(){
  var config=ru.custommusic.MediaLimitsConfig.FPS_SAVING;
  if(!ru.custommusic.MediaLimitsConfig.SPEC.isLoaded())return;
  boolean before=ru.custommusic.MediaLimitsConfig.fpsSaving();
  try{config.set(!before);ru.custommusic.MediaLimitsConfig.SPEC.save();performanceError=null;}
  catch(RuntimeException fail){try{config.set(before);}catch(RuntimeException ignored){}performanceError=perf("save_error");}
  refreshPerformance();
 }
 private void refreshPerformance(){
  if(performance==null)return;
  boolean loaded=ru.custommusic.MediaLimitsConfig.SPEC.isLoaded();performance.active=loaded;
  performance.setMessage(perf(ru.custommusic.MediaLimitsConfig.fpsSaving()?"fps_on":"fps_off"));
  var stat=performanceStats.get();
  int fps=minecraft.getFps();
  Component explanation=perf("hint").append("\n").append(fps>0?perf("fps_current",fps):perf("fps_unknown")).append("\n").append(perf("counters",stat.drawn(),stat.skipped(),stat.skippedBrowserPolls()));
  if(!loaded)explanation=explanation.copy().append("\n").append(perf("unavailable"));
  if(performanceError!=null)explanation=explanation.copy().append("\n").append(performanceError);
  performance.setTooltip(Tooltip.create(explanation));
 }
 private Component tr(String k){return Component.translatable("desktop.custommusic."+k);}private Button button(int x,int y,int bw,Component title,Runnable run){var widget=addRenderableWidget(StudioUi.button(title,b->run.run()).bounds(left+x,top+y,bw,20).build());widget.setTooltip(Tooltip.create(title));return widget;}
 protected void init(){fitViewport(460,282);w=Math.min(510,viewWidth()-12);h=Math.min(270,viewHeight()-12);left=(viewWidth()-w)/2;top=(viewHeight()-h)/2;performanceWidth=Math.min(125,Math.max(60,(w-60)/3));lookWidth=Math.min(108,Math.max(54,(w-60)/3));performance=addRenderableWidget(StudioUi.button(perf("fps_off"),b->togglePerformance()).bounds(left+w-36-performanceWidth,top+3,performanceWidth,20).build());refreshPerformance();var look=DesktopAppearanceScreen.tr("button");button(w-40-performanceWidth-lookWidth,2,lookWidth,look,appearance).setTooltip(Tooltip.create(look));int list=Math.min(155,w/3),ex=list+20,ew=w-ex-12;var rows=profile.rows();int count=Math.max(1,(h-89)/23);page=Math.min(page,Math.max(0,(rows.size()-1)/count));for(int n=0;n<count&&page*count+n<rows.size();n++){int index=page*count+n;button(10,35+n*23,list-6,Component.literal(rows.get(index).label()),()->{selected=index;kind=APPS.indexOf(rows.get(index).app());rebuildKeepingFocus();});}
  var chosen=selected>=0&&selected<rows.size()?rows.get(selected):null;if(kind<0)kind=0;
  name=addRenderableWidget(new EditBox(font,left+ex,top+58,ew,18,tr("name")));name.setMaxLength(32);name.setValue(chosen==null?"":chosen.name());name.setHint(tr("name"));
  icon=addRenderableWidget(new EditBox(font,left+ex,top+96,ew-48,18,tr("icon")));icon.setMaxLength(160);icon.setValue(chosen==null?DesktopProfile.icon(APPS.get(kind)):chosen.icon());
  url=addRenderableWidget(new EditBox(font,left+ex,top+134,ew,18,tr("url")));url.setMaxLength(2048);url.setHint(Component.literal("https://…"));url.setValue(chosen==null?"https://":chosen.url());url.setEditable(APPS.get(kind).equals("WEB"));
  button(ex,24,ew,Component.translatable("desktop.custommusic.type",kind==0?tr("website").getString():Component.translatable(APPS.get(kind).equals("GUIDE")?"item.custommusic.guide_book":"computer.custommusic.app."+APPS.get(kind).toLowerCase(Locale.ROOT)).getString()),()->{var n=name.getValue();var i=icon.getValue();var u=url.getValue();kind=(kind+1)%APPS.size();rebuildKeepingFocus();name.setValue(n);icon.setValue(i);url.setValue(u);url.setEditable(kind==0);});
  button(ex+ew-44,95,44,Component.literal("↻"),()->{int at=ICONS.indexOf(icon.getValue());icon.setValue(ICONS.get((at+1)%ICONS.size()));});
  button(ex,h-70,ew,tr("save"),()->{try{profile.put(selected,APPS.get(kind),name.getValue(),icon.getValue(),url.getValue());profile.save();selected=-1;error=profile.error;rebuildKeepingFocus();}catch(IllegalArgumentException e){error="invalid";}});
  button(10,h-48,35,Component.literal("←"),()->{page=Math.max(0,page-1);rebuildKeepingFocus();});button(49,h-48,35,Component.literal("→"),()->{if((page+1)*count<rows.size()){page++;rebuildKeepingFocus();}});button(88,h-48,list-84,tr("add"),()->{selected=-1;kind=0;rebuildKeepingFocus();});
  button(ex,h-48,35,Component.literal("↑"),()->{if(selected>=0){selected=profile.move(selected,-1);profile.save();rebuildKeepingFocus();}});button(ex+39,h-48,35,Component.literal("↓"),()->{if(selected>=0){selected=profile.move(selected,1);profile.save();rebuildKeepingFocus();}});button(ex+78,h-48,ew-78,tr("remove"),()->{profile.remove(selected);profile.save();selected=-1;rebuildKeepingFocus();});
  button(10,h-24,list-6,tr("reset"),()->{profile.defaults();profile.save();selected=-1;page=0;rebuildKeepingFocus();});button(ex,h-24,ew,Component.translatable("gui.done"),this::onClose);
 }
 protected void renderScaled(GuiGraphics g,int mx,int my,float p){
  StudioUi.background(g,viewWidth(),viewHeight());DesktopUi.panel(g,left,top,w,h,DesktopUi.SURFACE);
  int ex=Math.min(155,w/3)+20;
  g.fill(left+4,top+4,left+w-4,top+24,0xffe5d5c1);
  g.fill(left+4,top+24,left+w-4,top+25,DesktopUi.COPPER);
  DesktopUi.panel(g,left+6,top+29,ex-12,h-106,0xfff2e8db);
  g.fill(left+ex-7,top+29,left+ex-6,top+h-29,0xffb99876);
  StudioUi.label(g,font,error.isEmpty()?title:tr(error),left+12,top+12,Math.max(1,w-56-performanceWidth-lookWidth),error.isEmpty()?DesktopUi.INK:0xff974042);
  StudioUi.label(g,font,tr("name"),left+ex,top+48,w-ex-12,DesktopUi.COPPER);
  StudioUi.label(g,font,tr("icon"),left+ex,top+86,w-ex-12,DesktopUi.COPPER);
  StudioUi.label(g,font,tr("url"),left+ex,top+124,w-ex-12,DesktopUi.COPPER);
  for(var widget:renderables)widget.render(g,mx,my,p);
  try{var id=net.minecraft.resources.ResourceLocation.tryParse(icon.getValue());if(id!=null)g.renderItem(new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id)),left+w-32,top+10);}catch(RuntimeException ignored){}
 }
 public void onClose(){close.run();}public boolean isPauseScreen(){return false;}
}
