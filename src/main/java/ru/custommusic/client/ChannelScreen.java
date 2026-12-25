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
 private MultiLineEditBox editor;private EditBox searchBox;private StudioUi.ActionButton watchButton;
 private int country,station,resultIndex;private java.util.List<TvCountryGuide.Match> results=java.util.List.of();
 private Component tr(String key){return Component.translatable("tvguide.custommusic."+key);}
 private TvCountryGuide.Country nation(){return TvCountryGuide.COUNTRIES.get(country);}
 private TvCountryGuide.Channel channel(){return nation().channels().get(station);}
 public ChannelScreen(Screen parent,DisplayEntity display){super(Component.translatable("channels.custommusic.title"));this.parent=parent;this.display=display;}
 @Override protected void init(){fitViewport(360,270);
  int x=viewWidth()/2-155;country=0;for(int i=0;i<TvCountryGuide.COUNTRIES.size();i++)if(TvCountryGuide.COUNTRIES.get(i).code().equals(display.tvCountry))country=i;station=Math.clamp(display.tvStation,0,nation().channels().size()-1);
  searchBox=addRenderableWidget(new EditBox(font,x+2,25,306,18,tr("search")));
  searchBox.setMaxLength(80);
  searchBox.setHint(tr("search_hint"));
  searchBox.setResponder(this::onSearch);
  addRenderableWidget(new StudioUi.ActionButton(x,47,35,20,"◀",()->selectCountry(-1)));
  addRenderableWidget(new StudioUi.ActionButton(x+275,47,35,20,"▶",()->selectCountry(1)));
  addRenderableWidget(new StudioUi.ActionButton(x,74,35,20,"◀",()->selectStation(-1)));
  addRenderableWidget(new StudioUi.ActionButton(x+275,74,35,20,"▶",()->selectStation(1)));
  watchButton=addRenderableWidget(new StudioUi.ActionButton(x,101,100,20,tr("watch_live").getString(),()->{
   if(filtering()&&results.isEmpty()||!channel().playable())return;
   SharedVideoNetwork.send(new SharedVideoNetwork.Request(display.getBlockPos(),display.id,new java.util.UUID(0,0),0,
     SharedVideoNetwork.CHANNEL,nation().code(),station,SharedPlayback.now()));
   minecraft.player.displayClientMessage(tr("tuning"),true);
  }));watchButton.active=channel().playable();
  addRenderableWidget(new StudioUi.ActionButton(x+104,101,100,20,tr("official").getString(),()->{if(filtering()&&results.isEmpty())return;var browser=new BrowserScreen(this,channel().officialPage());minecraft.setScreen(browser);}));
  addRenderableWidget(new StudioUi.ActionButton(x+208,101,102,20,tr("copy").getString(),()->{if(!filtering()||!results.isEmpty())minecraft.keyboardHandler.setClipboard(channel().officialPage());}));
  editor=addRenderableWidget(new MultiLineEditBox(font,12,153,viewWidth()-24,Math.max(34,viewHeight()-215),Component.translatable("channels.custommusic.example"),title));editor.setCharacterLimit(8192);editor.setValue(display.channels);
  addRenderableWidget(StudioUi.button(Component.translatable("channels.custommusic.save"),b->{Network.send(Network.packet(9,display.getBlockPos(),"","",0,editor.getValue().getBytes(StandardCharsets.UTF_8)));onClose();}).bounds(12,viewHeight()-43,Math.min(140,(viewWidth()-30)/2),20).build());
  addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(viewWidth()-152,viewHeight()-43,140,20).build());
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
  StudioUi.background(g,viewWidth(),viewHeight());StudioUi.frame(g,viewWidth()/2-170,6,340,139);
  g.drawCenteredString(font,title,viewWidth()/2,12,StudioUi.INK);
  g.drawCenteredString(font,Component.translatable("tvguide.custommusic.country_"+nation().code().toLowerCase(java.util.Locale.ROOT)),viewWidth()/2,53,StudioUi.GREEN);
  g.drawCenteredString(font,filtering()&&results.isEmpty()?tr("no_results"):Component.literal(channel().name()),viewWidth()/2,80,StudioUi.INK);
  if(filtering()&&!results.isEmpty())g.drawString(font,(resultIndex+1)+" / "+results.size(),viewWidth()/2+104,81,StudioUi.MUTED,false);
  g.drawCenteredString(font,tr(channel().playable()?"live_note":"web_note"),viewWidth()/2,129,StudioUi.MUTED);
  g.drawString(font,tr("direct_streams"),14,144,StudioUi.INK,false);
  for(var widget:renderables)widget.render(g,mouseX,mouseY,partial);
 }
 @Override public void onClose(){minecraft.setScreen(parent);}
 @Override public boolean isPauseScreen(){return false;}
}
