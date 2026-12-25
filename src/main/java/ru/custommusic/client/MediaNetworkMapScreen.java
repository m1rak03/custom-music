package ru.custommusic.client;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.*;
import java.util.*;

/** Read-only snapshot of the current authorized, loaded wired media component. */
public final class MediaNetworkMapScreen extends Screen {
    private enum Filter { ALL,DEVICES,PROBLEMS,CABLES }
    static final MediaNetworkMapViewState.Throttle THROTTLE=new MediaNetworkMapViewState.Throttle();
    private final ComputerScreen desktop;
    private final ComputerMenu menu;
    private final ComputerEntity computer;
    private final UUID device;
    private MediaNetworkMapViewState state;
    private MediaNetworkMapViewState.Layout layout;
    private MediaNetworkMapNetwork.Snapshot snapshot;
    private List<MediaNetworkMapLayout.Pixel> points=List.of();
    private List<Integer> matches=List.of(),neighbors=List.of();
    private Set<Integer> highlighted=Set.of();
    private MediaNetworkMapViewState.NodeKey selectedKey;
    private int selected=-1,page,neighborPage;
    // Only the practice step crosses the screen transition, never an old node identity/position.
    private final LessonJump lessonJump=new LessonJump();
    static final class LessonJump {
        private int step=-1;
        void arm(int next){if(next>=0&&next<SetupLesson.FINISHED)step=next;}
        void clear(){step=-1;}
        int consume(MediaNetworkMapNetwork.Snapshot value){
            if(step<0)return -1;
            var example=new SetupLesson(step);clear();
            final MediaNetworkDiagnostics.Input input;
            // The map payload's shape permits more origin status values than the
            // diagnostics model. Reject only invalid adapter data, and consume
            // the jump before validating so a later snapshot cannot inherit it.
            try{input=MediaDiagnosticsSnapshotAdapter.fromSnapshot(value);}
            catch(IllegalArgumentException|NullPointerException invalid){return -1;}
            example.bind(input);return example.target(input);
        }
    }
    void followLessonStep(int step){if(state==null)lessonJump.arm(step);}
    private long received;
    private boolean queued,closed,contextLost,diagnosing,diagnosticsFailed,explicitSelection;
    private final VisibleConnectionMonitor monitor=new VisibleConnectionMonitor();
    private VisibleConnectionMonitor.Reading observed;
    private int alertFlags;
    private boolean showingLoad;
    private long alertAt;
    private final MediaDiagnosticsWizardState wizard=new MediaDiagnosticsWizardState();
    private Component status;
    private Filter filter=Filter.ALL;
    private EditBox search;
    private String query="";
    private final Map<String,AbstractWidget> controls=new HashMap<>();

    MediaNetworkMapScreen(ComputerScreen desktop,ComputerMenu menu,ComputerEntity computer){
        super(tr("title"));this.desktop=desktop;this.menu=menu;this.computer=computer;this.device=computer.id;
    }
    private static Component load(String key,Object... args){return Component.translatable("load.custommusic."+key,args);}
    static Component tr(String key,Object... args){return Component.translatable("topology.custommusic."+key,args);}
    private static Component diag(String key,Object...args){return Component.translatable("diagnostics.custommusic."+key,args);}
    private MediaNetworkMapViewState.Scope scope(){
        var mc=Minecraft.getInstance();
        return new MediaNetworkMapViewState.Scope(mc.level,mc.getConnection(),mc.player,
            mc.player==null?null:mc.player.containerMenu,mc.screen,computer,menu.pos,device,menu.containerId);
    }
    private boolean current(){
        var mc=Minecraft.getInstance();
        return !closed&&!contextLost&&state!=null&&state.current(scope())&&mc.screen==desktop&&desktop.isNetworkMapActive(this)
            &&mc.level!=null&&mc.player!=null&&mc.level.hasChunkAt(menu.pos)&&computer.getLevel()==mc.level
            &&!computer.isRemoved()&&computer.id.equals(device)&&mc.level.getBlockEntity(menu.pos)==computer
            &&mc.player.containerMenu==menu&&menu.computer()==computer&&menu.stillValid(mc.player)&&computer.canView(mc.player);
    }
    public static void receive(MediaNetworkMapNetwork.Snapshot value){
        if(Minecraft.getInstance().screen instanceof ComputerScreen computer)computer.networkMapReply(value);
    }
    void accept(MediaNetworkMapNetwork.Snapshot value){
        if(!current())return;
        long now=SharedPlayback.now();
        if(!state.accept(scope(),value.pos(),value.device(),value.menuId(),value.nonce(),now)){
            // A packet callback may run before the next client tick. Its
            // deadline still applies; never renew an expired snapshot.
            if(state.timedOut(now))timeout();
            return;
        }
        var keys=value.nodes().stream().map(MediaNetworkMapScreen::key).toList();
        var links=value.edges().stream().map(e->new MediaNetworkMapViewState.Link(e.from(),e.to())).toList();
        if(value.nodes().stream().anyMatch(n->n.status()==null||n.kind()==null)||!MediaNetworkMapViewState.validTopology(keys,links)){
            lessonJump.clear();forgetLoad();clearSnapshot();status=tr("error");rebuild();return;
        }
        snapshot=value;received=SharedPlayback.now();status=null;observeLoad();project();refreshDiagnostics();rebuild();
        int index=lessonJump.consume(value);
        if(index>=0)select(value,index,true); // select and highlight only on this fresh, validated map
    }
    private static boolean alertsEnabled(){return MediaLimitsConfig.SPEC.isLoaded()&&MediaLimitsConfig.CONNECTION_ALERTS.get();}
    private void observeLoad(){
        var cfg=ru.custommusic.network.AudioNetworkConfig.SPEC;
        int cables=cfg.isLoaded()?ru.custommusic.network.AudioNetworkConfig.CABLES.get():0;
        int devices=cfg.isLoaded()?ru.custommusic.network.AudioNetworkConfig.DEVICES.get():0;
        observed=VisibleConnectionAdapter.read(snapshot,cables,devices);
        if(observed==null){forgetLoad();return;}
        int next=monitor.observe(observed,received,alertsEnabled());
        if(next!=0){
            alertFlags=next;alertAt=received;
            var player=Minecraft.getInstance().player;
            if(player!=null)player.displayClientMessage(alertText(),true);
        }
    }
    private Component alertText(){
        var message=Component.empty();
        for(int i=0;i<4;i++)if((alertFlags&(1<<i))!=0){
            if(!message.getSiblings().isEmpty())message.append(" · ");
            message.append(load(switch(i){case 0->"over";case 1->"recovered";case 2->"lost";default->"restored";}));
        }
        return message;
    }
    private void forgetLoad(){monitor.reset();observed=null;alertFlags=0;}
    private void mute(){
        if(!current()||!MediaLimitsConfig.SPEC.isLoaded())return;
        boolean prior=alertsEnabled();
        try{MediaLimitsConfig.CONNECTION_ALERTS.set(!prior);MediaLimitsConfig.SPEC.save();alertFlags=0;status=null;}
        catch(RuntimeException unavailable){
            if(MediaLimitsConfig.SPEC.isLoaded())try{MediaLimitsConfig.CONNECTION_ALERTS.set(prior);}catch(RuntimeException ignored){}
            status=tr("error");
        }
        rebuild();
    }
    private void toggleLoad(){if(current()){showingLoad=!showingLoad;diagnosing=false;rebuild();}}
    private static MediaNetworkMapViewState.NodeKey key(MediaNetworkMapNetwork.Node n){
        return new MediaNetworkMapViewState.NodeKey(n.x(),n.y(),n.z(),n.kind()==null?null:n.kind().name());
    }
    private void clearSnapshot(){
        snapshot=null;observed=null;points=List.of();matches=List.of();highlighted=Set.of();neighbors=List.of();selected=-1;
        wizard.clear();diagnosticsFailed=false;
    }
    private void refreshDiagnostics(){
        wizard.clear();diagnosticsFailed=false;
        if(!usable(snapshot))return;
        try{wizard.bind(snapshot,MediaDiagnosticsSnapshotAdapter.fromSnapshot(snapshot));}
        catch(IllegalArgumentException|NullPointerException invalid){wizard.clear();diagnosticsFailed=true;}
    }
    private MediaNetworkDiagnostics.Report diagnosticReport(){
        if(!usable(snapshot)){wizard.clear();diagnosticsFailed=false;return null;}
        return wizard.report(snapshot);
    }
    private void toggleDiagnostics(){
        if(!current())return;
        showingLoad=false;diagnosing=!diagnosing;
        if(diagnosing&&diagnosticReport()!=null)wizard.prefer(snapshot,explicitSelection?selected:-1);
        rebuild();
    }
    private void changeGoal(MediaNetworkDiagnostics.Goal goal){
        if(!diagnosing||!current())return;
        var source=diagnosticReport()==null?null:snapshot;
        wizard.chooseGoal(goal,source,explicitSelection?selected:-1);rebuild();
    }
    private void copyDiagnosticReport(MediaNetworkMapNetwork.Snapshot source){
        if(!diagnosing||!usable(source)||diagnosticReport()==null)return;
        var control=controls.get("copy_diagnostics");
        if(control==null)return;
        try{
            if(wizard.copyReport(source,minecraft.keyboardHandler::setClipboard))control.setMessage(diag("copied"));
        }catch(RuntimeException unavailable){control.setMessage(diag("copy_failed"));}
    }
    private void moveCheck(MediaNetworkMapNetwork.Snapshot source,int delta){
        if(!diagnosing)return;
        if(diagnosticReport()==null){rebuild();return;}
        if(usable(source)&&wizard.move(source,delta))rebuild();
    }
    private void inspectFinding(MediaNetworkMapNetwork.Snapshot source,MediaNetworkDiagnostics.Finding finding){
        if(!diagnosing)return;
        if(diagnosticReport()==null){rebuild();return;}
        if(!usable(source)||finding==null||wizard.current(source)!=finding
                ||finding.nodeIndex()<0||finding.nodeIndex()>=source.nodes().size())return;
        diagnosing=false;select(source,finding.nodeIndex(),true);
    }
    private void loseContext(){
        if(contextLost)return;
        contextLost=true;lessonJump.clear();forgetLoad();if(state!=null)state.invalidate();queued=false;clearSnapshot();selectedKey=null;explicitSelection=false;
        status=tr("context_lost");query="";if(search!=null)search.setValue("");rebuild();
    }
    private void timeout(){
        state.invalidate();lessonJump.clear();forgetLoad();clearSnapshot();status=tr("timeout");rebuild();
    }
    private void request(){
        if(!current()){loseContext();return;}
        state.invalidate();clearSnapshot();status=null;queued=true;rebuild();sendQueued();
    }
    private void sendQueued(){
        if(!queued||!current())return;
        long now=SharedPlayback.now();
        if(!THROTTLE.acquire(now))return;
        queued=false;var ticket=state.begin(now);
        try{
            MediaNetworkMapNetwork.send(new MediaNetworkMapNetwork.Request(menu.pos,device,menu.containerId,ticket.nonce()));
        }catch(RuntimeException unavailable){
            state.invalidate();lessonJump.clear();status=tr("error");
        }
        rebuild();
    }
    private static Component kind(MediaNetworkMapNetwork.Node node){return tr("kind."+node.kind().name().toLowerCase(Locale.ROOT));}
    private static Component route(MediaNetworkMapNetwork.Node node){return tr("status."+node.status().name().toLowerCase(Locale.ROOT));}
    private static boolean cable(MediaNetworkMapNetwork.Node node){return node.kind()==MediaNetworkMapNetwork.Kind.CABLE;}
    private static boolean problem(MediaNetworkMapNetwork.Node node){
        return node.status()!=MediaNetworkMapNetwork.Status.READY&&node.status()!=MediaNetworkMapNetwork.Status.CONNECTED;
    }
    private static String coords(MediaNetworkMapNetwork.Node node){return node.x()+", "+node.y()+", "+node.z();}
    private String label(int index){
        var node=snapshot.nodes().get(index);
        return (index==0?tr("origin").getString()+" · ":"")+kind(node).getString()+" · "+route(node).getString()+" · "+coords(node);
    }
    private boolean included(MediaNetworkMapNetwork.Node n){
        boolean allowed=switch(filter){case ALL->true;case DEVICES->!cable(n);case PROBLEMS->problem(n);case CABLES->cable(n);};
        if(!allowed)return false;
        String needle=query.strip().toLowerCase(Locale.ROOT);
        String haystack=(kind(n).getString()+" "+route(n).getString()+" "+coords(n)+" "+n.x()+" "+n.y()+" "+n.z()).toLowerCase(Locale.ROOT);
        return needle.isEmpty()||haystack.contains(needle);
    }
    private void project(){
        if(snapshot==null||layout==null){points=List.of();return;}
        points=MediaNetworkMapLayout.project(snapshot.nodes().stream().map(n->new MediaNetworkMapLayout.Position(n.x(),n.y(),n.z())).toList(),
            layout.x()+6,layout.panelsTop()+20,layout.graphWidth()-12,layout.panelsBottom()-layout.panelsTop()-36);
    }
    private void updateSelection(){
        if(snapshot==null){matches=List.of();highlighted=Set.of();neighbors=List.of();selected=-1;return;}
        var rows=new ArrayList<Integer>();int keep=-1;
        for(int i=0;i<snapshot.nodes().size();i++){
            var node=snapshot.nodes().get(i);
            if(included(node)){rows.add(i);if(key(node).equals(selectedKey))keep=i;}
        }
        matches=List.copyOf(rows);highlighted=Set.copyOf(rows);
        int nextSelected=keep>=0?keep:rows.isEmpty()?-1:rows.getFirst();
        if(keep<0)explicitSelection=false;
        if(nextSelected!=selected)neighborPage=0;
        selected=nextSelected;
        if(selected>=0)selectedKey=key(snapshot.nodes().get(selected));
        page=Math.clamp(page,0,MediaNetworkMapViewState.lastPage(matches.size(),MediaNetworkMapViewState.PAGE_SIZE));
        var linked=new TreeSet<Integer>();
        if(selected>=0)for(var e:snapshot.edges()){if(e.from()==selected)linked.add(e.to());else if(e.to()==selected)linked.add(e.from());}
        neighbors=List.copyOf(linked);neighborPage=Math.clamp(neighborPage,0,MediaNetworkMapViewState.lastPage(neighbors.size(),3));
    }
    private boolean usable(MediaNetworkMapNetwork.Snapshot source){
        return current()&&source!=null&&snapshot==source&&!queued&&!state.waiting()&&!MediaNetworkMapViewState.expired(received,SharedPlayback.now());
    }
    private void select(MediaNetworkMapNetwork.Snapshot source,int index,boolean followLink){
        if(!usable(source)||index<0||index>=source.nodes().size())return;
        if(!highlighted.contains(index)){
            if(!followLink)return;
            // Following a visible reported connection reveals that node in the list.
            filter=Filter.ALL;query="";search.setValue("");
        }
        selectedKey=key(source.nodes().get(index));selected=index;neighborPage=0;explicitSelection=true;
        updateSelection();
        int at=matches.indexOf(index);if(at>=0)page=at/MediaNetworkMapViewState.PAGE_SIZE;
        rebuild();
    }
    private void filter(Filter value){filter=value;page=0;neighborPage=0;rebuild();}
    private void search(String value){query=value;page=0;neighborPage=0;rebuild();}
    private String focusKey(){
        var focused=getFocused();for(var item:controls.entrySet())if(item.getValue()==focused)return item.getKey();
        return null;
    }
    @Override protected void init(){
        String focus=focusKey();int cursor=search==null?query.length():search.getCursorPosition();
        boolean first=state==null;if(first)state=new MediaNetworkMapViewState(scope());
        layout=MediaNetworkMapViewState.Layout.fit(width,height,ru.custommusic.ClientUiConfig.scale());
        search=new EditBox(font,layout.x(),56,layout.content(),20,tr("search"));
        search.setMaxLength(80);search.setValue(query);search.setHint(tr("search"));search.setCursorPosition(Math.min(cursor,query.length()));search.setResponder(this::search);
        project();rebuild(focus);
        if(!current())loseContext();else if(first)request();
    }
    private <T extends AbstractWidget>T widget(String key,T value){controls.put(key,value);return addRenderableWidget(value);}
    private Button button(String key,Component label,Component tip,int x,int y,int width,int height,boolean active,Runnable action){
        var builder=StudioUi.button(label,b->action.run()).bounds(x,y,width,height);
        if(tip!=null)builder.tooltip(Tooltip.create(tip));
        Button b=widget(key,builder.build());b.active=active;return b;
    }
    private void rebuild(){rebuild(focusKey());}
    private void rebuild(String focus){
        if(layout==null||search==null)return;
        clearWidgets();controls.clear();updateSelection();
        if(!usable(snapshot)){wizard.clear();diagnosticsFailed=false;}
        boolean live=current(),ready=live&&snapshot!=null;
        int x=layout.x(),w=layout.content(),bw=(w-12)/4;
        if(showingLoad){
            button("mute",load(alertsEnabled()?"alerts_on":"alerts_off"),null,x+w-160,4,160,20,live&&MediaLimitsConfig.SPEC.isLoaded(),this::mute);
            int fy=layout.footerY();
            button("refresh",tr("refresh"),null,x,fy,90,20,live&&!queued&&!state.waiting(),this::request);
            button("back",Component.translatable("gui.back"),null,x+w-90,fy,90,20,true,this::onClose);
            var f=controls.get(focus==null?"mute":focus);if(f!=null&&f.active)setFocused(f);return;
        }
        button("diagnosis",diag(diagnosing?"map":"open"),null,x+w-112,4,112,20,live,this::toggleDiagnostics);
        if(diagnosing){rebuildWizard(live,focus);return;}
        button("load",load("title"),load("scope"),x+w-308,4,76,20,live,this::toggleLoad);
        button("groups",NamedOutputGroupScreen.tr("open"),NamedOutputGroupScreen.tr("scope"),x+w-228,4,112,20,live&&computer.powered&&computer.allowed(Minecraft.getInstance().player),()->{if(current()&&computer.powered)desktop.openOutputGroups(this);});
        for(var option:Filter.values()){
            String k=switch(option){case ALL->"all";case DEVICES->"filter_devices";case PROBLEMS->"problems";case CABLES->"filter_cables";};
            Component text=tr(k),label=filter==option?Component.literal("● "+text.getString()):text;
            button("filter:"+option,label,text,x+option.ordinal()*(bw+4),32,bw,20,live&&filter!=option,()->filter(option));
        }
        search.setEditable(live);search.active=live;widget("search",search);
        var source=snapshot;
        if(ready){
            for(int n=0;n<MediaNetworkMapViewState.PAGE_SIZE&&page*MediaNetworkMapViewState.PAGE_SIZE+n<matches.size();n++){
                int index=matches.get(page*MediaNetworkMapViewState.PAGE_SIZE+n);
                String label=(index==selected?"● ":"")+label(index);
                button("node:"+key(snapshot.nodes().get(index)),Component.literal(label),Component.literal(label(index)),
                    layout.listX()+5,layout.rowY(n),layout.listWidth()-10,18,true,()->select(source,index,false));
            }
        }
        int py=layout.paginationY(),lx=layout.listX(),lw=layout.listWidth();
        button("prev",Component.literal("←"),null,lx+5,py,34,18,ready&&page>0,()->{page--;rebuild();});
        button("next",Component.literal("→"),null,lx+lw-39,py,34,18,ready&&page<MediaNetworkMapViewState.lastPage(matches.size(),MediaNetworkMapViewState.PAGE_SIZE),()->{page++;rebuild();});
        if(ready&&selected>=0&&!neighbors.isEmpty()){
            int y=layout.detailsY()+51,nw=(w-80)/3;
            button("prev_neighbor",Component.literal("←"),null,x+4,y,32,18,neighborPage>0,()->{neighborPage--;rebuild();});
            for(int n=0;n<3&&neighborPage*3+n<neighbors.size();n++){
                int id=neighbors.get(neighborPage*3+n);
                Component text=Component.literal(kind(source.nodes().get(id)).getString()+" · "+coords(source.nodes().get(id)));
                button("neighbor:"+key(source.nodes().get(id)),text,Component.literal(label(id)),x+39+n*(nw+1),y,nw,18,true,()->select(source,id,true));
            }
            button("next_neighbor",Component.literal("→"),null,x+w-36,y,32,18,neighborPage<MediaNetworkMapViewState.lastPage(neighbors.size(),3),()->{neighborPage++;rebuild();});
        }
        int fy=layout.footerY();
        button("refresh",tr("refresh"),null,x,fy,90,20,live&&!queued&&!state.waiting(),this::request);
        button("switch_routes",VirtualSwitchScreen.tr("open"),VirtualSwitchScreen.tr("scope"),x+w-206,fy,112,20,live&&computer.powered&&computer.allowed(Minecraft.getInstance().player)&&computer.canSettings(Minecraft.getInstance().player),()->{if(current()&&computer.powered)desktop.openVirtualSwitch(this);});
        button("back",Component.translatable("gui.back"),null,x+w-90,fy,90,20,true,this::onClose);
        var nextFocus=focus==null?null:controls.get(focus);
        if(nextFocus!=null&&nextFocus.active)setFocused(nextFocus);
        else if(focus!=null&&live)setFocused(search);
    }
    private void rebuildWizard(boolean live,String focus){
        int x=layout.x(),w=layout.content(),goalWidth=(w-8)/3;
        for(var goal:MediaNetworkDiagnostics.Goal.values()){
            String key="goal."+goal.name().toLowerCase(Locale.ROOT);
            Component text=diag(key),label=wizard.goal()==goal?Component.literal("● "+text.getString()):text;
            button("goal:"+goal,label,text,x+goal.ordinal()*(goalWidth+4),32,goalWidth,20,live&&wizard.goal()!=goal,()->changeGoal(goal));
        }
        var report=diagnosticReport();var source=report==null?null:snapshot;var finding=wizard.current(source);
        int nav=MediaDiagnosticsWizardState.Layout.fit(layout).navY();
        button("check_prev",diag("previous"),null,x,nav,132,20,report!=null&&wizard.step()>0,()->moveCheck(source,-1));
        button("inspect",diag("inspect"),null,x+(w-168)/2,nav,168,20,finding!=null&&finding.nodeIndex()>=0&&finding.nodeIndex()<source.nodes().size(),()->inspectFinding(source,finding));
        button("check_next",diag("next"),null,x+w-132,nav,132,20,report!=null&&wizard.step()+1<report.findings().size(),()->moveCheck(source,1));
        int fy=layout.footerY();
        button("refresh",tr("refresh"),null,x,fy,90,20,live&&!queued&&!state.waiting(),this::request);
        button("copy_diagnostics",diag("copy_report"),diag("copy_scope"),x+96,fy,w-214,20,report!=null,()->copyDiagnosticReport(source));
        button("back",live?diag("map"):Component.translatable("gui.back"),null,x+w-112,fy,112,20,true,this::onClose);
        var nextFocus=focus==null?null:controls.get(focus);
        if(nextFocus!=null&&nextFocus.active)setFocused(nextFocus);
        else if(focus!=null&&live)setFocused(controls.get("diagnosis"));
    }
    @Override public void tick(){
        if(!current()){loseContext();return;}
        var switchRoutes=controls.get("switch_routes");if(switchRoutes!=null)switchRoutes.active=current()&&computer.powered&&computer.allowed(Minecraft.getInstance().player)&&computer.canSettings(Minecraft.getInstance().player);
        var groups=controls.get("groups");if(groups!=null)groups.active=computer.powered&&computer.allowed(Minecraft.getInstance().player);
        long now=SharedPlayback.now();
        if(queued){sendQueued();return;}
        if(state.timedOut(now)){timeout();return;}
        if(snapshot!=null&&MediaNetworkMapViewState.expired(received,now)){
            // Hide old ACL metadata rather than leaving stale device details visible.
            request();
        }
    }
    private static int color(MediaNetworkMapNetwork.Node n){
        return switch(n.status()){
            case READY,CONNECTED->cable(n)?StudioUi.MUTED:StudioUi.GREEN;
            case OFF->StudioUi.MUTED;
            case NO_SOURCE,SELECT_SOURCE,PENDING->StudioUi.COPPER;
            case PERMISSION,TOO_LARGE->StudioUi.RED;
        };
    }
    private void text(GuiGraphics g,Component value,int x,int y,int width,int color){
        StudioUi.label(g,font,value,x,y,width,color);
    }
    private static void line(GuiGraphics g,MediaNetworkMapLayout.Pixel from,MediaNetworkMapLayout.Pixel to,int color){
        int dx=to.x()-from.x(),dy=to.y()-from.y(),length=(int)Math.ceil(Math.hypot(dx,dy));
        if(length<=0)return;
        g.pose().pushPose();g.pose().translate(from.x(),from.y(),0);g.pose().mulPose(Axis.ZP.rotationDegrees((float)Math.toDegrees(Math.atan2(dy,dx))));
        g.fill(0,0,length,1,color);g.pose().popPose();
    }
    private void drawGraph(GuiGraphics g){
        if(snapshot==null||points.size()!=snapshot.nodes().size())return;
        for(var edge:snapshot.edges()){
            boolean chosen=edge.from()==selected||edge.to()==selected;
            boolean visible=highlighted.contains(edge.from())&&highlighted.contains(edge.to());
            line(g,points.get(edge.from()),points.get(edge.to()),chosen?StudioUi.COPPER:visible?StudioUi.MUTED:StudioUi.OUTLINE);
        }
        for(int i=0;i<points.size();i++){
            var p=points.get(i);var n=snapshot.nodes().get(i);int r=cable(n)?2:4;
            if(i==selected)continue; // Selected marker drawn last even when projected coordinates overlap.
            if(i==0)g.fill(p.x()-r-2,p.y()-r-2,p.x()+r+3,p.y()+r+3,StudioUi.COPPER);
            g.fill(p.x()-r,p.y()-r,p.x()+r+1,p.y()+r+1,highlighted.contains(i)?color(n):StudioUi.OUTLINE);
        }
        if(selected>=0){
            var p=points.get(selected);g.fill(p.x()-7,p.y()-7,p.x()+8,p.y()+8,StudioUi.COPPER);
            g.fill(p.x()-4,p.y()-4,p.x()+5,p.y()+5,color(snapshot.nodes().get(selected)));
        }
    }
    @Override public void render(GuiGraphics g,int mouseX,int mouseY,float partial){
        if(!current())loseContext();
        else if(state.timedOut(SharedPlayback.now()))timeout();
        else if(snapshot!=null&&MediaNetworkMapViewState.expired(received,SharedPlayback.now()))request();
        var switchRoutes=controls.get("switch_routes");if(switchRoutes!=null)switchRoutes.active=current()&&computer.powered&&computer.allowed(Minecraft.getInstance().player)&&computer.canSettings(Minecraft.getInstance().player);
        var groups=controls.get("groups");if(groups!=null)groups.active=current()&&computer.powered&&computer.allowed(Minecraft.getInstance().player);
        if(layout==null)return;
        g.fill(0,0,width,height,StudioUi.DARK);
        int mx=(int)(mouseX/layout.scale()),my=(int)(mouseY/layout.scale()),x=layout.x(),w=layout.content();
        g.pose().pushPose();try{g.pose().scale(layout.scale(),layout.scale(),1);StudioUi.background(g,layout.width(),layout.height());
        if(showingLoad){
            drawLoad(g,mx,my,partial);return;
        }
        text(g,diagnosing?diag("title"):title,x,7,w-(diagnosing?120:316),StudioUi.INK);
        boolean recent=alertFlags!=0&&alertsEnabled()&&SharedPlayback.now()-alertAt<12_000;
        text(g,recent?alertText():diagnosing?diag("scope"):tr("readonly"),x,18,w-(diagnosing?120:316),recent?StudioUi.COPPER:StudioUi.MUTED);
        if(diagnosing){drawWizard(g,mx,my,partial);return;}
        int top=layout.panelsTop(),bottom=layout.panelsBottom();
        StudioUi.panel(g,x,top,layout.graphWidth(),bottom-top);StudioUi.panel(g,layout.listX(),top,layout.listWidth(),bottom-top);
        text(g,tr("graph"),x+5,top+6,layout.graphWidth()-10,StudioUi.INK);
        text(g,tr("devices"),layout.listX()+5,top+6,layout.listWidth()-10,StudioUi.INK);
        drawGraph(g);
        text(g,tr("legend"),x+5,bottom-11,layout.graphWidth()-10,StudioUi.MUTED);
        Component message=status;
        if(message==null&&snapshot==null&&(queued||state.waiting()))message=tr("loading");
        if(message==null&&snapshot!=null&&snapshot.nodes().isEmpty())message=tr("empty");
        if(message!=null)StudioUi.wrapLabel(g,font,message,x+8,top+28,layout.graphWidth()-16,4,status==null?StudioUi.MUTED:StudioUi.RED);
        if(snapshot!=null&&matches.isEmpty()&&!snapshot.nodes().isEmpty())StudioUi.wrapLabel(g,font,tr("no_matches"),layout.listX()+5,top+28,layout.listWidth()-10,4,StudioUi.MUTED);
        if(snapshot!=null)StudioUi.centeredLabel(g,font,tr("page",matches.isEmpty()?0:page+1,matches.isEmpty()?0:MediaNetworkMapViewState.lastPage(matches.size(),MediaNetworkMapViewState.PAGE_SIZE)+1),
            layout.listX()+layout.listWidth()/2,layout.paginationY()+5,layout.listWidth()-88,StudioUi.MUTED);
        int dy=layout.detailsY();StudioUi.panel(g,x,dy,w,72);
        if(snapshot!=null&&selected>=0){
            var n=snapshot.nodes().get(selected);
            text(g,Component.literal(tr("selected").getString()+": "+kind(n).getString()+(selected==0?" · "+tr("origin").getString():"")),x+5,dy+5,w-10,StudioUi.INK);
            text(g,route(n),x+5,dy+18,w-10,color(n));
            text(g,tr("relative",n.x(),n.y(),n.z()),x+5,dy+30,w-10,StudioUi.MUTED);
            text(g,neighbors.isEmpty()?tr("none"):tr("neighbors",neighbors.size()),x+5,dy+42,w-10,StudioUi.MUTED);
        }else text(g,tr("details"),x+5,dy+5,w-10,StudioUi.MUTED);
        for(var widget:renderables)widget.render(g,mx,my,partial);
        if(snapshot!=null){
            Component summary=snapshot.truncated()?tr("partial"):tr("count",snapshot.nodes().stream().filter(n->!cable(n)).count(),snapshot.edges().size());
            text(g,summary,x+94,layout.footerY()+6,w-304,StudioUi.MUTED);
        }
        }finally{g.pose().popPose();StudioUi.renderClippedTooltip(g,font,children(),mx,my,mouseX,mouseY,layout.scale());}
    }
    private void drawLoad(GuiGraphics g,int mx,int my,float partial){
        int x=layout.x(),w=layout.content(),top=34,bottom=layout.footerY()-6;
        text(g,load("title"),x,8,w-170,StudioUi.INK);
        StudioUi.panel(g,x,top,w,bottom-top);
        wrap(g,load("scope"),x+8,top+10,w-16,StudioUi.MUTED,3);
        var o=usable(snapshot)?observed:null;
        if(o==null)wrap(g,status!=null?status:load("unknown"),x+8,top+52,w-16,StudioUi.COPPER,3);
        else{
            wrap(g,load("counts",o.cables(),o.cableLimit()==0?"?":o.cableLimit(),o.devices(),o.deviceLimit()==0?"?":o.deviceLimit()),x+8,top+52,w-16,StudioUi.INK,3);
            wrap(g,load("links",o.links(),o.routes()),x+8,top+88,w-16,StudioUi.INK,2);
            String state=switch(o.load()){case OVER->"over";case CLEAR->"within";case UNKNOWN->"unknown";};
            wrap(g,load(state),x+8,top+118,w-16,o.load()==VisibleConnectionMonitor.Condition.OVER?StudioUi.RED:StudioUi.MUTED,3);
            if(o.partial())wrap(g,tr("partial"),x+8,top+158,w-16,StudioUi.COPPER,2);
        }
        wrap(g,load("wire_unknown"),x+8,top+188,w-16,StudioUi.MUTED,3);
        // Optional real sender observation for the selected visible, loaded WebWall port.
        // No lookup outside a fresh authorized map and no remote lease or receiver telemetry.
        if(o!=null&&selected>=0&&selected<snapshot.nodes().size()){
            var node=snapshot.nodes().get(selected);
            if(node.kind()==MediaNetworkMapNetwork.Kind.WEB_DISPLAY){
                var mc=Minecraft.getInstance();var pos=menu.pos.offset(node.x(),node.y(),node.z());
                if(mc.level!=null&&mc.player!=null&&mc.level.hasChunkAt(pos)
                    &&mc.level.getBlockEntity(pos) instanceof WebDisplayEntity wall&&wall.valid
                    &&wall.access.permits(mc.player,wall.owner,DeviceAccess.Right.VIEW)){
                    var m=WebWallClient.localTraffic(wall.surface);
                    if(m!=null)wrap(g,load("jpeg",m.bytesPerSecond(),m.budgetBytesPerSecond(),m.accepted(),m.rejected()),
                        x+8,top+222,w-16,StudioUi.INK,3);
                }
            }
        }
        if(status!=null)wrap(g,status,x+8,bottom-56,w-16,StudioUi.RED,5);
        else if(alertFlags!=0&&alertsEnabled())wrap(g,alertText(),x+8,bottom-56,w-16,StudioUi.COPPER,5);
        for(var widget:renderables)widget.render(g,mx,my,partial);
    }
    private void wrap(GuiGraphics g,Component message,int x,int y,int width,int color,int maxLines){
        StudioUi.wrapLabel(g,font,message,x,y,width,maxLines,color);
    }
    private void drawWizard(GuiGraphics g,int mx,int my,float partial){
        var geometry=MediaDiagnosticsWizardState.Layout.fit(layout);
        int x=layout.x(),w=layout.content(),top=geometry.cardTop(),bottom=geometry.cardBottom();
        wrap(g,diag("goal_scope."+wizard.goal().name().toLowerCase(Locale.ROOT)),x,56,w,StudioUi.MUTED,2);
        StudioUi.panel(g,x,top,w,bottom-top);
        var report=diagnosticReport();var finding=wizard.current(report==null?null:snapshot);
        if(finding==null){
            Component message=status!=null?status:diagnosticsFailed?tr("error"):
                report!=null?diag("no_findings"):queued||state.waiting()?tr("loading"):diag("pending");
            wrap(g,message,x+8,top+18,w-16,status!=null||diagnosticsFailed?StudioUi.RED:StudioUi.MUTED,4);
        }else{
            int severityColor=switch(finding.severity()){case INFO->StudioUi.MUTED;case WARNING->StudioUi.COPPER;case ERROR->StudioUi.RED;};
            text(g,diag("step",wizard.step()+1,report.findings().size()),x+8,top+8,w-16,StudioUi.INK);
            text(g,diag("severity."+finding.severity().name().toLowerCase(Locale.ROOT)),x+8,top+24,w-16,severityColor);
            Component target=diag("global");
            if(finding.nodeIndex()>=0&&finding.nodeIndex()<snapshot.nodes().size()){
                var n=snapshot.nodes().get(finding.nodeIndex());
                target=Component.literal(kind(n).getString()+" · "+route(n).getString()+" · "+coords(n));
            }
            text(g,target,x+8,top+40,w-16,StudioUi.MUTED);
            text(g,diag("observed"),x+8,top+58,w-16,StudioUi.INK);
            wrap(g,diag("issue."+finding.issue().name().toLowerCase(Locale.ROOT)),x+8,top+70,w-16,severityColor,4);
            text(g,diag("recommended"),x+8,top+110,w-16,StudioUi.INK);
            wrap(g,diag("action."+finding.action().name().toLowerCase(Locale.ROOT)),x+8,top+123,w-16,StudioUi.INK,5);
            // The current report can be incomplete even while inspecting a
            // different node's finding. Keep truncation visible on every step.
            if(report.truncated())wrap(g,tr("partial"),x+8,top+172,w-16,StudioUi.COPPER,1);
            if(report.omitted()>0)wrap(g,diag("omitted",report.omitted()),x+8,top+181,w-16,StudioUi.COPPER,1);
        }
        // Keep the scope caveat visible independently of which check is selected.
        wrap(g,diag("scope_hint"),x+8,bottom-27,w-16,StudioUi.MUTED,2);
        for(var widget:renderables)widget.render(g,mx,my,partial);
    }
    @Override public boolean mouseClicked(double x,double y,int b){
        double mx=x/layout.scale(),my=y/layout.scale();
        if(super.mouseClicked(mx,my,b)){if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return true;}
        var source=snapshot;
        if(!showingLoad&&!diagnosing&&b==0&&usable(source)&&mx>=layout.x()&&mx<layout.x()+layout.graphWidth()&&my>=layout.panelsTop()+18&&my<layout.panelsBottom()-12){
            int index=MediaNetworkMapLayout.nearest(points,mx,my,9,highlighted::contains);
            if(index>=0){select(source,index,false);return true;}
        }
        return false;
    }
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        double mx=x/layout.scale(),my=y/layout.scale();
        if(!showingLoad&&!diagnosing&&usable(snapshot)&&mx>=layout.listX()&&mx<layout.listX()+layout.listWidth()&&my>=layout.panelsTop()&&my<layout.panelsBottom()&&dy!=0){
            page=Math.clamp(page-(int)Math.signum(dy),0,MediaNetworkMapViewState.lastPage(matches.size(),MediaNetworkMapViewState.PAGE_SIZE));rebuild();return true;
        }
        return super.mouseScrolled(mx,my,dx,dy);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_F5&&current()&&!queued&&!state.waiting()){request();return true;}
        if(diagnosing&&(key==GLFW.GLFW_KEY_PAGE_UP||key==GLFW.GLFW_KEY_PAGE_DOWN)){
            moveCheck(snapshot,key==GLFW.GLFW_KEY_PAGE_UP?-1:1);return true;
        }
        if(!showingLoad&&!diagnosing&&usable(snapshot)&&!search.isFocused()&&(key==GLFW.GLFW_KEY_PAGE_UP||key==GLFW.GLFW_KEY_PAGE_DOWN)){
            page=Math.clamp(page+(key==GLFW.GLFW_KEY_PAGE_UP?-1:1),0,MediaNetworkMapViewState.lastPage(matches.size(),MediaNetworkMapViewState.PAGE_SIZE));rebuild();return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void onClose(){if(showingLoad&&current()){showingLoad=false;rebuild();return;}if(diagnosing&&current()){diagnosing=false;rebuild();return;}desktop.closeNetworkMap(this);}
    @Override public void removed(){closed=true;queued=false;lessonJump.clear();forgetLoad();if(state!=null)state.invalidate();clearSnapshot();selectedKey=null;explicitSelection=false;super.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
