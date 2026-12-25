package ru.custommusic.client;

import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;

/** Quiet zones are independent of equipment. Opening the desk explicitly requires a nearby DJ controller. */
final class LocalMixScreen extends ScalableMenuScreen {
    private final LocalMixState model;
    private final SpeakerMenu origin;
    private final SpeakerEntity desk;
    private final Object listener,world,connection;
    private int x,y,w,radius=16,zoneIndex;
    private final Button[] decks=new Button[2];
    private Button enabled,phones,add,remove,zone;
    static Component tr(String id,Object...args){return Component.translatable("localmix.custommusic."+id,args);}
    LocalMixScreen(SpeakerMenu origin,SpeakerEntity desk){
        super(tr(desk==null?"quiet":"dj"));this.origin=origin;this.desk=desk;
        var mc=Minecraft.getInstance();listener=mc.player;world=mc.level;connection=mc.getConnection();model=LocalPlaybackGain.current();
    }
    private boolean current(){
        return model!=null&&model==LocalPlaybackGain.current()&&minecraft!=null&&minecraft.player==listener&&
            minecraft.level==world&&minecraft.getConnection()==connection&&(desk==null||!desk.isRemoved()&&desk.equipment()==AudioEquipment.DJ&&
            minecraft.level.hasChunkAt(desk.getBlockPos())&&minecraft.level.getBlockEntity(desk.getBlockPos())==desk&&origin!=null&&origin.stillValid(minecraft.player));
    }
    private String dim(){return minecraft.level.dimension().location().toString();}
    private Button button(int xx,int yy,int ww,Component text,Runnable action){
        return addRenderableWidget(StudioUi.button(text,b->{if(current()){action.run();refresh();}}).bounds(x+xx,y+yy,ww,18).build());
    }
    private void slider(int yy,Component label,int value,int min,int max,IntConsumer change){
        var s=new AbstractSliderButton(x,y+yy,w,18,label,(value-min)/(double)(max-min)){
            int selected(){return min+(int)Math.round(this.value*(max-min));}
            @Override protected void updateMessage(){setMessage(label.copy().append(": "+selected()+(max==100?"%":"")));}
            @Override protected void applyValue(){if(current())change.accept(selected());}
        };
        s.setMessage(label.copy().append(": "+value+(max==100?"%":"")));addRenderableWidget(s);
    }
    @Override protected void init(){fitViewport(332,190);
        if(!current())return;
        w=Math.min(viewWidth()-12,320);x=(viewWidth()-w)/2;y=Math.max(2,(viewHeight()-153)/2);
        if(desk==null){
            enabled=button(0,16,w/2-2,title,()->{model.enabled=!model.enabled;LocalPlaybackGain.changed(model);});
            phones=button(w/2+2,16,w-w/2-2,tr("phones"),()->{model.headphones=!model.headphones;LocalPlaybackGain.changed(model);});
            slider(37,tr("radius"),radius,4,64,i->radius=i);
            add=button(0,58,w,tr("here"),()->{
                var p=minecraft.player.blockPosition();if(model.add(dim(),p.getX(),p.getY(),p.getZ(),radius)){zoneIndex=model.zones(dim()).size()-1;LocalPlaybackGain.changed(model);}
            });
            zone=button(0,79,w,title,()->{var n=model.zones(dim()).size();if(n>0)zoneIndex=(zoneIndex+1)%n;});
            remove=button(0,100,w,tr("remove"),()->{if(model.remove(dim(),zoneIndex))LocalPlaybackGain.changed(model);});
        }else{
            for(int i=0;i<2;i++){
                final int d=i;decks[i]=button(0,16+i*42,w,title,()->cycleDeck(d));
                slider(37+i*42,Component.literal(i==0?"A":"B"),model.level(i),0,100,v->{model.level(d,v);LocalPlaybackGain.changed(model);});
            }
            slider(100,tr("cross"),model.cross(),0,100,v->{model.cross(v);LocalPlaybackGain.changed(model);});
        }
        button(0,122,w,Component.translatable("gui.done"),this::onClose);refresh();
    }
    private void cycleDeck(int d){
        var live=ClientMusic.localMixerDecks();
        var rows=live.values().stream().filter(e->!e.key().equals(model.selected(1-d)))
            .sorted(Comparator.comparing(LocalMixState.Deck::title).thenComparing(e->e.key().source()))
            .map(LocalMixState.Deck::key).toList();
        int i=rows.indexOf(model.selected(d))+1;model.assign(d,i>=rows.size()?null:rows.get(i),live.keySet());
    }
    private void caption(Button b,Component caption){
        b.setMessage(caption);b.setTooltip(Tooltip.create(caption));
    }
    private void refresh(){
        if(!current())return;
        if(desk==null){
            if(enabled==null)return;
            caption(enabled,title.copy().append(": ").append(Component.translatable(model.enabled?"options.on":"options.off")));
            caption(phones,tr("phones").copy().append(": ").append(Component.translatable(model.headphones?"options.on":"options.off")));
            var rows=model.zones(dim());zoneIndex=Math.clamp(zoneIndex,0,Math.max(0,rows.size()-1));
            remove.active=!rows.isEmpty();zone.active=rows.size()>1;
            var p=minecraft.player.blockPosition();
            add.active=rows.size()<LocalMixState.MAX_ZONES&&rows.stream().noneMatch(z->z.x()==p.getX()&&z.y()==p.getY()&&z.z()==p.getZ());
            if(rows.isEmpty())caption(zone,tr("empty"));else{
                var z=rows.get(zoneIndex);caption(zone,Component.literal((zoneIndex+1)+"/"+rows.size()+"   "+z.x()+", "+z.y()+", "+z.z()+"   r="+z.radius()));
            }
        }else{
            if(decks[0]==null)return;
            var live=ClientMusic.localMixerDecks();model.retain(live.keySet());
            for(int i=0;i<2;i++){
                var d=live.get(model.selected(i));var text=Component.literal(i==0?"A: ":"B: ");
                if(d!=null&&!d.title().isBlank())text.append(d.title());else text.append(tr(d==null?"empty":"disc"));
                caption(decks[i],text);decks[i].setTooltip(Tooltip.create(text.copy().append("\n").append(tr("choose"))));
                final int other=1-i;decks[i].active=d!=null||live.keySet().stream().anyMatch(k->!k.equals(model.selected(other)));
            }
        }
    }
    @Override public void tick(){if(!current()){minecraft.setScreen(null);return;}refresh();}
    @Override public boolean isPauseScreen(){return false;}
    @Override protected void renderScaled(GuiGraphics g,int mx,int my,float dt){
        StudioUi.background(g,viewWidth(),viewHeight());g.drawCenteredString(font,title,viewWidth()/2,y+2,StudioUi.INK);
        for(var widget:renderables)widget.render(g,mx,my,dt);
        if(!LocalPlaybackGain.saved())g.drawCenteredString(font,tr("unsaved"),viewWidth()/2,y+143,StudioUi.COPPER);
    }
}
