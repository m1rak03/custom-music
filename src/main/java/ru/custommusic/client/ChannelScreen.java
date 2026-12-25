package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import java.nio.charset.StandardCharsets;
/** Public TV directory + editable direct-stream playlist. Official pages open in Chromium. */
public final class ChannelScreen extends ScalableMenuScreen {
 private final Screen parent;private final DisplayEntity display;
 private MultiLineEditBox editor;private EditBox searchBox;private StudioUi.ActionButton watchButton,countryReadout,stationReadout;
 private int country,station,resultIndex;private java.util.List<TvCountryGuide.Match> results=java.util.List.of();
 private Component tr(String key){return Component.translatable("tvguide.custommusic."+key);}
 private TvCountryGuide.Country nation(){return TvCountryGuide.COUNTRIES.get(country);}
 private TvCountryGuide.Channel channel(){return nation().channels().get(station);}
 public ChannelScreen(Screen parent,DisplayEntity display){super(Component.translatable("channels.custommusic.title"));this.parent=parent;this.display=display;}
 @Override protected void init(){fitViewport(360,310);
  int x=viewWidth()/2-155;
  String draft=editor==null?display.channels:editor.getValue(),query=searchBox==null?"":searchBox.getValue();
  if(searchBox==null){country=0;for(int i=0;i<TvCountryGuide.COUNTRIES.size();i++)if(TvCountryGuide.COUNTRIES.get(i).code().equals(display.tvCountry))country=i;station=Math.clamp(display.tvStation,0,nation().channels().size()-1);}
  searchBox=addRenderableWidget(new EditBox(font,x+2,36,306,18,tr("search")));
  searchBox.setMaxLength(80);searchBox.setValue(query);
  searchBox.setHint(tr("search_hint"));
  searchBox.setResponder(this::onSearch);
  addRenderableWidget(new StudioUi.ActionButton(x,60,35,20,"◀",()->selectCountry(-1)));
  addRenderableWidget(new StudioUi.ActionButton(x+275,60,35,20,"▶",()->selectCountry(1)));
  addRenderableWidget(new StudioUi.ActionButton(x,86,35,20,"◀",()->selectStation(-1)));
  addRenderableWidget(new StudioUi.ActionButton(x+275,86,35,20,"▶",()->selectStation(1)));
  countryReadout=addRenderableWidget(new StudioUi.ActionButton(x+39,60,232,20,Component.empty(),()->{}));countryReadout.active=false;
  stationReadout=addRenderableWidget(new StudioUi.ActionButton(x+39,86,232,20,Component.empty(),()->{}));stationReadout.active=false;
  watchButton=addRenderableWidget(new StudioUi.ActionButton(x,125,100,20,tr("watch_live").getString(),()->{
   if(filtering()&&results.isEmpty()||!channel().playable())return;
   SharedVideoNetwork.send(new SharedVideoNetwork.Request(display.getBlockPos(),display.id,new java.util.UUID(0,0),0,
     SharedVideoNetwork.CHANNEL,nation().code(),station,SharedPlayback.now()));
   minecraft.player.displayClientMessage(tr("tuning"),true);
  }));watchButton.active=(!filtering()||!results.isEmpty())&&channel().playable();
  addRenderableWidget(new StudioUi.ActionButton(x+104,125,100,20,tr("official").getString(),()->{if(filtering()&&results.isEmpty())return;var browser=new BrowserScreen(this,channel().officialPage());minecraft.setScreen(browser);}));
  addRenderableWidget(new StudioUi.ActionButton(x+208,125,102,20,tr("copy").getString(),()->{if(!filtering()||!results.isEmpty())minecraft.keyboardHandler.setClipboard(channel().officialPage());}));
  editor=addRenderableWidget(new MultiLineEditBox(font,12,184,viewWidth()-24,Math.max(34,viewHeight()-242),Component.translatable("channels.custommusic.example"),title));editor.setCharacterLimit(8192);editor.setValue(draft);
  addRenderableWidget(StudioUi.button(Component.translatable("channels.custommusic.save"),b->{Network.send(Network.packet(9,display.getBlockPos(),"","",0,editor.getValue().getBytes(StandardCharsets.UTF_8)));onClose();}).bounds(12,viewHeight()-37,Math.min(140,(viewWidth()-30)/2),20).build());
  addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(viewWidth()-152,viewHeight()-37,140,20).build());
 }
 private void onSearch(String query){
  if(query.isBlank()){
   results=java.util.List.of();resultIndex=0;
   if(watchButton!=null)watchButton.active=channel().playable();
   return;
  }
  results=TvCountryGuide.search(query);
  resultIndex=0;
  if(!results.isEmpty())preview(results.getFirst());
  else if(watchButton!=null)watchButton.active=false;
 }
 private void preview(TvCountryGuide.Match result){
  for(int i=0;i<TvCountryGuide.COUNTRIES.size();i++)if(TvCountryGuide.COUNTRIES.get(i).code().equals(result.country())){country=i;break;}
  station=result.index();
  if(watchButton!=null)watchButton.active=channel().playable();
 }
 private boolean filtering(){return searchBox!=null&&!searchBox.getValue().isBlank();}
 private void selectCountry(int offset){
  if(filtering())searchBox.setValue("");
  country=Math.floorMod(country+offset,TvCountryGuide.COUNTRIES.size());station=0;saveSelection();
 }
 private void selectStation(int offset){
  if(filtering()){
   if(results.isEmpty())return;
   resultIndex=Math.floorMod(resultIndex+offset,results.size());preview(results.get(resultIndex));
  }else station=Math.floorMod(station+offset,nation().channels().size());
  saveSelection();
 }
 private void saveSelection(){if(watchButton!=null)watchButton.active=channel().playable();Network.send(Network.packet(16,display.getBlockPos(),"",nation().code(),station,new byte[0]));}
 @Override protected void renderScaled(GuiGraphics g,int mouseX,int mouseY,float partial){
  StudioUi.frame(g,6,6,viewWidth()-12,viewHeight()-12);
  StudioUi.panel(g,viewWidth()/2-160,31,320,137);
  StudioUi.centeredLabel(g,font,title,viewWidth()/2,15,viewWidth()-36,StudioUi.INK);
  int center=viewWidth()/2;
  countryReadout.setMessage(Component.translatable("tvguide.custommusic.country_"+nation().code().toLowerCase(java.util.Locale.ROOT)));
  stationReadout.setMessage(filtering()&&results.isEmpty()?tr("no_results"):Component.literal(channel().name()));
  if(filtering()&&!results.isEmpty())StudioUi.centeredLabel(g,font,Component.literal((resultIndex+1)+" / "+results.size()),center,110,286,StudioUi.MUTED);
  StudioUi.centeredLabel(g,font,tr(channel().playable()?"live_note":"web_note"),center,152,308,StudioUi.MUTED);
  StudioUi.label(g,font,tr("direct_streams"),14,173,viewWidth()-28,StudioUi.INK);
  StudioUi.panel(g,9,181,viewWidth()-18,Math.max(40,viewHeight()-236));
  for(var widget:renderables)widget.render(g,mouseX,mouseY,partial);
 }
 @Override public void removed(){editor=null;searchBox=null;results=java.util.List.of();resultIndex=0;super.removed();}
 @Override public void onClose(){minecraft.setScreen(parent);}
 @Override public boolean isPauseScreen(){return false;}
}
