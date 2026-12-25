package ru.custommusic.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

/** Searchable, paginated country/genre chooser; no network requests or world state. */
public final class RadioPickerScreen extends ScalableMenuScreen {
 private final Screen parent;
 private final List<Component> options;
 private final int selected;
 private final IntConsumer onPick;
 private int page;
 private EditBox search;
 private final List<Integer> filtered=new ArrayList<>();
 public RadioPickerScreen(Screen parent,Component title,List<Component> options,int selected,IntConsumer onPick){
  super(title);this.parent=parent;this.options=List.copyOf(options);this.selected=selected;this.onPick=onPick;
 }
 @Override protected void init(){fitViewport(320,220);
  String previous=search==null?"":search.getValue();
  int w=Math.min(340,viewWidth()-24),x=(viewWidth()-w)/2;
  search=addRenderableWidget(new EditBox(font,x,32,w,20,Component.translatable("radio.custommusic.filter_hint")));
  search.setMaxLength(50);search.setValue(previous);
  search.setHint(Component.translatable("radio.custommusic.filter_hint"));
  search.setResponder(value->{page=0;rebuild();});
  rebuild();
 }
 private void rebuild(){
  // Rebuild while preserving the current textbox and typed search.
  boolean focused=search.isFocused();int cursor=search.getCursorPosition();
  clearWidgets();addRenderableWidget(search);
  if(focused){setFocused(search);search.setCursorPosition(cursor);}
  filtered.clear();String needle=search.getValue().toLowerCase(Locale.ROOT).strip();
  for(int i=0;i<options.size();i++)if(options.get(i).getString().toLowerCase(Locale.ROOT).contains(needle))filtered.add(i);
  int count=viewport().rows(60,28,23,21,10);
  page=Math.min(page,Math.max(0,(filtered.size()-1)/count));
  int w=Math.min(340,viewWidth()-24),x=(viewWidth()-w)/2;
  for(int n=0;n<count&&page*count+n<filtered.size();n++){
   int id=filtered.get(page*count+n);
   String prefix=id==selected?"✔ ":"";
   addRenderableWidget(StudioUi.button(Component.literal(prefix+options.get(id).getString()),b->{minecraft.setScreen(parent);onPick.accept(id);}).bounds(x,60+n*23,w,21).tooltip(Tooltip.create(options.get(id))).build());
  }
  Button prev=addRenderableWidget(StudioUi.button(Component.literal("◀"),b->{page--;rebuild();}).bounds(x,viewHeight()-28,42,20).tooltip(Tooltip.create(UiAccessibilityScreen.tr("previous"))).build());
  prev.active=page>0;
  Button next=addRenderableWidget(StudioUi.button(Component.literal("▶"),b->{page++;rebuild();}).bounds(x+46,viewHeight()-28,42,20).tooltip(Tooltip.create(UiAccessibilityScreen.tr("next"))).build());
  next.active=(page+1)*count<filtered.size();
  addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x+w-100,viewHeight()-28,100,20).build());
 }
 @Override protected void renderScaled(GuiGraphics g,int mx,int my,float partial){
  g.drawCenteredString(font,title,viewWidth()/2,14,StudioUi.INK);
  if(filtered.isEmpty())g.drawCenteredString(font,Component.translatable("radio.custommusic.no_matches"),viewWidth()/2,75,StudioUi.MUTED);
  for(var widget:renderables)widget.render(g,mx,my,partial);
 }
 @Override public void onClose(){minecraft.setScreen(parent);}
 @Override public boolean isPauseScreen(){return false;}
}
