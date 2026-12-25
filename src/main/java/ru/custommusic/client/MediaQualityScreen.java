package ru.custommusic.client;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.AdaptiveQualityPolicy;
import ru.custommusic.MediaLimitsConfig;
import ru.custommusic.HostTrafficMeter;
import ru.custommusic.MediaTransportConfig;

/** Local web-wall sender preferences. No remote receiver data or commands. */
final class MediaQualityScreen extends Screen {
    private final BooleanSupplier current,localHost;
    private final Supplier<AdaptiveQualityPolicy.Profile> effective;
    private final Supplier<HostTrafficMeter.Window> traffic;
    private final Runnable close;
    private MediaQualityOptions.Layout layout;
    private Button mode,preset;
    private boolean closed;
    private Component notice;
    MediaQualityScreen(BooleanSupplier current,BooleanSupplier localHost,Supplier<AdaptiveQualityPolicy.Profile> effective,Supplier<HostTrafficMeter.Window> traffic,Runnable close){
        super(tr("title"));this.current=current;this.localHost=localHost;this.effective=effective;this.traffic=traffic;this.close=close;
    }
    static Component tr(String key,Object...args){return Component.translatable("quality.custommusic."+key,args);}
    private boolean live(){return !closed&&current.getAsBoolean();}
    private boolean host(){return live()&&localHost.getAsBoolean();}
    private static boolean loaded(){return MediaTransportConfig.SPEC.isLoaded()&&MediaLimitsConfig.SPEC.isLoaded();}
    private boolean editable(){return MediaQualityOptions.editable(live(),host(),loaded());}
    private void refreshButtons(){
        if(mode==null||preset==null)return;
        boolean enabled=editable(),auto=MediaTransportConfig.autoQuality();
        mode.active=preset.active=enabled;mode.setMessage(tr(auto?"auto":"manual"));
        mode.setTooltip(Tooltip.create(tr(auto?"auto_hint":"manual_hint")));
    }
    private void toggle(){
        if(!editable())return;
        try{
            MediaTransportConfig.AUTO_QUALITY.set(!MediaTransportConfig.autoQuality());
            MediaTransportConfig.SPEC.save();notice=null;
        }catch(RuntimeException failed){notice=tr("save_error");}
        refreshButtons();
    }
    private void nextPreset(){
        if(!editable())return;
        boolean auto=MediaTransportConfig.autoQuality();
        var next=MediaQualityOptions.next(MediaTransportConfig.profile());
        try{
            // Only a deliberate user click writes the configured profile.
            // Adaptation itself never writes either config.
            MediaTransportConfig.WIDTH.set(next.width());MediaTransportConfig.HEIGHT.set(next.height());
            MediaTransportConfig.FPS.set(next.fps());MediaTransportConfig.QUALITY.set(next.quality());
            if(!auto){
                int width=MediaLimitsConfig.value(MediaLimitsConfig.WIDTH),height=MediaLimitsConfig.value(MediaLimitsConfig.HEIGHT);
                int nextWidth=MediaQualityOptions.textureLimit(width,next.width(),false);
                int nextHeight=MediaQualityOptions.textureLimit(height,next.height(),false);
                if(nextWidth!=width||nextHeight!=height){
                    MediaLimitsConfig.WIDTH.set(nextWidth);MediaLimitsConfig.HEIGHT.set(nextHeight);MediaLimitsConfig.SPEC.save();
                }
            }
            MediaTransportConfig.SPEC.save();notice=null;
        }catch(RuntimeException failed){notice=tr("save_error");}
        refreshButtons();
    }
    @Override protected void init(){
        String prior=mode==null||getFocused()==mode?"mode":getFocused()==preset?"preset":"";
        layout=MediaQualityOptions.Layout.fit(width,height,ru.custommusic.ClientUiConfig.scale());
        int x=layout.x(),w=layout.content();
        mode=addRenderableWidget(StudioUi.button(tr(MediaTransportConfig.autoQuality()?"auto":"manual"),b->toggle()).bounds(x,67,w,20).build());
        preset=addRenderableWidget(StudioUi.button(tr("next_profile"),b->nextPreset()).bounds(x,93,w,20).build());
        addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x+w-104,layout.height()-27,104,20).build());
        refreshButtons();
        if(prior.equals("mode")&&mode.active)setFocused(mode);else if(prior.equals("preset")&&preset.active)setFocused(preset);
    }
    @Override public void tick(){refreshButtons();}
    private static Component profile(String key,AdaptiveQualityPolicy.Profile p){return tr(key,p.width(),p.height(),p.fps(),p.quality());}
    private void lines(GuiGraphics g,Component message,int y,int color,int max){
        if(message==null)return;
        var lines=font.split(message,layout.content());
        for(int i=0;i<Math.min(max,lines.size());i++)g.drawString(font,lines.get(i),layout.x(),y+9*i,color,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        refreshButtons();
        StudioUi.background(g,width,height);g.pose().pushPose();g.pose().scale(layout.scale(),layout.scale(),1);
        mx=(int)(mx/layout.scale());my=(int)(my/layout.scale());
        boolean auto=MediaTransportConfig.autoQuality();
        g.drawCenteredString(font,title,layout.width()/2,8,StudioUi.INK);
        lines(g,tr("local_hint"),22,StudioUi.MUTED,2);
        if(loaded())lines(g,profile(auto?"ceiling":"configured",MediaTransportConfig.profile()),43,StudioUi.INK,2);
        for(var widget:renderables)widget.render(g,mx,my,partial);
        var target=host()?effective.get():null;
        if(target!=null)lines(g,profile("current",target),120,StudioUi.GREEN,2);
        else if(host())lines(g,tr("waiting"),120,StudioUi.MUTED,2);
        if(host()){
            var measure=traffic.get();
            Component local=measure==null?Component.translatable("load.custommusic.unknown"):
                Component.translatable("load.custommusic.jpeg",measure.bytesPerSecond(),measure.budgetBytesPerSecond(),measure.accepted(),measure.rejected());
            lines(g,local,143,StudioUi.MUTED,2);
        }
        lines(g,tr(auto?"auto_hint":"manual_hint"),166,StudioUi.MUTED,3);
        lines(g,tr("target_hint"),202,StudioUi.MUTED,3);
        Component status=!live()?tr("context_lost"):!host()?tr("host_only"):!loaded()?tr("config_unavailable"):notice;
        lines(g,status,239,StudioUi.RED,3);
        g.pose().popPose();
    }
    @Override public boolean mouseClicked(double x,double y,int b){return super.mouseClicked(x/layout.scale(),y/layout.scale(),b);}
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x/layout.scale(),y/layout.scale(),dx,dy);}
    @Override public void onClose(){if(!closed){closed=true;close.run();}}
    @Override public void removed(){closed=true;super.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
