package ru.custommusic.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.*;
import ru.custommusic.VirtualSwitchNetwork.*;

/** Server-confirmed, staged receiver → source → review → explicit confirm. */
public final class VirtualSwitchScreen extends Screen {
    private static final int ROWS=8;
    private static final MediaNetworkMapViewState.Throttle THROTTLE=new MediaNetworkMapViewState.Throttle();
    private final ComputerScreen desktop;
    private final ComputerMenu menu;
    private final ComputerEntity computer;
    private final UUID device;
    private final VirtualSwitchFlow flow=new VirtualSwitchFlow();
    private MediaNetworkMapViewState session;
    private MediaNetworkMapViewState.Layout layout;
    private Reply reply;
    private Component notice;
    private Operation queued;
    private int queuedHandle,page;private final List<Integer> draftRanks=new ArrayList<>();
    private boolean closed,invalidated;private Mode selectedMode=Mode.PRIMARY;
    VirtualSwitchScreen(ComputerScreen desktop,ComputerMenu menu,ComputerEntity computer){
        super(tr("title"));this.desktop=desktop;this.menu=menu;this.computer=computer;device=computer.id;
    }
    static Component tr(String key,Object...args){return Component.translatable("switch.custommusic."+key,args);}
    public static void receive(Reply reply){if(Minecraft.getInstance().screen instanceof ComputerScreen desktop)desktop.virtualSwitchReply(reply);}
    private MediaNetworkMapViewState.Scope scope(){
        var mc=Minecraft.getInstance();
        return new MediaNetworkMapViewState.Scope(mc.level,mc.getConnection(),mc.player,mc.player==null?null:mc.player.containerMenu,mc.screen,computer,menu.pos,device,menu.containerId);
    }
    private boolean current(){
        var mc=Minecraft.getInstance();
        return !closed&&!invalidated&&session!=null&&session.current(scope())&&mc.screen==desktop&&desktop.isVirtualSwitchActive(this)
            &&mc.level!=null&&mc.player!=null&&mc.level.hasChunkAt(menu.pos)&&!computer.isRemoved()&&computer.getLevel()==mc.level
            &&computer.id.equals(device)&&mc.level.getBlockEntity(menu.pos)==computer&&menu.computer()==computer&&computer.powered
            &&menu.stillValid(mc.player)&&computer.canView(mc.player)&&computer.allowed(mc.player)&&computer.canSettings(mc.player);
    }
    void accept(Reply r){
        if(!current()){lose();return;}
        long now=SharedPlayback.now();
        if(!session.accept(scope(),r.pos(),r.device(),r.menuId(),r.nonce(),now)){if(session.timedOut(now))failed();return;}
        if(!flow.accept(r.mode(),r.stage(),r.token(),now)){failed();return;}
        reply=r;page=0;draftRanks.clear();draftRanks.addAll(r.ranks());
        notice=switch(r.stage()){case REJECTED->tr("rejected");case APPLIED->tr("applied");default->null;};
        rebuild();
    }
    private boolean live(Reply r){
        return current()&&r!=null&&r==reply&&queued==null&&!flow.waiting()&&!flow.expired(SharedPlayback.now())&&r.token()==flow.token();
    }
    private void clear(){reply=null;queued=null;queuedHandle=0;page=0;flow.clear();if(session!=null)session.invalidate();}
    private void failed(){clear();notice=tr("rejected");rebuild();}
    private void lose(){if(invalidated||closed)return;invalidated=true;clear();notice=Component.translatable("topology.custommusic.context_lost");rebuild();}
    private void request(Operation op,int handle,Reply source){
        if(!current()){lose();return;}
        if(queued!=null||!flow.can(op,SharedPlayback.now())||(!op.query()&&!live(source)))return;
        queued=op;queuedHandle=handle;notice=null;rebuild();sendQueued();
    }
    private static Operation query(Mode mode){return switch(mode){case PRIMARY->Operation.QUERY;case BACKUP->Operation.QUERY_BACKUP;case CLEAR_BACKUP->Operation.QUERY_CLEAR_BACKUP;case PRIORITIES->Operation.QUERY_PRIORITIES;};}
    private void refresh(){request(query(selectedMode),0,null);}
    private void chooseMode(Mode mode){
        if(current()&&queued==null&&!flow.waiting()&&flow.can(query(mode),SharedPlayback.now())){selectedMode=mode;refresh();}
    }
    private void sendQueued(){
        if(queued==null||!current())return;long now=SharedPlayback.now();
        if(!THROTTLE.acquire(now))return;
        var op=queued;int handle=queuedHandle;long token=op.query()?0:flow.token();queued=null;queuedHandle=0;
        if(!flow.begin(op,now)){failed();return;}
        reply=null;page=0;var ticket=session.begin(now);
        try{VirtualSwitchNetwork.send(new Request(menu.pos,device,menu.containerId,ticket.nonce(),op,token,handle,op==Operation.PREVIEW_PRIORITIES?List.copyOf(draftRanks):List.of()));}
        catch(RuntimeException e){failed();return;}
        rebuild();
    }
    private Node node(int handle){return reply==null?null:reply.nodes().stream().filter(n->n.handle()==handle).findFirst().orElse(null);}
    private List<Node> listed(){return reply==null?List.of():reply.nodes().stream().filter(n->n.handle()!=reply.receiver()).toList();}
    private Component label(Node node){
        if(node==null)return tr("unknown");
        var kind=Component.translatable("topology.custommusic.kind."+node.kind().name().toLowerCase(Locale.ROOT)).getString();
        var power=Component.translatable("topology.custommusic.status."+(node.powered()?"ready":"off")).getString();
        return Component.literal(kind+"  ("+node.x()+", "+node.y()+", "+node.z()+") · "+power+
            (node.backupActive()?" · "+tr("backup_active").getString():node.backupConfigured()?" · "+tr("backup_set").getString():""));
    }
    @Override protected void init(){
        boolean first=session==null;if(first)session=new MediaNetworkMapViewState(scope());
        layout=MediaNetworkMapViewState.Layout.fit(width,height,ru.custommusic.ClientUiConfig.scale());rebuild();
        if(!current())lose();else if(first)refresh();
    }
    private Button button(Component label,int x,int y,int w,int h,boolean active,Runnable action){
        var b=StudioUi.button(label,ignored->action.run()).bounds(x,y,w,h).build();b.active=active;return addRenderableWidget(b);
    }
    private void rebuild(){
        if(layout==null)return;clearWidgets();
        int x=layout.x(),w=layout.content(),y=layout.footerY(),top=layout.panelsTop();
        Reply source=reply;boolean ready=live(source);boolean idle=current()&&queued==null&&!flow.waiting();
        int modeWidth=(w-12)/4;
        for(var mode:Mode.values()){
            var key=switch(mode){case PRIMARY->"mode_primary";case BACKUP->"mode_backup";case CLEAR_BACKUP->"mode_clear";case PRIORITIES->"priorities";};
            button(selectedMode==mode?Component.literal("● "+tr(key).getString()):tr(key),x+mode.ordinal()*(modeWidth+4),53,modeWidth,20,idle&&selectedMode!=mode,()->chooseMode(mode));
        }
        if(ready&&(source.stage()==Stage.RECEIVER||source.stage()==Stage.SOURCE)){
            List<Node> nodes=listed();int max=MediaNetworkMapViewState.lastPage(nodes.size(),ROWS);
            page=Math.clamp(page,0,max);
            for(int i=0;i<ROWS&&page*ROWS+i<nodes.size();i++){
                Node item=nodes.get(page*ROWS+i);
                if(source.mode()==Mode.PRIORITIES&&source.stage()==Stage.SOURCE){
                    int rank=draftRanks.indexOf(item.handle());int yy=top+42+22*i;
                    var text=Component.literal((rank<0?"+":(rank+1)+".")+" "+label(item).getString());
                    button(text,x+8,yy,w-70,20,rank>=0||draftRanks.size()<PriorityOrder.LIMIT,()->{if(rank>=0)draftRanks.remove(rank);else draftRanks.add(item.handle());rebuild();});
                    button(Component.literal("↑"),x+w-58,yy,24,20,rank>0,()->{Collections.swap(draftRanks,rank,rank-1);rebuild();});
                    button(Component.literal("↓"),x+w-32,yy,24,20,rank>=0&&rank<draftRanks.size()-1,()->{Collections.swap(draftRanks,rank,rank+1);rebuild();});
                }else button(label(item),x+8,top+42+22*i,w-16,20,true,
                    ()->request(source.stage()==Stage.RECEIVER?Operation.RECEIVER:Operation.PREVIEW,item.handle(),source));
            }
            button(Component.literal("←"),x+8,top+224,40,20,page>0,()->{page--;rebuild();});
            button(Component.literal("→"),x+w-48,top+224,40,20,page<max,()->{page++;rebuild();});
        }
        if(ready&&source.mode()==Mode.PRIORITIES&&source.stage()==Stage.SOURCE)button(tr("preview"),x+w-280,y,184,20,true,()->request(Operation.PREVIEW_PRIORITIES,0,source));
        if(ready&&source.stage()==Stage.PREVIEW)button(tr(source.mode()==Mode.CLEAR_BACKUP?"confirm_clear":source.mode()==Mode.BACKUP?"confirm_backup":"confirm"),x+w-280,y,184,20,true,()->request(Operation.CONFIRM,0,source));
        if(ready&&source.mode()==Mode.PRIMARY&&source.stage()==Stage.PREVIEW&&source.selected()==source.previous()&&node(source.receiver()).kind()==Kind.SPEAKER)
            button(tr("announce"),x+130,y,Math.min(160,w-416),20,true,()->request(Operation.ANNOUNCE,0,source));
        if(AnnouncementDuckingClient.activeFor(menu))button(tr("stop_announcement"),x,layout.footerY()-36,180,20,true,()->{
            var mc=Minecraft.getInstance();if(mc.gameMode!=null&&current())mc.gameMode.handleInventoryButtonClick(menu.containerId,AnnouncementDuckingNetwork.STOP_BUTTON);
        });
        button(tr("restart"),x,y,120,20,idle,this::refresh);
        button(Component.translatable("gui.back"),x+w-90,y,90,20,true,this::onClose);
    }
    @Override public void tick(){
        if(!current()){lose();return;}
        if(flow.expired(SharedPlayback.now())||session.timedOut(SharedPlayback.now())){failed();return;}
        if(queued!=null)sendQueued();
    }
    private void card(GuiGraphics g,Component heading,Component value,int x,int y,int w,int border){
        StudioUi.panel(g,x,y,w,53);g.fill(x+1,y+1,x+4,y+52,border);
        StudioUi.label(g,font,heading,x+10,y+8,w-20,StudioUi.MUTED);
        StudioUi.wrapLabel(g,font,value,x+10,y+24,w-20,3,StudioUi.INK);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        tick();if(layout==null)return;g.fill(0,0,width,height,StudioUi.DARK);int px=mx,py=my;
        mx=(int)(mx/layout.scale());my=(int)(my/layout.scale());g.pose().pushPose();try{g.pose().scale(layout.scale(),layout.scale(),1);StudioUi.background(g,layout.width(),layout.height());
        int x=layout.x(),w=layout.content(),top=layout.panelsTop();
        StudioUi.label(g,font,title,x,10,w,StudioUi.INK);
        StudioUi.wrapLabel(g,font,tr(selectedMode==Mode.PRIORITIES?"priority_scope":selectedMode==Mode.BACKUP?"backup_scope":selectedMode==Mode.CLEAR_BACKUP?"clear_scope":"scope"),x,27,w,2,StudioUi.MUTED);
        StudioUi.panel(g,x,top,w,layout.footerY()-top-10);
        if(live(reply)){
            switch(reply.stage()){
                case RECEIVER,SOURCE->{
                    StudioUi.label(g,font,tr(reply.stage()==Stage.RECEIVER?"receiver_prompt":"source_prompt"),x+8,top+9,w-16,StudioUi.INK);
                    if(reply.stage()==Stage.SOURCE)StudioUi.label(g,font,label(node(reply.receiver())),x+8,top+23,w-16,StudioUi.MUTED);
                    if(listed().isEmpty())StudioUi.wrapLabel(g,font,tr("empty"),x+12,top+40,w-24,4,StudioUi.MUTED);
                    var pageText=Component.translatable("groups.custommusic.page",page+1,MediaNetworkMapViewState.lastPage(listed().size(),ROWS)+1);
                    StudioUi.centeredLabel(g,font,pageText,x+w/2,top+231,w-108,StudioUi.MUTED);
                }
                case PREVIEW->{
                    StudioUi.label(g,font,tr("preview"),x+8,top+9,w-16,StudioUi.INK);
                    card(g,tr("receiver"),label(node(reply.receiver())),x+8,top+26,w-16,StudioUi.COPPER);
                    if(reply.mode()==Mode.PRIORITIES){
                        if(reply.ranks().isEmpty())StudioUi.label(g,font,tr("empty"),x+14,top+92,w-28,StudioUi.MUTED);
                        for(int i=0;i<reply.ranks().size();i++)StudioUi.label(g,font,Component.literal((i+1)+". ").append(label(node(reply.ranks().get(i)))),x+14,top+92+i*26,w-28,StudioUi.INK);
                        break;
                    }
                    card(g,tr(reply.mode()==Mode.PRIMARY?"previous":"previous_backup"),label(node(reply.previous())),x+8,top+87,w-16,StudioUi.MUTED);
                    card(g,tr(reply.mode()==Mode.PRIMARY?"proposed":"proposed_backup"),reply.mode()==Mode.CLEAR_BACKUP?tr("no_backup"):label(node(reply.selected())),x+8,top+148,w-16,StudioUi.GREEN);
                }
                default->{}
            }
        }
        Component status=notice;if(status==null&&(queued!=null||flow.waiting()))status=tr("loading");
        if(status!=null)StudioUi.wrapLabel(g,font,status,x+12,top+24,w-24,3,notice==null?StudioUi.MUTED:StudioUi.INK);
        for(var widget:renderables)widget.render(g,mx,my,partial);
        }finally{g.pose().popPose();StudioUi.renderClippedTooltip(g,font,children(),mx,my,px,py,layout.scale());}
    }
    @Override public boolean mouseClicked(double x,double y,int b){if(layout==null)return false;boolean handled=super.mouseClicked(x/layout.scale(),y/layout.scale(),b);if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return handled;}
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        if(live(reply)&&(reply.stage()==Stage.RECEIVER||reply.stage()==Stage.SOURCE)&&dy!=0){page=Math.clamp(page-(int)Math.signum(dy),0,MediaNetworkMapViewState.lastPage(listed().size(),ROWS));rebuild();return true;}
        return super.mouseScrolled(x/layout.scale(),y/layout.scale(),dx,dy);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_F5){refresh();return true;}
        return super.keyPressed(key,scan,mods);
    }
    @Override public void onClose(){desktop.closeVirtualSwitch(this);}
    @Override public void removed(){closed=true;clear();super.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
