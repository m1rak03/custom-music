package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Compact transport, recording studio and internet library, sharing one visual language. */
public class MusicScreen extends ScalableNativeInventoryScreen<MusicMenu> {
    private EditBox input;
    private Button pause,upload,choose,searchButton;
    private MixerSlider volumeSlider,bassSlider;
    private boolean internet,searching;
    private String query="",fileSource="",internetStatus=ru.custommusic.Texts.tr("legacy.custommusic.m117");
    private List<InternetMusic.Track> results=List.of();
    private int request;
    private CompletableFuture<?> pending;
    private final java.util.List<Button> seekButtons=new java.util.ArrayList<>();

    public MusicScreen(MusicMenu menu,Inventory inventory,Component title) {
        super(menu,inventory,title);imageWidth=244;imageHeight=240;
        inventoryLabelX=31;inventoryLabelY=menu.entity.writer()?146:149;
    }
    private StudioUi.ActionButton button(int x,int y,int w,int h,String label,Runnable action) {
        return addRenderableWidget(new StudioUi.ActionButton(leftPos+x,topPos+y,w,h,label,action));
    }
    private StudioUi.ActionButton primary(int x,int y,int w,int h,String label,Runnable action) {
        return addRenderableWidget(new StudioUi.ActionButton(leftPos+x,topPos+y,w,h,label,action,true,false,()->false));
    }
    private void hint(AbstractWidget widget,String text) {widget.setTooltip(Tooltip.create(Component.literal(text)));}
    private void control(int action,int value) {
        Network.send(new Network.Packet(0,menu.entity.getBlockPos(),"","",action,value,new byte[0]));
    }
    private void saveInput() {
        if(input==null)return;if(internet)query=input.getValue();else fileSource=input.getValue();
    }
    private void cancelRequest() {request++;if(pending!=null)pending.cancel(true);pending=null;searching=false;}
    private void rebuild() {clearWidgets();init();}
    private void showInternet(boolean value) {
        if(internet==value)return;saveInput();cancelRequest();internet=value;rebuild();
    }
    private void browse(String url) {saveInput();BrowserScreenBridge.open(this,url);}
    @Override protected void init() {
        super.init();
        seekButtons.clear();
        input=null;pause=null;upload=null;choose=null;searchButton=null;volumeSlider=null;bassSlider=null;
        if(menu.entity.writer()||menu.entity.radio()) {
            addRenderableWidget(new StudioUi.ActionButton(leftPos+141,topPos+3,43,14,menu.entity.radio()?ru.custommusic.Texts.tr("legacy.custommusic.m118"):ru.custommusic.Texts.tr("legacy.custommusic.m119"),()->showInternet(false),false,false,()->!internet));
            addRenderableWidget(new StudioUi.ActionButton(leftPos+187,topPos+3,45,14,ru.custommusic.Texts.tr("legacy.custommusic.m120"),()->showInternet(true),false,false,()->internet));
        } else {
            hint(button(172,3,60,14,ru.custommusic.Texts.tr("legacy.custommusic.m121"),()->browse("https://www.radio-browser.info/")),ru.custommusic.Texts.tr("legacy.custommusic.m122"));
        }
        if(internet){initInternet();return;}
        if(menu.entity.writer())initWriter();else initPlayer();
    }
    private EditBox textField(int x,int y,int width,String label,String value,String placeholder) {
        EditBox field=new EditBox(font,leftPos+x,topPos+y,width,14,Component.literal(label));
        field.setBordered(false);field.setMaxLength(4096);field.setTextColor(StudioUi.INK&0xffffff);
        field.setTextColorUneditable(StudioUi.MUTED&0xffffff);field.setValue(value);field.setHint(Component.literal(placeholder));
        return addRenderableWidget(field);
    }
    private void initWriter() {
        input=textField(16,67,212,ru.custommusic.Texts.tr("legacy.custommusic.m123"),fileSource,ru.custommusic.Texts.tr("legacy.custommusic.m124"));
        choose=button(12,89,107,20,ru.custommusic.Texts.tr("legacy.custommusic.m125"),()->ClientMusic.chooseFile(menu.entity.getBlockPos()));
        hint(choose,ru.custommusic.Texts.tr("legacy.custommusic.m126"));
        upload=primary(125,89,107,20,ru.custommusic.Texts.tr("legacy.custommusic.m127"),()->{fileSource=input.getValue();ClientMusic.fromText(menu.entity.getBlockPos(),fileSource);});
        hint(upload,ru.custommusic.Texts.tr("legacy.custommusic.m128"));
        hint(button(158,112,74,18,ru.custommusic.Texts.tr("legacy.custommusic.m129"),ClientMusic::cancelUpload),ru.custommusic.Texts.tr("legacy.custommusic.m130"));
    }
    private void initPlayer() {
        if(menu.entity.radio()) {
            hint(primary(133,47,99,27,ru.custommusic.Texts.tr("legacy.custommusic.m131"),()->{saveInput();minecraft.setScreen(new FmRadioScreen(this,menu.entity.getBlockPos()));}),ru.custommusic.Texts.tr("legacy.custommusic.m132"));
            hint(button(39,23,102,16,ru.custommusic.Texts.tr("legacy.custommusic.m019"),()->browse("https://www.radio-browser.info/")),ru.custommusic.Texts.tr("legacy.custommusic.m133"));
        } else {
            for(int i=0;i<menu.entity.getContainerSize();i++) {
                int index=i;
                Button disc=addRenderableWidget(new StudioUi.ActionButton(leftPos+10+(i%10)*22,topPos+39+(i/10)*30,21,12,Integer.toString(i+1),()->control(3,index),false,false,()->menu.entity.selected==index));
                hint(disc,ru.custommusic.Texts.tr("legacy.custommusic.m134")+(i+1)+ru.custommusic.Texts.tr("legacy.custommusic.m135"));
            }
        }
        seekButtons.add(button(12,84,38,20,"|<",()->control(1,0)));
        seekButtons.add(button(54,84,40,20,ru.custommusic.Texts.tr("legacy.custommusic.m136"),()->control(4,-10)));
        pause=primary(98,84,48,20,ru.custommusic.Texts.tr("legacy.custommusic.m137"),()->control(0,0));
        hint(pause,ru.custommusic.Texts.tr("legacy.custommusic.m138"));
        seekButtons.add(button(150,84,40,20,ru.custommusic.Texts.tr("legacy.custommusic.m139"),()->control(4,10)));
        seekButtons.add(button(194,84,38,20,">|",()->control(2,0)));
        for(var b:seekButtons) hint(b,ru.custommusic.Texts.tr("legacy.custommusic.m140"));
        volumeSlider=addRenderableWidget(new MixerSlider(false));bassSlider=addRenderableWidget(new MixerSlider(true));
    }
    private void initInternet() {
        input=textField(16,34,162,ru.custommusic.Texts.tr("legacy.custommusic.m141"),query,ru.custommusic.Texts.tr("legacy.custommusic.m142"));
        searchButton=primary(188,29,44,22,searching?"…":ru.custommusic.Texts.tr("legacy.custommusic.m063"),this::search);
        hint(searchButton,ru.custommusic.Texts.tr("legacy.custommusic.m143"));
        hint(button(12,55,67,20,ru.custommusic.Texts.tr("legacy.custommusic.m057"),()->{
            try {browse(InternetMusic.audioUri(input.getValue().trim()).toString());}
            catch(Exception ex){internetStatus=ru.custommusic.Texts.tr("legacy.custommusic.m144");}
        }),ru.custommusic.Texts.tr("legacy.custommusic.m145"));
        button(83,55,71,20,"Spotify",()->browse("https://open.spotify.com/search/"+URLEncoder.encode(input.getValue(),StandardCharsets.UTF_8).replace("+","%20")));
        button(158,55,74,20,ru.custommusic.Texts.tr("legacy.custommusic.m024"),()->browse("https://music.yandex.ru/search?text="+URLEncoder.encode(input.getValue(),StandardCharsets.UTF_8)));
        for(int i=0;i<results.size();i++) {
            InternetMusic.Track track=results.get(i);int index=i;
            Button result=addRenderableWidget(new StudioUi.ActionButton(leftPos+12,topPos+91+i*22,220,18,String.format("%02d  %s",i+1,track.title()),()->importTrack(track),false,true,()->false));
            hint(result,track.title()+ru.custommusic.Texts.tr("legacy.custommusic.m146"));
            result.active=!ClientMusic.busy;
        }
    }
    private void search() {
        cancelRequest();query=input.getValue();results=List.of();int token=request;
        ClientMusic.status="";internetStatus=ru.custommusic.Texts.tr("legacy.custommusic.m147");searching=true;
        var future=InternetMusic.search(query);pending=future;rebuild();
        future.whenComplete((list,error)->minecraft.execute(()->{
            if(token!=request||minecraft.screen!=this||!internet)return;
            searching=false;pending=null;
            if(error!=null){Throwable cause=error.getCause()==null?error:error.getCause();internetStatus=cause.getMessage()==null?ru.custommusic.Texts.tr("legacy.custommusic.m148"):cause.getMessage();}
            else {results=list;internetStatus=list.isEmpty()?ru.custommusic.Texts.tr("legacy.custommusic.m149"):ru.custommusic.Texts.tr("legacy.custommusic.m150")+(menu.entity.radio()?ru.custommusic.Texts.tr("legacy.custommusic.m004"):ru.custommusic.Texts.tr("legacy.custommusic.m151"));}
            saveInput();rebuild();
        }));
    }
    private void importTrack(InternetMusic.Track track) {
        if(ClientMusic.busy)return;
        saveInput();cancelRequest();int token=request;internetStatus=ru.custommusic.Texts.tr("legacy.custommusic.m152");
        var future=InternetMusic.resolve(track);pending=future;
        future.whenComplete((url,error)->minecraft.execute(()->{
            if(token!=request||minecraft.screen!=this||!internet)return;
            pending=null;
            if(error!=null){Throwable cause=error.getCause()==null?error:error.getCause();internetStatus=cause.getMessage()==null?ru.custommusic.Texts.tr("legacy.custommusic.m153"):cause.getMessage();}
            else {ClientMusic.fromText(menu.entity.getBlockPos(),url,track.title());internetStatus=ru.custommusic.Texts.tr("legacy.custommusic.m154");}
        }));
    }
    @Override protected void containerTick() {
        super.containerTick();
        if(pause!=null)pause.setMessage(Component.literal(menu.entity.playing?ru.custommusic.Texts.tr("legacy.custommusic.m058"):ru.custommusic.Texts.tr("legacy.custommusic.m137")));
        if(choose!=null){choose.active=!ClientMusic.busy;upload.active=!ClientMusic.busy&&input!=null&&!input.getValue().isBlank();}
        if(volumeSlider!=null){volumeSlider.sync();bassSlider.sync();}
        for(var b:seekButtons)b.active=!menu.entity.liveRadio();
        if(searchButton!=null)searchButton.active=input!=null&&!input.getValue().isBlank();
    }
    private final class MixerSlider extends AbstractSliderButton {
        private final boolean bass;
        private boolean dragging;
        private int lastSent;
        MixerSlider(boolean bass) {
            super(leftPos+(bass?125:12),topPos+117,107,18,Component.empty(),bass?(menu.entity.bassDb+12)/24.0:menu.entity.volumePercent/100.0);
            this.bass=bass;lastSent=amount();updateMessage();
            setTooltip(Tooltip.create(Component.literal(bass?ru.custommusic.Texts.tr("legacy.custommusic.m155"):ru.custommusic.Texts.tr("legacy.custommusic.m156"))));
        }
        int amount(){return bass?(int)Math.round(value*24)-12:(int)Math.round(value*100);}
        @Override protected void updateMessage(){setMessage(Component.literal(bass?ru.custommusic.Texts.tr("legacy.custommusic.m073")+(amount()>0?"+":"")+amount()+ru.custommusic.Texts.tr("legacy.custommusic.m074"):ru.custommusic.Texts.tr("legacy.custommusic.m157")+amount()+"%"));}
        @Override protected void applyValue(){int current=amount();if(current!=lastSent){lastSent=current;control(bass?6:5,current);}}
        @Override public void renderWidget(GuiGraphics g,int mx,int my,float partial){StudioUi.slider(g,getX(),getY(),getWidth(),getHeight(),value,getMessage().getString(),isHoveredOrFocused(),bass?StudioUi.COPPER:StudioUi.GREEN);}
        @Override public void onClick(double x,double y){dragging=true;super.onClick(x,y);}
        @Override public void onRelease(double x,double y){dragging=false;super.onRelease(x,y);}
        void sync(){if(dragging||isFocused())return;value=bass?(menu.entity.bassDb+12)/24.0:menu.entity.volumePercent/100.0;lastSent=amount();updateMessage();}
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY) {
        StudioUi.frame(g,leftPos,topPos,imageWidth,imageHeight);
        if(internet) {
            StudioUi.panel(g,leftPos+12,topPos+29,171,22);
            if(input!=null&&input.isFocused())g.fill(leftPos+12,topPos+50,leftPos+183,topPos+51,StudioUi.COPPER);
            StudioUi.panel(g,leftPos+8,topPos+83,228,119);
            StudioUi.panel(g,leftPos+8,topPos+204,228,28);return;
        }
        if(menu.entity.writer()) {
            StudioUi.panel(g,leftPos+8,topPos+23,228,31);
            StudioUi.panel(g,leftPos+12,topPos+62,220,22);
            if(input!=null&&input.isFocused())g.fill(leftPos+12,topPos+83,leftPos+232,topPos+84,StudioUi.COPPER);
            StudioUi.panel(g,leftPos+8,topPos+86,228,44);
            StudioUi.panel(g,leftPos+8,topPos+132,228,13);
        } else {
            StudioUi.panel(g,leftPos+8,topPos+20,228,62);
            if(menu.entity.radio())drawRadioDial(g);
            StudioUi.panel(g,leftPos+8,topPos+82,228,65);
            long duration=DiscData.duration(menu.entity.getItem(menu.entity.selected));
            StudioUi.progress(g,leftPos+12,topPos+114,220,duration<=0?0:menu.entity.position()/(double)duration,StudioUi.GREEN);
        }
        int invY=menu.entity.writer()?146:149;
        StudioUi.panel(g,leftPos+26,topPos+invY-2,192,imageHeight-invY-5);
        int discSlots=menu.entity.getContainerSize();
        for(int i=0;i<menu.slots.size();i++) {
            var slot=menu.slots.get(i);
            StudioUi.slot(g,leftPos+slot.x,topPos+slot.y,i<discSlots&&!menu.entity.writer()&&i==menu.entity.selected);
        }
    }
    private void drawRadioDial(GuiGraphics g) {
        g.fill(leftPos+13,topPos+46,leftPos+125,topPos+75,StudioUi.COPPER);
        g.fill(leftPos+15,topPos+48,leftPos+123,topPos+73,StudioUi.INSET);
        for(int x=19;x<121;x+=10)g.fill(leftPos+x,topPos+51,leftPos+x+1,topPos+((x-19)%20==0?60:56),StudioUi.MUTED);
        int needle=19+(int)((menu.entity.radioFrequency-875)/205.0*100);
        g.fill(leftPos+needle,topPos+49,leftPos+needle+2,topPos+64,StudioUi.COPPER);
        StudioUi.centeredLabel(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m158")),leftPos+69,topPos+64,102,StudioUi.INK);
    }
    private String status() {
        if(menu.entity.liveRadio()) {String live=LiveRadioStream.status(menu.entity.radioUrl);return menu.entity.playing?(live.isEmpty()?ru.custommusic.Texts.tr("legacy.custommusic.m100"):live):ru.custommusic.Texts.tr("legacy.custommusic.m159");}
        if(!ClientMusic.status.isEmpty())return ClientMusic.status;
        if(internet)return internetStatus;
        if(menu.entity.writer())return ClientMusic.busy?ru.custommusic.Texts.tr("legacy.custommusic.m160"):ru.custommusic.Texts.tr("legacy.custommusic.m161");
        return menu.entity.playing?ru.custommusic.Texts.tr("legacy.custommusic.m162"):ru.custommusic.Texts.tr("legacy.custommusic.m163");
    }
    @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY) {
        if(internet) {
            StudioUi.label(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m164")),10,7,124,StudioUi.INK);
            if(results.isEmpty()) {
                StudioUi.centeredLabel(g,font,Component.literal(searching?ru.custommusic.Texts.tr("legacy.custommusic.m165"):ru.custommusic.Texts.tr("legacy.custommusic.m166")),122,126,216,StudioUi.INK);
                StudioUi.centeredLabel(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m167")),122,141,216,StudioUi.MUTED);
            }
            StudioUi.wrapLabel(g,font,Component.literal(status()),13,207,218,2,StudioUi.MUTED);
            return;
        }
        String heading=menu.entity.radio()?ru.custommusic.Texts.tr("legacy.custommusic.m056"):title.getString();
        StudioUi.label(g,font,Component.literal(heading),10,7,menu.entity.writer()||menu.entity.radio()?124:154,StudioUi.INK);
        StudioUi.label(g,font,playerInventoryTitle,31,inventoryLabelY,181,StudioUi.MUTED);
        if(menu.entity.writer()) {
            StudioUi.label(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m168")),39,29,193,StudioUi.INK);
            StudioUi.label(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m169")),39,41,193,StudioUi.MUTED);
            StudioUi.label(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m170")),12,55,220,StudioUi.MUTED);
            StudioUi.label(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m171")),12,116,141,StudioUi.MUTED);
            StudioUi.lamp(g,13,137,ClientMusic.busy?StudioUi.COPPER:StudioUi.GREEN);
            StudioUi.label(g,font,Component.literal(status()),21,135,205,StudioUi.MUTED);
        } else {
            String track=menu.entity.liveRadio()?menu.entity.radioName:DiscData.title(menu.entity.getItem(menu.entity.selected));
            if(menu.entity.radio()) {
                StudioUi.lamp(g,147,28,menu.entity.playing?StudioUi.GREEN:StudioUi.COPPER);
                StudioUi.label(g,font,Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m172")),154,26,78,StudioUi.MUTED);
            }
            long seconds=menu.entity.position()/1000;
            StudioUi.label(g,font,track.isEmpty()?Component.literal(ru.custommusic.Texts.tr("legacy.custommusic.m095")):Component.literal(track),12,106,146,StudioUi.INK);
            String time=menu.entity.liveRadio()?"LIVE":String.format("%d:%02d",seconds/60,seconds%60);
            var clock=StudioUi.fitLabel(font,Component.literal(time),70);
            g.drawString(font,clock,232-font.width(clock),106,StudioUi.COPPER,false);
            StudioUi.lamp(g,13,140,menu.entity.playing?StudioUi.GREEN:StudioUi.COPPER);
            StudioUi.label(g,font,Component.literal(status()),21,138,207,StudioUi.MUTED);
        }
    }
    @Override protected void renderPanel(GuiGraphics g,int mouseX,int mouseY,float partial) {
        if(internet) {
            renderBackground(g,mouseX,mouseY,partial);renderBg(g,partial,mouseX,mouseY);
            for(var widget:renderables)widget.render(g,mouseX,mouseY,partial);
            g.pose().pushPose();g.pose().translate(leftPos,topPos,0);renderLabels(g,mouseX,mouseY);g.pose().popPose();return;
        }
        super.renderPanel(g,mouseX,mouseY,partial);
    }
    @Override protected void panelTooltips(GuiGraphics g,int mx,int my,int sx,int sy){
        if(!internet)super.panelTooltips(g,mx,my,sx,sy);
        if(internet){
            var text=Component.literal(status());
            if(isHovering(13,207,218,20,mx,my)&&font.split(text,218).size()>2)g.renderTooltip(font,text,sx,sy);
            return;
        }
        int y=menu.entity.writer()?135:138;
        var text=Component.literal(status());
        if(isHovering(21,y,207,10,mx,my)&&font.width(text)>205){g.renderTooltip(font,text,sx,sy);return;}
        if(!menu.entity.writer()){
            String track=menu.entity.liveRadio()?menu.entity.radioName:DiscData.title(menu.entity.getItem(menu.entity.selected));
            if(!track.isEmpty()&&font.width(track)>146&&isHovering(12,106,146,9,mx,my))g.renderTooltip(font,Component.literal(track),sx,sy);
        }
    }
    @Override public void removed(){saveInput();cancelRequest();super.removed();}
    @Override protected boolean panelMouseClicked(double x,double y,int button) {
        if(!internet)return super.panelMouseClicked(x,y,button);
        for(var child:children())if(child.mouseClicked(x,y,button)){setFocused(child);setDragging(true);return true;}
        return true;
    }
    @Override protected boolean panelMouseDragged(double x,double y,int button,double dx,double dy) {
        if(!internet)return super.panelMouseDragged(x,y,button,dx,dy);
        return getFocused()!=null&&getFocused().mouseDragged(x,y,button,dx,dy);
    }
    @Override protected boolean panelMouseReleased(double x,double y,int button) {
        if(!internet)return super.panelMouseReleased(x,y,button);
        setDragging(false);return getFocused()!=null&&getFocused().mouseReleased(x,y,button);
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(internet) {
            if(key==256){onClose();return true;}
            if(key==org.lwjgl.glfw.GLFW.GLFW_KEY_TAB)return super.keyPressed(key,scan,modifiers);
            if((key==257||key==335)&&input!=null&&input.isFocused()&&searchButton!=null&&searchButton.active){search();return true;}
            return getFocused()!=null&&getFocused().keyPressed(key,scan,modifiers);
        }
        if(input!=null&&input.isFocused()&&key!=256&&key!=org.lwjgl.glfw.GLFW.GLFW_KEY_TAB)return input.keyPressed(key,scan,modifiers)||true;
        return super.keyPressed(key,scan,modifiers);
    }
}
