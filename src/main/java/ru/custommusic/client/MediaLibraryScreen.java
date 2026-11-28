package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import java.util.*;
public final class MediaLibraryScreen extends Screen {
 private final Screen parent;private final DisplayEntity display;private EditBox search;private MediaCatalogPayload page;private long changed;private int offset;private boolean pending;private final boolean enqueue;
 public MediaLibraryScreen(Screen parent,DisplayEntity display){this(parent,display,false);}
 public MediaLibraryScreen(Screen parent,DisplayEntity display,boolean enqueue){super(Component.translatable("shared.custommusic.library"));this.parent=parent;this.display=display;this.enqueue=enqueue;}
 public static void receive(MediaCatalogPayload data){if(Minecraft.getInstance().screen instanceof MediaLibraryScreen s&&s.display.id.equals(data.device())){s.page=data;s.offset=data.offset();s.rebuildWidgets();}}
 private void request(){SharedVideoNetwork.send(new SharedVideoNetwork.Request(display.getBlockPos(),display.id,new UUID(0,0),0,SharedVideoNetwork.LIBRARY,search.getValue(),offset,SharedPlayback.now()));pending=false;}
 protected void init(){boolean focus=search!=null&&search.isFocused();int cursor=search==null?0:search.getCursorPosition();String query=search==null?"":search.getValue();int w=Math.min(460,width-24),x=(width-w)/2;search=addRenderableWidget(new EditBox(font,x,29,w,20,Component.translatable("guide.custommusic.search")));search.setMaxLength(128);search.setValue(query);if(focus){setFocused(search);search.setCursorPosition(cursor);}search.setHint(Component.translatable("guide.custommusic.search"));search.setResponder(v->{changed=SharedPlayback.now();offset=0;pending=true;});if(page!=null)for(int i=0;i<page.entries().size();i++){var entry=page.entries().get(i);addRenderableWidget(StudioUi.button(Component.literal(entry.title()),b->{SharedVideoClient.command(display,enqueue?SharedVideoNetwork.ENQUEUE:SharedVideoNetwork.SOURCE,"library:"+entry.id(),0);onClose();}).bounds(x,55+i*19,w,18).build());}addRenderableWidget(StudioUi.button(Component.literal("←"),b->{offset=Math.max(0,offset-8);request();}).bounds(x,height-26,45,20).build());addRenderableWidget(StudioUi.button(Component.literal("→"),b->{if(page!=null&&offset+8<page.total()){offset+=8;request();}}).bounds(x+49,height-26,45,20).build());addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x+w-110,height-26,110,20).build());if(page==null)request();}
 public void tick(){SharedVideoClient.observe(display);if(pending&&SharedPlayback.now()-changed>250)request();}
 public void render(GuiGraphics g,int mx,int my,float p){StudioUi.background(g,width,height);g.drawCenteredString(font,title,width/2,11,StudioUi.INK);for(var widget:renderables)widget.render(g,mx,my,p);if(page!=null){if(!page.error().isEmpty())g.drawCenteredString(font,Component.translatable("shared.custommusic.error."+page.error()),width/2,76,0xffdca58d);else if(page.entries().isEmpty())g.drawCenteredString(font,Component.translatable("shared.custommusic.library_empty"),width/2,76,StudioUi.MUTED);g.drawCenteredString(font,Component.literal(Math.min(page.total(),offset+1)+"–"+Math.min(page.total(),offset+page.entries().size())+" / "+page.total()),width/2,height-21,StudioUi.MUTED);}}
 public void onClose(){minecraft.setScreen(parent);}public boolean isPauseScreen(){return false;}
}
