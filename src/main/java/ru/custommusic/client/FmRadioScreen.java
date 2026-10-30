package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

/** A compact radio receiver UI. Frequencies are an interface scale, not advertised terrestrial frequencies. */
public final class FmRadioScreen extends Screen {
    private static final int W=300,H=234;
    private static final int INK=0xffe4d5b7, MUTED=0xff9aab9e, AMBER=0xffdda658, DARK=0xff151d1b;
    private final Screen parent;
    private final BlockPos pos;
    private int left,top,selected=-1,epoch;
    private boolean russian=true;
    private String query="",status=ru.custommusic.Texts.tr("legacy.custommusic.m055");
    private java.util.List<RadioStations.Station> stations=java.util.List.of();
    private CompletableFuture<?> pending;
    private EditBox search;
    private Dial dial;
    private Button play;
    private MixSlider volume,bass;

    public FmRadioScreen(Screen parent,BlockPos pos){super(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m056")));this.parent=parent;this.pos=pos.immutable();}
    private MusicEntity entity(){return minecraft!=null&&minecraft.level!=null&&minecraft.level.getBlockEntity(pos) instanceof MusicEntity e?e:null;}
    private Button button(int x,int y,int width,String name,Runnable action){return addRenderableWidget(new StudioUi.ActionButton(left+x,top+y,width,18,name,action));}
    public int stationCount(){return stations.size();}
    @Override protected void init(){
        left=(width-W)/2;top=(height-H)/2;
        button(12,10,42,ru.custommusic.Texts.tr("legacy.custommusic.m022"),this::onClose);
        button(246,10,42,ru.custommusic.Texts.tr("legacy.custommusic.m057"),()->{if(selected>=0){String url=stations.get(selected).homepage();if(!LiveRadioStream.basicUrl(url))url="https://www.radio-browser.info/";BrowserScreenBridge.open(this,url);}});
        dial=addRenderableWidget(new Dial());
        button(12,110,38,"|<",()->tune(Math.max(0,selected-1)));
        play=button(54,110,78,ru.custommusic.Texts.tr("legacy.custommusic.m058"),()->control(0,0));
        button(136,110,38,">|",()->tune(Math.min(stations.size()-1,selected+1)));
        button(178,110,110,russian?ru.custommusic.Texts.tr("legacy.custommusic.m059"):ru.custommusic.Texts.tr("legacy.custommusic.m060"),()->{russian=!russian;load();clearWidgets();init();});
        search=addRenderableWidget(new EditBox(font,left+12,top+138,210,18,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m061"))));
        search.setMaxLength(100);search.setValue(query);search.setHint(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m062")));
        button(228,138,60,ru.custommusic.Texts.tr("legacy.custommusic.m063"),()->{query=search.getValue();load();});
        volume=addRenderableWidget(new MixSlider(false));bass=addRenderableWidget(new MixSlider(true));
        if(stations.isEmpty()&&pending==null)load();
    }
    private void load(){
        if(search!=null)query=search.getValue();
        if(pending!=null)pending.cancel(true);int token=++epoch;status=ru.custommusic.Texts.tr("legacy.custommusic.m064");
        var future=RadioStations.search(query,russian);pending=future;
        future.whenComplete((list,error)->minecraft.execute(()->{
            if(token!=epoch)return;pending=null;
            if(error!=null){status=ru.custommusic.Texts.tr("legacy.custommusic.m065");return;}
            stations=list;selected=-1;MusicEntity e=entity();
            if(e!=null)for(int i=0;i<stations.size();i++)if(stations.get(i).url().equals(e.radioUrl)){selected=i;break;}
            status=list.isEmpty()?ru.custommusic.Texts.tr("legacy.custommusic.m066"):ru.custommusic.Texts.tr("legacy.custommusic.m067");
            if(dial!=null)dial.refresh();
        }));
    }
    private void tune(int index){
        if(index<0||index>=stations.size())return;selected=index;
        RadioStations.Station station=stations.get(index);
        int frequency=RadioStations.frequency(index,stations.size());
        Network.send(new Network.Packet(6,pos,"",station.url(),frequency,0,station.name().getBytes(StandardCharsets.UTF_8)));
        status=ru.custommusic.Texts.tr("legacy.custommusic.m068")+station.name()+"…";if(dial!=null)dial.refresh();
    }
    private void control(int action,int value){Network.send(new Network.Packet(0,pos,"","",action,value,new byte[0]));}
    @Override public void tick(){
        if(parent instanceof MusicScreen screen && (minecraft.player==null || minecraft.player.containerMenu!=screen.getMenu())) {onClose();return;}
        MusicEntity e=entity();if(e==null||!e.radio()){onClose();return;}
        if(play!=null)play.setMessage(Component.literal(e.playing?ru.custommusic.Texts.tr("legacy.custommusic.m058"):ru.custommusic.Texts.tr("legacy.custommusic.m069")));
        if(volume!=null){volume.sync();bass.sync();}
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){
        if(search!=null)query=search.getValue();
        if(parent instanceof MusicScreen screen && minecraft.player!=null && minecraft.player.containerMenu==screen.getMenu())minecraft.setScreen(parent);
        else minecraft.setScreen(null);
    }
    @Override public void removed(){epoch++;if(pending!=null){pending.cancel(true);pending=null;}super.removed();}

    private final class Dial extends AbstractSliderButton {
        private boolean dragging;
        Dial(){super(left+12,top+69,276,31,Component.empty(),0);refresh();setTooltip(Tooltip.create(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m070"))));}
        void refresh(){if(!dragging){value=selected<0?0:selected/(double)Math.max(1,stations.size()-1);updateMessage();}}
        @Override protected void updateMessage(){setMessage(Component.empty());}
        @Override protected void applyValue(){}
        @Override public void onClick(double x,double y){dragging=true;super.onClick(x,y);}
        @Override public void onRelease(double x,double y){super.onRelease(x,y);dragging=false;tune(RadioStations.index(RadioStations.MIN_FREQUENCY+(int)Math.round(value*(RadioStations.MAX_FREQUENCY-RadioStations.MIN_FREQUENCY)),stations.size()));}
        @Override public boolean keyPressed(int key,int scan,int mods){boolean handled=super.keyPressed(key,scan,mods);if(handled&&!dragging)tune(RadioStations.index(RadioStations.MIN_FREQUENCY+(int)Math.round(value*205),stations.size()));return handled;}
        @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial){
            int x=getX(),y=getY();g.fill(x,y,x+getWidth(),y+getHeight(),0xff0c1210);g.fill(x,y,x+getWidth(),y+1,0xff46604c);
            for(int i=0;i<=20;i++){int tx=x+8+(getWidth()-16)*i/20;g.fill(tx,y+4,tx+1,y+(i%5==0?15:10),i%5==0?0xffd3c6a7:0xff657566);}
            g.drawString(font,"87.5",x+7,y+19,0xffa8b69e,false);g.drawString(font,"108.0",x+getWidth()-35,y+19,0xffa8b69e,false);
            if(!stations.isEmpty())for(int i=0;i<stations.size();i++){int sx=x+8+(int)((getWidth()-16)*i/(double)Math.max(1,stations.size()-1));g.fill(sx,y+13,sx+2,y+16,0xff87ac78);}
            int needle=x+8+(int)((getWidth()-16)*value);g.fill(needle-1,y+2,needle+1,y+28,AMBER);
        }
    }
    private final class MixSlider extends AbstractSliderButton {
        private final boolean bass;
        private boolean dragging;
        private int sent;
        MixSlider(boolean bass){super(left+(bass?156:12),top+204,132,18,Component.empty(),0);this.bass=bass;sync();setTooltip(Tooltip.create(Component.literal(bass?ru.custommusic.Texts.tr("legacy.custommusic.m071"):ru.custommusic.Texts.tr("legacy.custommusic.m072"))));}
        int amount(){return bass?(int)Math.round(value*24)-12:(int)Math.round(value*100);}
        @Override protected void updateMessage(){setMessage(Component.literal(bass?ru.custommusic.Texts.tr("legacy.custommusic.m073")+(amount()>0?"+":"")+amount()+ru.custommusic.Texts.tr("legacy.custommusic.m074"):ru.custommusic.Texts.tr("legacy.custommusic.m075")+amount()+"%"));}
        @Override protected void applyValue(){int v=amount();if(v!=sent){sent=v;control(bass?6:5,v);}}
        @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial){StudioUi.slider(g,getX(),getY(),getWidth(),getHeight(),value,getMessage().getString(),isHoveredOrFocused(),bass?StudioUi.COPPER:StudioUi.GREEN);}
        @Override public void onClick(double x,double y){dragging=true;super.onClick(x,y);}
        @Override public void onRelease(double x,double y){super.onRelease(x,y);dragging=false;}
        void sync(){MusicEntity e=entity();if(e==null||dragging||isFocused())return;value=bass?(e.bassDb+12)/24.0:e.volumePercent/100.0;sent=amount();updateMessage();}
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        renderBackground(g,mx,my,partial);
        g.fill(left,top,left+W,top+H,0xff4c392b);g.fill(left+2,top+2,left+W-2,top+H-2,0xffac7b49);
        g.fill(left+4,top+4,left+W-4,top+H-4,DARK);g.fill(left+7,top+33,left+W-7,top+104,0xff1f2d24);
        g.drawCenteredString(font,ru.custommusic.Texts.tr("legacy.custommusic.m056"),left+W/2,top+15,INK);
        MusicEntity e=entity();String name=selected>=0?stations.get(selected).name():(e==null?ru.custommusic.Texts.tr("legacy.custommusic.m076"):e.radioName);
        if(name==null||name.isBlank())name=ru.custommusic.Texts.tr("legacy.custommusic.m076");
        g.drawCenteredString(font,font.plainSubstrByWidth(name,258),left+W/2,top+40,INK);
        int frequency=selected<0?(e==null?875:e.radioFrequency):RadioStations.frequency(selected,stations.size());
        g.drawCenteredString(font,String.format(java.util.Locale.ROOT,"%.1f",frequency/10.0)+ru.custommusic.Texts.tr("legacy.custommusic.m077"),left+W/2,top+54,0xffd6ad66);
        String details=selected>=0?stations.get(selected).country()+"  ·  "+stations.get(selected).tags():ru.custommusic.Texts.tr("legacy.custommusic.m078");
        g.drawString(font,font.plainSubstrByWidth(details,276),left+12,top+167,MUTED,false);
        String streamStatus=e!=null&&!e.radioUrl.isBlank()?LiveRadioStream.status(e.radioUrl):"";
        String shownStatus=streamStatus.isEmpty()?status:streamStatus;
        g.drawString(font,font.plainSubstrByWidth(shownStatus,276),left+12,top+184,0xffd9c6a2,false);
        for(var widget:renderables)widget.render(g,mx,my,partial);
    }
}
