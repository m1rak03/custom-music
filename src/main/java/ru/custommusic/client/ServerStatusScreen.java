package ru.custommusic.client;

import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;

/** Local read-only board; only scalar simulation metrics from a fresh authorized reply. */
final class ServerStatusScreen extends Screen {
    private static final MediaNetworkMapViewState.Throttle THROTTLE=new MediaNetworkMapViewState.Throttle();
    private final ComputerScreen desktop;
    private final ComputerMenu menu;
    private final ComputerEntity computer;
    private final UUID device;
    private MediaNetworkMapViewState state;
    private MediaNetworkMapViewState.Layout layout;
    private ServerTickReading reading;
    private Component message;
    private Button refresh;
    private boolean queued,closed,lost;
    private long received;

    ServerStatusScreen(ComputerScreen desktop,ComputerMenu menu,ComputerEntity computer){
        super(tr("open"));this.desktop=desktop;this.menu=menu;this.computer=computer;device=computer.id;
    }
    static Component tr(String key){return Component.translatable("serverstatus.custommusic."+key);}
    private static Component map(String key){return Component.translatable("topology.custommusic."+key);}
    private static long now(){return System.nanoTime()/1_000_000L;}
    private MediaNetworkMapViewState.Scope scope(){
        var mc=Minecraft.getInstance();
        return new MediaNetworkMapViewState.Scope(mc.level,mc.getConnection(),mc.player,
            mc.player==null?null:mc.player.containerMenu,mc.screen,computer,menu.pos,device,menu.containerId);
    }
    private boolean current(){
        var mc=Minecraft.getInstance();
        return !closed&&!lost&&state!=null&&state.current(scope())&&mc.screen==desktop&&desktop.isServerStatusActive(this)
            &&mc.level!=null&&mc.player!=null&&mc.level.hasChunkAt(menu.pos)&&computer.getLevel()==mc.level
            &&!computer.isRemoved()&&computer.id.equals(device)&&mc.level.getBlockEntity(menu.pos)==computer&&computer.powered
            &&mc.player.containerMenu==menu&&menu.computer()==computer&&menu.stillValid(mc.player)&&computer.canView(mc.player);
    }
    public static void receive(ServerStatusNetwork.Snapshot value){
        if(Minecraft.getInstance().screen instanceof ComputerScreen c)c.serverStatusReply(value);
    }
    void accept(ServerStatusNetwork.Snapshot value){
        if(!current())return;
        long now=now();var r=value.request();
        if(!state.accept(scope(),r.pos(),r.device(),r.menuId(),r.nonce(),now)){if(state.timedOut(now))timeout();return;}
        reading=value.reading();received=now;message=null;buttons();
    }
    @Override protected void init(){
        boolean first=state==null;if(first)state=new MediaNetworkMapViewState(scope());
        layout=MediaNetworkMapViewState.Layout.fit(width,height,ru.custommusic.ClientUiConfig.scale());int x=layout.x(),w=layout.content(),fy=layout.footerY();
        refresh=addRenderableWidget(StudioUi.button(map("refresh"),b->request()).bounds(x,fy,125,20).build());
        addRenderableWidget(StudioUi.button(Component.translatable("gui.back"),b->onClose()).bounds(x+w-125,fy,125,20).build());
        if(!current())lose();else if(first)request();buttons();
    }
    private void buttons(){if(refresh!=null)refresh.active=current()&&!queued&&!state.waiting();}
    private void request(){
        if(!current()){lose();return;}
        state.invalidate();reading=null;message=map("loading");queued=true;sendQueued();buttons();
    }
    private void sendQueued(){
        if(!queued||!current())return;
        long now=now();if(!THROTTLE.acquire(now))return;
        queued=false;var ticket=state.begin(now);
        try{ServerStatusNetwork.send(new ServerStatusNetwork.Request(menu.pos,device,menu.containerId,ticket.nonce()));}
        catch(RuntimeException unavailable){state.invalidate();message=map("error");}
        buttons();
    }
    private void lose(){
        lost=true;queued=false;reading=null;if(state!=null)state.invalidate();message=map("context_lost");buttons();
    }
    private void timeout(){queued=false;reading=null;state.invalidate();message=map("timeout");buttons();}
    @Override public void tick(){
        if(!current()){lose();return;}
        if(queued){sendQueued();return;}
        long now=now();
        if(state.timedOut(now)){timeout();return;}
        if(reading!=null&&MediaNetworkMapViewState.expired(received,now))request();
    }
    private static Component time(long micros){return micros<0?tr("unknown"):Component.literal(String.format(Locale.ROOT,"%.3f ms",micros/1000.0));}
    private void row(GuiGraphics g,String key,Component value,int y,int width,int x,int color){
        StudioUi.panel(g,x+6,y-5,width-12,30);StudioUi.label(g,font,tr(key),x+13,y+3,width/2-21,StudioUi.MUTED);
        StudioUi.wrapLabel(g,font,value,x+width/2,y,width/2-14,2,color);
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
        // A callback can precede the next client tick. Never draw stale status.
        tick();if(layout==null)return;
        g.fill(0,0,width,height,StudioUi.DARK);
        int x=layout.x(),w=layout.content(),mx=(int)(mouseX/layout.scale()),my=(int)(mouseY/layout.scale());
        g.pose().pushPose();try{g.pose().scale(layout.scale(),layout.scale(),1);StudioUi.background(g,layout.width(),layout.height());
        StudioUi.label(g,font,title,x,10,w,StudioUi.INK);
        StudioUi.wrapLabel(g,font,tr("scope"),x,26,w,3,StudioUi.MUTED);
        StudioUi.panel(g,x,60,w,230);
        var value=reading;
        row(g,"ticks",value==null||value.processedTicks()<0?tr("unknown"):Component.literal(Integer.toString(value.processedTicks())),76,w,x,StudioUi.INK);
        row(g,"average",value==null?tr("unknown"):time(value.averageMicros()),112,w,x,value!=null&&value.overBudget()?StudioUi.RED:StudioUi.INK);
        row(g,"budget",value==null?tr("unknown"):time(value.budgetMicros()),148,w,x,StudioUi.INK);
        row(g,"mode",value==null?tr("unknown"):tr(value.mode().name().toLowerCase(Locale.ROOT)),184,w,x,StudioUi.INK);
        if(value!=null&&value.overBudget())StudioUi.wrapLabel(g,font,tr("over_budget"),x+12,220,w-24,2,StudioUi.AMBER);
        if(message!=null)StudioUi.wrapLabel(g,font,message,x+12,244,w-24,4,StudioUi.MUTED);
        StudioUi.wrapLabel(g,font,tr("limits"),x,300,w,6,StudioUi.MUTED);
        for(var widget:renderables)widget.render(g,mx,my,partial);
        }finally{g.pose().popPose();StudioUi.renderClippedTooltip(g,font,children(),mx,my,mouseX,mouseY,layout.scale());}
    }
    @Override public boolean mouseClicked(double x,double y,int b){if(layout==null)return false;boolean handled=super.mouseClicked(x/layout.scale(),y/layout.scale(),b);if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return handled;}
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public void onClose(){desktop.closeServerStatus(this);}
    @Override public void removed(){closed=true;reading=null;queued=false;if(state!=null)state.invalidate();super.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
