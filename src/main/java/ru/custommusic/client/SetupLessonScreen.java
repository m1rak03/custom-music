package ru.custommusic.client;

import java.nio.file.Path;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.*;

/** Voluntary first-wiring practice. The only network operation is the existing, read-only map query. */
final class SetupLessonScreen extends Screen {
    private final ComputerScreen desktop;
    private final ComputerMenu menu;
    private final ComputerEntity computer;
    private final UUID device;
    private final Map<String,Button> buttons=new LinkedHashMap<>();
    private MediaNetworkMapViewState state;
    private MediaNetworkMapViewState.Layout layout;
    private SetupLesson lesson;
    private Path cursor;
    private MediaNetworkDiagnostics.Input input;
    private Component status;
    private long received;
    private boolean queued,closed,hint;
    SetupLessonScreen(ComputerScreen desktop,ComputerMenu menu,ComputerEntity computer){
        super(tr("title"));this.desktop=desktop;this.menu=menu;this.computer=computer;device=computer.id;
    }
    static Component tr(String key){return Component.translatable("setup.custommusic."+key);}
    private static Component map(String key){return MediaNetworkMapScreen.tr(key);}
    private MediaNetworkMapViewState.Scope scope(){
        var mc=Minecraft.getInstance();return new MediaNetworkMapViewState.Scope(mc.level,mc.getConnection(),mc.player,
                mc.player==null?null:mc.player.containerMenu,mc.screen,computer,menu.pos,device,menu.containerId);
    }
    private boolean current(){
        var mc=Minecraft.getInstance();
        return !closed&&state!=null&&state.current(scope())&&mc.screen==desktop&&desktop.isSetupLessonActive(this)
                &&mc.level!=null&&mc.player!=null&&mc.player.containerMenu==menu&&mc.level.hasChunkAt(menu.pos)
                &&mc.level.getBlockEntity(menu.pos)==computer&&!computer.isRemoved()&&computer.powered
                &&menu.computer()==computer&&computer.id.equals(device)&&menu.stillValid(mc.player)&&computer.canView(mc.player);
    }
    private void clear(){input=null;lesson.clear();hint=false;}
    private boolean live(MediaNetworkDiagnostics.Input source){
        return source!=null&&source==input&&current()&&!queued&&!state.waiting()&&!MediaNetworkMapViewState.expired(received,SharedPlayback.now());
    }
    @Override protected void init(){
        boolean first=state==null;
        if(first){
            state=new MediaNetworkMapViewState(scope());
            var player=Minecraft.getInstance().player;
            if(player==null){closed=true;desktop.closeSetupLesson(this);return;}
            cursor=Minecraft.getInstance().gameDirectory.toPath().resolve("config/custommusic/lessons").resolve(player.getUUID()+".cursor");
            lesson=new SetupLesson(SetupLesson.read(cursor));
        }
        layout=MediaNetworkMapViewState.Layout.fit(width,height,ru.custommusic.ClientUiConfig.scale());
        if(!current()){desktop.closeSetupLesson(this);return;}
        if(first&&lesson.step()!=SetupLesson.FINISHED)request();else rebuild();
    }
    private void request(){
        if(!current()||lesson.step()==SetupLesson.FINISHED)return;
        state.invalidate();clear();status=null;queued=true;rebuild();sendQueued();
    }
    private void sendQueued(){
        long now=SharedPlayback.now();if(!queued||!current()||!MediaNetworkMapScreen.THROTTLE.acquire(now))return;
        queued=false;var ticket=state.begin(now);
        try{MediaNetworkMapNetwork.send(new MediaNetworkMapNetwork.Request(menu.pos,device,menu.containerId,ticket.nonce()));}
        catch(RuntimeException unavailable){state.invalidate();status=map("error");}
        rebuild();
    }
    void accept(MediaNetworkMapNetwork.Snapshot data){
        if(!current()||lesson.step()==SetupLesson.FINISHED)return;
        long now=SharedPlayback.now();
        if(!state.accept(scope(),data.pos(),data.device(),data.menuId(),data.nonce(),now))return;
        clear();
        try{input=MediaDiagnosticsSnapshotAdapter.fromSnapshot(data);lesson.bind(input);received=now;status=null;}
        catch(IllegalArgumentException|NullPointerException invalid){clear();status=map("error");}
        rebuild();
    }
    @Override public void tick(){
        if(closed)return;
        if(!current()){desktop.closeSetupLesson(this);return;}
        if(queued){sendQueued();return;}
        long now=SharedPlayback.now();
        if(state.timedOut(now)){state.invalidate();clear();status=map("timeout");rebuild();}
        else if(input!=null&&MediaNetworkMapViewState.expired(received,now)){clear();status=tr("refresh_hint");rebuild();}
    }
    private void save(){
        hint=false;status=SetupLesson.save(cursor,lesson.step())?null:tr("save_error");
        if(lesson.step()==SetupLesson.FINISHED){queued=false;state.invalidate();clear();}
        rebuild();
    }
    private void choose(MediaNetworkDiagnostics.Input source,int id){
        if(!live(source))return;
        if(lesson.choose(source,id))save();else{status=tr("try_again");rebuild();}
    }
    private void answer(MediaNetworkDiagnostics.Input source,boolean connected){
        if(!live(source))return;
        if(lesson.answer(source,connected))save();else{status=tr("try_again");rebuild();}
    }
    private void navigate(boolean reset){
        if(!current())return;
        if(reset)lesson.restart();else lesson.back();save();
        if(!live(input)&&!state.waiting()&&!queued)request();
    }
    private String label(MediaNetworkDiagnostics.Node n){
        return map("kind."+n.kind().name().toLowerCase(Locale.ROOT)).getString()+" · "+n.x()+", "+n.y()+", "+n.z()+" · "+map("status."+n.status().name().toLowerCase(Locale.ROOT)).getString();
    }
    private void button(String id,Component label,int x,int y,int w,boolean enabled,Runnable press){
        var b=StudioUi.button(label,unused->press.run()).bounds(x,y,w,20).tooltip(Tooltip.create(label)).build();b.active=enabled;
        buttons.put(id,addRenderableWidget(b));
    }
    private void rebuild(){
        if(layout==null||closed)return;
        String focus=null;for(var ent:buttons.entrySet())if(ent.getValue()==getFocused())focus=ent.getKey();
        clearWidgets();buttons.clear();int x=layout.x(),w=layout.content(),f=layout.footerY();int step=lesson.step();
        var source=input;boolean ready=live(source);
        if(step<=2&&ready){
            int i=0;
            for(int idx:lesson.examples(source)){
                boolean marked=hint&&lesson.target(source)==idx;
                var text=Component.literal((marked?"➜ ":"")+label(source.nodes().get(idx)));
                button("row:"+idx,text,x+10,136+27*i++,w-20,true,()->choose(source,idx));
            }
            button("hint",tr("hint"),x,232,130,lesson.target(source)>=0,()->{if(live(source)){hint=!hint;rebuild();}});
        }else if(step==3&&ready&&lesson.target(source)>=0){
            button("connected",tr("reported"),x+8,170,(w-24)/2,true,()->answer(source,true));
            button("notconfirmed",tr("unconfirmed"),x+16+(w-24)/2,170,(w-24)/2,true,()->answer(source,false));
        }
        button("refresh",map("refresh"),x,f-26,126,step<4&&!queued&&!state.waiting(),this::request);
        button("map",map("open"),x+132,f-26,140,ready&&lesson.target(source)>=0,()->{
            if(live(source)&&lesson.target(source)>=0)desktop.inspectSetupExample(this,step);
        });
        button("previous",Component.literal("← "+Component.translatable("gui.back").getString()),x,f,126,step>0,()->navigate(false));
        button("reset",tr("restart"),x+132,f,140,step>0,()->navigate(true));
        button("close",Component.translatable("gui.done"),x+w-126,f,126,true,this::onClose);
        if(focus!=null&&buttons.containsKey(focus)&&buttons.get(focus).active)setFocused(buttons.get(focus));
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        tick();if(closed||layout==null)return;
        g.fill(0,0,width,height,StudioUi.DARK);
        int lx=(int)(mx/layout.scale()),ly=(int)(my/layout.scale());
        g.pose().pushPose();try{g.pose().scale(layout.scale(),layout.scale(),1);StudioUi.background(g,layout.width(),layout.height());
        int x=layout.x(),w=layout.content(),step=lesson.step();
        StudioUi.label(g,font,title,x,8,w,StudioUi.INK);
        StudioUi.wrapLabel(g,font,tr("scope"),x,34,w,3,StudioUi.MUTED);
        StudioUi.panel(g,x,66,w,64);StudioUi.progress(g,x+8,74,w-16,step/4d,StudioUi.GREEN);
        StudioUi.wrapLabel(g,font,Component.literal(step<4?(step+1)+"/4 · ":"✓ ").append(tr("step"+step)),x+8,88,w-16,4,StudioUi.INK);
        boolean ready=live(input);
        if(ready&&hint&&step<3){
            // A visible outline plus a text arrow: the hint is not color-only.
            int row=lesson.examples(input).indexOf(lesson.target(input));
            if(row>=0){
                int top=136+row*27;
                g.fill(x+8,top-2,x+w-8,top+22,StudioUi.COPPER);
            }
        }
        if(ready&&step==3&&lesson.target(input)>=0){
            var n=input.nodes().get(lesson.target(input));StudioUi.wrapLabel(g,font,Component.literal(label(n)),x+8,136,w-16,3,StudioUi.COPPER);
        }
        Component message=status;
        if(message==null&&step<4){
            if(!ready)message=map("loading");
            else if(lesson.target(input)<0)message=tr("assemble");
        }
        if(message!=null)StudioUi.wrapLabel(g,font,message,x,264,w,3,StudioUi.COPPER);
        if(ready&&input.truncated())StudioUi.wrapLabel(g,font,map("partial"),x,294,w,4,StudioUi.MUTED);
        for(var widget:renderables)widget.render(g,lx,ly,partial);
        }finally{g.pose().popPose();StudioUi.renderClippedTooltip(g,font,children(),lx,ly,mx,my,layout.scale());}
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_F5&&current()&&!queued&&!state.waiting()){request();return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean mouseClicked(double x,double y,int b){if(layout==null)return false;boolean handled=super.mouseClicked(x/layout.scale(),y/layout.scale(),b);if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return handled;}
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return layout!=null&&super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return layout!=null&&super.mouseScrolled(x/layout.scale(),y/layout.scale(),dx,dy);}
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){desktop.closeSetupLesson(this);}
    @Override public void removed(){closed=true;queued=false;if(state!=null)state.invalidate();if(lesson!=null)clear();super.removed();}
}
