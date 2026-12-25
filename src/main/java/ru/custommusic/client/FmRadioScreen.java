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
    private static final int W=328,H=294;
    private static final int INK=StudioUi.INK, MUTED=StudioUi.MUTED, AMBER=StudioUi.COPPER, DARK=StudioUi.DARK;
    private final Screen parent;
    private final BlockPos pos;
    private int left,top,selected=-1,epoch;private float uiScale=1;
    private static final String[] COUNTRY={"RU","BY","KZ","UA","DE","FR","GB","US","JP","KR","IT","ES","PL","TR","BR","IN","AU","CA","MX","AR","ID","PH","ZA","NL","SE","NO","FI","CH","EG","NG",""};
 static final String[] GENRE={"","rock","pop","jazz","classical","news","talk","electronic","hip hop","ambient","metal","folk","sports","blues"};
 private int genre;
 private String genreLabel(){return Component.translatable("radio.custommusic.genre_"+(genre==0?"all":GENRE[genre].replace(' ','_'))).getString();}
 private void chooseCountry(){
    if(search!=null)query=search.getValue();
    java.util.List<Component> choices=new java.util.ArrayList<>();
    for(String value:COUNTRY)choices.add(Component.translatable("radio.custommusic.country_"+(value.isEmpty()?"world":value.toLowerCase(java.util.Locale.ROOT))));
    minecraft.setScreen(new RadioPickerScreen(this,Component.translatable("radio.custommusic.choose_country"),choices,country,i->{country=i;page=0;onlyFavorites=false;clearWidgets();init();if(pending==null)load();}));
 }
 private void chooseGenre(){
    if(search!=null)query=search.getValue();
    java.util.List<Component> choices=new java.util.ArrayList<>();
    for(int i=0;i<GENRE.length;i++)choices.add(Component.translatable("radio.custommusic.genre_"+(i==0?"all":GENRE[i].replace(' ','_'))));
    minecraft.setScreen(new RadioPickerScreen(this,Component.translatable("radio.custommusic.choose_genre"),choices,genre,i->{genre=i;page=0;onlyFavorites=false;clearWidgets();init();if(pending==null)load();}));
 }
 private String countryLabel(){String code=COUNTRY[country];return Component.translatable("radio.custommusic.country_"+(code.isEmpty()?"world":code.toLowerCase(java.util.Locale.ROOT))).getString();}
 private int country=COUNTRY.length-1,page;private boolean onlyFavorites;private RadioFavorites favorites;private Button star,previousPage,nextPage;
    private String query="",status=ru.custommusic.Texts.tr("legacy.custommusic.m055");
    private java.util.List<RadioStations.Station> stations=java.util.List.of();
    private CompletableFuture<?> pending;
    private EditBox search;
    private Dial dial;
    private Button play,retry;
    private MixSlider volume,bass;

    public FmRadioScreen(Screen parent,BlockPos pos){super(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m056")));this.parent=parent;this.pos=pos.immutable();}
    private MusicEntity entity(){return minecraft!=null&&minecraft.level!=null&&minecraft.level.getBlockEntity(pos) instanceof MusicEntity e?e:null;}
    private Button button(int x,int y,int width,String name,Runnable action){return addRenderableWidget(new StudioUi.ActionButton(left+x,top+y,width,18,name,action));}
    public int stationCount(){return stations.size();}
    @Override protected void init(){
        var viewport=UiViewport.fit(width,height,348,314,ru.custommusic.ClientUiConfig.scale());uiScale=viewport.scale();left=(viewport.width()-W)/2;top=(viewport.height()-H)/2;if(favorites==null)favorites=new RadioFavorites(minecraft.gameDirectory.toPath().resolve("config/custommusic/radio-favorites.json"));
        button(12,10,42,ru.custommusic.Texts.tr("legacy.custommusic.m022"),this::onClose);
        button(W-54,10,42,ru.custommusic.Texts.tr("legacy.custommusic.m057"),()->{if(selected>=0){String url=stations.get(selected).homepage();if(!LiveRadioStream.basicUrl(url))url="https://www.radio-browser.info/";BrowserScreenBridge.open(this,url);}});
        star=button(12,32,38,"☆",()->{if(selected<0||selected>=stations.size())return;try{favorites.toggle(stations.get(selected));status=Component.translatable("radio.custommusic.saved").getString();if(onlyFavorites)load();}catch(java.io.IOException ex){status=Component.translatable("radio.custommusic.save_error").getString();}});star.setTooltip(Tooltip.create(Component.translatable("radio.custommusic.favorite")));button(W-50,32,38,"★",()->{onlyFavorites=true;load();minecraft.setScreen(new RadioFavoritesScreen(this,favorites));}).setTooltip(Tooltip.create(Component.translatable("radio.custommusic.favorites")));
        previousPage=button(72,32,80,"◀ 96",()->changePage(-1));nextPage=button(W-152,32,80,"96 ▶",()->changePage(1));previousPage.setTooltip(Tooltip.create(UiAccessibilityScreen.tr("previous")));nextPage.setTooltip(Tooltip.create(UiAccessibilityScreen.tr("next")));
        dial=addRenderableWidget(new Dial());
        button(12,143,38,"|<",()->tune(Math.max(0,selected-1)));
        play=button(54,143,122,ru.custommusic.Texts.tr("legacy.custommusic.m058"),()->control(0,0));
        button(180,143,38,">|",()->tune(Math.min(stations.size()-1,selected+1)));
        button(12,168,146,countryLabel(),this::chooseCountry).setTooltip(Tooltip.create(Component.translatable("radio.custommusic.country_tip")));
        button(170,168,146,genreLabel(),this::chooseGenre).setTooltip(Tooltip.create(Component.translatable("radio.custommusic.genre_tip")));
        retry=button(222,143,94,Component.translatable("radio.custommusic.retry").getString(),this::retryStation);
        retry.setTooltip(Tooltip.create(Component.translatable("radio.custommusic.retry_help")));
        if(search!=null)query=search.getValue();search=addRenderableWidget(new EditBox(font,left+12,top+193,224,18,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m061"))));
        search.setMaxLength(100);search.setValue(query);search.setHint(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m062")));
        button(240,193,76,ru.custommusic.Texts.tr("legacy.custommusic.m063"),()->{query=search.getValue();page=0;load();});
        volume=addRenderableWidget(new MixSlider(false));bass=addRenderableWidget(new MixSlider(true));
        if(stations.isEmpty()&&pending==null)load();
    }
    private void load(){
        if(search!=null)query=search.getValue();
        if(onlyFavorites){if(pending!=null){pending.cancel(true);pending=null;}epoch++;stations=favorites.list(query);selected=-1;var e=entity();if(e!=null)for(int i=0;i<stations.size();i++)if(stations.get(i).url().equals(e.radioUrl))selected=i;status=Component.translatable("radio.custommusic.favorites").getString();if(dial!=null)dial.refresh();return;}
        if(pending!=null)pending.cancel(true);int token=++epoch;status=ru.custommusic.Texts.tr("legacy.custommusic.m064");
        var future=RadioStations.search(query,COUNTRY[country],GENRE[genre],page);pending=future;
        future.whenComplete((list,error)->minecraft.execute(()->{
            if(token!=epoch)return;pending=null;
            if(error!=null){status=Component.translatable("radio.custommusic.catalog_error").getString();return;}
            stations=list;selected=-1;MusicEntity e=entity();
            if(e!=null)for(int i=0;i<stations.size();i++)if(stations.get(i).url().equals(e.radioUrl)){selected=i;break;}
            status=list.isEmpty()?ru.custommusic.Texts.tr("legacy.custommusic.m066"):ru.custommusic.Texts.tr("legacy.custommusic.m067");
            if(dial!=null)dial.refresh();
        }));
    }
    private void changePage(int delta){if(onlyFavorites||page+delta<0||page+delta>20||delta>0&&stations.isEmpty())return;page+=delta;load();}
    public void useFavorite(RadioStations.Station station){onlyFavorites=true;query="";if(search!=null)search.setValue("");stations=favorites.list("");selected=-1;for(int i=0;i<stations.size();i++)if(stations.get(i).url().equals(station.url()))selected=i;minecraft.setScreen(this);tune(selected);}
    private void tune(int index){
        if(index<0||index>=stations.size())return;selected=index;
        RadioStations.Station station=stations.get(index);
        int frequency=RadioStations.frequency(index,stations.size());
        Network.send(new Network.Packet(6,pos,"",station.url(),frequency,0,station.name().getBytes(StandardCharsets.UTF_8)));
        status=ru.custommusic.Texts.tr("legacy.custommusic.m068")+station.name()+"…";if(dial!=null)dial.refresh();
    }
    private void retryStation(){
        if(selected>=0&&selected<stations.size()){tune(selected);return;}
        MusicEntity e=entity();
        if(e==null||!LiveRadioStream.basicUrl(e.radioUrl)){status=Component.translatable("radio.custommusic.no_station").getString();return;}
        Network.send(new Network.Packet(6,pos,"",e.radioUrl,e.radioFrequency,0,e.radioName.getBytes(StandardCharsets.UTF_8)));
        status=Component.translatable("radio.custommusic.retrying").getString();
    }
    private void control(int action,int value){Network.send(new Network.Packet(0,pos,"","",action,value,new byte[0]));}
    @Override public void tick(){
        if(parent instanceof MusicScreen screen && (minecraft.player==null || minecraft.player.containerMenu!=screen.getMenu())) {onClose();return;}
        MusicEntity e=entity();if(e==null||!e.radio()){onClose();return;}
        if(previousPage!=null)previousPage.active=!onlyFavorites&&page>0;
        if(nextPage!=null)nextPage.active=!onlyFavorites&&!stations.isEmpty()&&page<20;
        if(star!=null){star.active=selected>=0&&selected<stations.size();star.setMessage(Component.literal(star.active&&favorites.contains(stations.get(selected).url())?"★":"☆"));}
        if(retry!=null)retry.active=selected>=0||(e!=null&&LiveRadioStream.basicUrl(e.radioUrl));
        if(play!=null)play.setMessage(Component.literal(e.playing?ru.custommusic.Texts.tr("legacy.custommusic.m058"):ru.custommusic.Texts.tr("legacy.custommusic.m069")));
        if(volume!=null){volume.sync();bass.sync();}
    }
    public boolean mouseClicked(double x,double y,int b){return super.mouseClicked(x/uiScale,y/uiScale,b);}
    public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/uiScale,y/uiScale,b);}
    public void mouseMoved(double x,double y){super.mouseMoved(x/uiScale,y/uiScale);}
    public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/uiScale,y/uiScale,b,dx/uiScale,dy/uiScale);}
    public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x/uiScale,y/uiScale,dx,dy);}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){
        if(search!=null)query=search.getValue();
        if(parent instanceof MusicScreen screen && minecraft.player!=null && minecraft.player.containerMenu==screen.getMenu())minecraft.setScreen(parent);
        else minecraft.setScreen(null);
    }
    @Override public void removed(){epoch++;if(pending!=null){pending.cancel(true);pending=null;}super.removed();}

    private final class Dial extends AbstractSliderButton {
        private boolean dragging;private long lastTune;
        Dial(){super(left+12,top+98,W-24,31,Component.empty(),0);refresh();setTooltip(Tooltip.create(Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m070"))));}
        void refresh(){if(!dragging){value=selected<0?0:selected/(double)Math.max(1,stations.size()-1);updateMessage();}}
        @Override protected void updateMessage(){
            int frequency=selected<0?RadioStations.MIN_FREQUENCY:RadioStations.frequency(selected,stations.size());
            setMessage(Component.literal(String.format(Locale.ROOT,"%.1f",frequency/10d)+Component.translatable("radio.custommusic.virtual_dial").getString()));
        }
        @Override protected void applyValue(){
            // Smooth interactive tuning, throttled to avoid flooding the server
            // and repeatedly opening dozens of MP3 decoders while dragging.
            if(!dragging||stations.isEmpty())return;
            long now=SharedPlayback.now();int next=RadioStations.index(RadioStations.MIN_FREQUENCY+(int)Math.round(value*(RadioStations.MAX_FREQUENCY-RadioStations.MIN_FREQUENCY)),stations.size());
            if(next!=selected&&now-lastTune>750){lastTune=now;tune(next);}
        }
        @Override public void onClick(double x,double y){dragging=true;super.onClick(x,y);}
        @Override public void onRelease(double x,double y){super.onRelease(x,y);dragging=false;tune(RadioStations.index(RadioStations.MIN_FREQUENCY+(int)Math.round(value*(RadioStations.MAX_FREQUENCY-RadioStations.MIN_FREQUENCY)),stations.size()));}
        @Override public boolean keyPressed(int key,int scan,int mods){boolean handled=super.keyPressed(key,scan,mods);if(handled&&!dragging)tune(RadioStations.index(RadioStations.MIN_FREQUENCY+(int)Math.round(value*(RadioStations.MAX_FREQUENCY-RadioStations.MIN_FREQUENCY)),stations.size()));return handled;}
        @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial){
            int x=getX(),y=getY();g.fill(x,y,x+getWidth(),y+getHeight(),0xff111d28);g.fill(x,y,x+getWidth(),y+1,StudioUi.OUTLINE);
            for(int i=0;i<=20;i++){int tx=x+8+(getWidth()-16)*i/20;g.fill(tx,y+4,tx+1,y+(i%5==0?15:10),i%5==0?StudioUi.INK:StudioUi.MUTED);}
            g.drawString(font,"87.5",x+7,y+19,StudioUi.MUTED,false);g.drawString(font,"108.0",x+getWidth()-35,y+19,StudioUi.MUTED,false);
            if(!stations.isEmpty())for(int i=0;i<stations.size();i++){int sx=x+8+(int)((getWidth()-16)*i/(double)Math.max(1,stations.size()-1));g.fill(sx,y+13,sx+2,y+16,StudioUi.GREEN);}
            int needle=x+8+(int)((getWidth()-16)*value);g.fill(needle-1,y+2,needle+1,y+28,AMBER);
            if(isFocused())StudioUi.keyboardFocus(g,x,y,getWidth(),getHeight());
        }
    }
    private final class MixSlider extends AbstractSliderButton {
        private final boolean bass;
        private boolean dragging;
        private int sent;
        MixSlider(boolean bass){super(left+(bass?170:12),top+262,146,18,Component.empty(),0);this.bass=bass;sync();setTooltip(Tooltip.create(Component.literal(bass?ru.custommusic.Texts.tr("legacy.custommusic.m071"):ru.custommusic.Texts.tr("legacy.custommusic.m072"))));}
        int amount(){return bass?(int)Math.round(value*24)-12:(int)Math.round(value*100);}
        @Override protected void updateMessage(){setMessage(Component.literal(bass?ru.custommusic.Texts.tr("legacy.custommusic.m073")+(amount()>0?"+":"")+amount()+ru.custommusic.Texts.tr("legacy.custommusic.m074"):ru.custommusic.Texts.tr("legacy.custommusic.m075")+amount()+"%"));}
        @Override protected void applyValue(){int v=amount();if(v!=sent){sent=v;control(bass?6:5,v);}}
        @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial){StudioUi.slider(g,getX(),getY(),getWidth(),getHeight(),value,getMessage().getString(),isHoveredOrFocused(),bass?StudioUi.COPPER:StudioUi.GREEN);if(isFocused())StudioUi.keyboardFocus(g,getX(),getY(),getWidth(),getHeight());}
        @Override public void onClick(double x,double y){dragging=true;super.onClick(x,y);}
        @Override public void onRelease(double x,double y){super.onRelease(x,y);dragging=false;}
        void sync(){MusicEntity e=entity();if(e==null||dragging||isFocused())return;value=bass?(e.bassDb+12)/24.0:e.volumePercent/100.0;sent=amount();updateMessage();}
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        StudioUi.background(g,width,height);int px=mx,py=my;
        mx=(int)(mx/uiScale);my=(int)(my/uiScale);
        var tips=new MediaReadoutTips(font,mx,my);
        g.pose().pushPose();
        try{
            g.pose().scale(uiScale,uiScale,1);
            StudioUi.frame(g,left,top,W,H);
            StudioUi.centeredLabel(g,font,title,left+W/2,top+15,W-120,INK);tips.line(title,left+60,top+15,W-120);
            StudioUi.panel(g,left+7,top+55,W-14,81);
            StudioUi.panel(g,left+7,top+216,W-14,38);
            MusicEntity e=entity();String name=selected>=0?stations.get(selected).name():(e==null?ru.custommusic.Texts.tr("legacy.custommusic.m076"):e.radioName);
            if(name==null||name.isBlank())name=ru.custommusic.Texts.tr("legacy.custommusic.m076");
            Component station=Component.literal(name);
            StudioUi.centeredLabel(g,font,station,left+W/2,top+64,W-28,INK);tips.line(station,left+14,top+64,W-28);
            int frequency=selected<0?(e==null?875:e.radioFrequency):RadioStations.frequency(selected,stations.size());
            StudioUi.centeredLabel(g,font,Component.literal(String.format(Locale.ROOT,"%.1f",frequency/10.0)).append(Component.translatable("radio.custommusic.virtual_dial")),left+W/2,top+80,W-28,StudioUi.COPPER);
            String details=selected>=0?stations.get(selected).country()+"  ·  "+stations.get(selected).tags():ru.custommusic.Texts.tr("legacy.custommusic.m078");
            Component detail=Component.literal(details);
            StudioUi.label(g,font,detail,left+12,top+222,W-24,MUTED);tips.line(detail,left+12,top+222,W-24);
            String streamStatus=e!=null&&!e.radioUrl.isBlank()?LiveRadioStream.status(e.radioUrl):"";
            Component shown=Component.literal(streamStatus.isEmpty()?status:streamStatus);
            StudioUi.label(g,font,shown,left+12,top+238,W-24,MUTED);tips.line(shown,left+12,top+238,W-24);
            for(var widget:renderables)widget.render(g,mx,my,partial);
        }finally{g.pose().popPose();}
        if(!tips.render(g,px,py))StudioUi.renderClippedTooltip(g,font,children(),mx,my,px,py,uiScale);
    }
}
