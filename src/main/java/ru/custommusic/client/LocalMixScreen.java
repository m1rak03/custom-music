package ru.custommusic.client;

import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;

/** Quiet zones are independent of equipment and only alter local listener gain. */
final class LocalMixScreen extends ScalableMenuScreen {
    private final LocalMixState model;
    private final Object listener,world,connection;
    private int x,y,w,radius=16,zoneIndex;
    private Button enabled,add,remove,zone;
    static Component tr(String id,Object...args){return Component.translatable("localmix.custommusic."+id,args);}
    LocalMixScreen(){
        super(tr("quiet"));
        var mc=Minecraft.getInstance();listener=mc.player;world=mc.level;connection=mc.getConnection();model=LocalPlaybackGain.current();
    }
    private boolean current(){
        return model!=null&&model==LocalPlaybackGain.current()&&minecraft!=null&&minecraft.player==listener&&
            minecraft.level==world&&minecraft.getConnection()==connection;
    }
    private String dim(){return minecraft.level.dimension().location().toString();}
    private Button button(int xx,int yy,int ww,Component text,Runnable action){
        return addRenderableWidget(StudioUi.button(text,b->{if(current()){action.run();refresh();}}).bounds(x+xx,y+yy,ww,18).tooltip(Tooltip.create(text)).build());
    }
    private void slider(int yy,Component label,int value,int min,int max,IntConsumer change){
        var s=new AbstractSliderButton(x,y+yy,w,18,label,(value-min)/(double)(max-min)){
            int selected(){return min+(int)Math.round(this.value*(max-min));}
            @Override protected void updateMessage(){setMessage(label.copy().append(": "+selected()+(max==100?"%":"")));setTooltip(Tooltip.create(getMessage()));}
            @Override protected void applyValue(){if(current())change.accept(selected());}
            @Override public void renderWidget(GuiGraphics g,int mouseX,int mouseY,float partial){
                StudioUi.slider(g,getX(),getY(),getWidth(),getHeight(),value,getMessage().getString(),isFocused(),StudioUi.COPPER);
            }
        };
        s.setMessage(label.copy().append(": "+value+(max==100?"%":"")));s.setTooltip(Tooltip.create(s.getMessage()));addRenderableWidget(s);
    }
    @Override protected void init(){fitViewport(332,190);
        if(!current())return;
        w=Math.min(viewWidth()-12,320);x=(viewWidth()-w)/2;y=Math.max(2,(viewHeight()-153)/2);
        enabled=button(0,16,w,title,()->{model.enabled=!model.enabled;LocalPlaybackGain.changed(model);});
        slider(37,tr("radius"),radius,4,64,i->radius=i);
        add=button(0,58,w,tr("here"),()->{
            var p=minecraft.player.blockPosition();if(model.add(dim(),p.getX(),p.getY(),p.getZ(),radius)){zoneIndex=model.zones(dim()).size()-1;LocalPlaybackGain.changed(model);}
        });
        zone=button(0,79,w,title,()->{var n=model.zones(dim()).size();if(n>0)zoneIndex=(zoneIndex+1)%n;});
        remove=button(0,100,w,tr("remove"),()->{if(model.remove(dim(),zoneIndex))LocalPlaybackGain.changed(model);});
        button(0,122,w,Component.translatable("gui.done"),this::onClose);refresh();
    }
    private void caption(Button b,Component caption){
        b.setMessage(caption);b.setTooltip(Tooltip.create(caption));
    }
    private void refresh(){
        if(!current())return;
        if(enabled==null)return;
        caption(enabled,title.copy().append(": ").append(Component.translatable(model.enabled?"options.on":"options.off")));
        var rows=model.zones(dim());zoneIndex=Math.clamp(zoneIndex,0,Math.max(0,rows.size()-1));
        remove.active=!rows.isEmpty();zone.active=rows.size()>1;
        var p=minecraft.player.blockPosition();
        add.active=rows.size()<LocalMixState.MAX_ZONES&&rows.stream().noneMatch(z->z.x()==p.getX()&&z.y()==p.getY()&&z.z()==p.getZ());
        if(rows.isEmpty())caption(zone,tr("empty"));else{
            var z=rows.get(zoneIndex);caption(zone,Component.literal((zoneIndex+1)+"/"+rows.size()+"   "+z.x()+", "+z.y()+", "+z.z()+"   r="+z.radius()));
        }
    }
    @Override public void tick(){if(!current()){minecraft.setScreen(null);return;}refresh();}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void renderScaled(GuiGraphics g,int mx,int my,float dt){
        StudioUi.background(g,viewWidth(),viewHeight());StudioUi.frame(g,x-6,y-6,w+12,163);StudioUi.centeredLabel(g,font,title,viewWidth()/2,y+2,w,StudioUi.INK);
        for(var widget:renderables)widget.render(g,mx,my,dt);
        if(!LocalPlaybackGain.saved())StudioUi.centeredLabel(g,font,tr("unsaved"),viewWidth()/2,y+143,w,StudioUi.AMBER);
    }
}
