package ru.custommusic.client;
import net.minecraft.client.gui.screens.Screen;import net.minecraft.client.gui.GuiGraphics;import net.minecraft.client.gui.components.*;import net.minecraft.network.chat.Component;
/** Browse saved stations by name without starting a broadcast or a directory request. */
public final class RadioFavoritesScreen extends ScalableMenuScreen {
 private final FmRadioScreen parent;private final RadioFavorites favorites;private EditBox search;private int page,matchCount,visibleRows;private String notice="";
 public RadioFavoritesScreen(FmRadioScreen parent,RadioFavorites favorites){super(Component.translatable("radio.custommusic.favorites"));this.parent=parent;this.favorites=favorites;}
 protected void init(){fitViewport(340,240);boolean focus=search!=null&&search.isFocused();int cursor=search==null?0:search.getCursorPosition();int w=Math.min(viewWidth()-24,420),x=(viewWidth()-w)/2;String query=search==null?"":search.getValue();search=addRenderableWidget(new EditBox(font,x,38,w,20,title));search.setMaxLength(100);search.setValue(query);if(focus){setFocused(search);search.setCursorPosition(cursor);}search.setResponder(value->{page=0;rebuildWidgets();});var rows=favorites.list(query);int count=viewport().rows(67,48,24,21,40);matchCount=rows.size();visibleRows=count;page=Math.min(page,Math.max(0,(rows.size()-1)/count));for(int n=0;n<count&&page*count+n<rows.size();n++){var station=rows.get(page*count+n);addRenderableWidget(StudioUi.button(Component.literal(station.name()),b->parent.useFavorite(station)).bounds(x,67+n*24,w-30,21).tooltip(Tooltip.create(Component.literal(station.name()))).build());addRenderableWidget(StudioUi.button(Component.literal("×"),b->{try{favorites.toggle(station);rebuildWidgets();}catch(java.io.IOException ex){notice=Component.translatable("radio.custommusic.save_error").getString();}}).bounds(x+w-26,67+n*24,26,21).tooltip(Tooltip.create(Component.translatable("accessibility.custommusic.remove",station.name()))).build());}addRenderableWidget(StudioUi.button(Component.literal("←"),b->{page=Math.max(0,page-1);rebuildWidgets();}).bounds(x,viewHeight()-27,40,20).tooltip(Tooltip.create(UiAccessibilityScreen.tr("previous"))).build()).active=page>0;addRenderableWidget(StudioUi.button(Component.literal("→"),b->{if((page+1)*count<rows.size()){page++;rebuildWidgets();}}).bounds(x+44,viewHeight()-27,40,20).tooltip(Tooltip.create(UiAccessibilityScreen.tr("next"))).build()).active=(page+1)*count<rows.size();addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x+w-100,viewHeight()-27,100,20).build());}
 protected void renderScaled(GuiGraphics g,int mx,int my,float p){
  int w=Math.min(viewWidth()-24,420),x=(viewWidth()-w)/2;
  StudioUi.frame(g,x-6,6,w+12,viewHeight()-12);
  StudioUi.centeredLabel(g,font,title,viewWidth()/2,15,w-12,StudioUi.INK);
  StudioUi.panel(g,x-3,63,w+6,viewHeight()-112);
  int matches=matchCount,count=Math.max(1,visibleRows);
  if(matches==0)StudioUi.centeredLabel(g,font,Component.translatable("radio.custommusic.no_matches"),viewWidth()/2,78,w-12,StudioUi.MUTED);
  StudioUi.centeredLabel(g,font,Component.literal((page+1)+" / "+Math.max(1,(matches+count-1)/count)),viewWidth()/2,viewHeight()-21,Math.max(24,w-200),StudioUi.MUTED);
  if(!notice.isEmpty())StudioUi.centeredLabel(g,font,Component.literal(notice),viewWidth()/2,viewHeight()-43,w,StudioUi.RED);
  for(var widget:renderables)widget.render(g,mx,my,p);
 }
 public void onClose(){minecraft.setScreen(parent);}public boolean isPauseScreen(){return false;}
}
