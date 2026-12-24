package ru.custommusic.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;
import ru.custommusic.NetworkTemplateNetwork.*;

/** Native, current-menu template editor. Only server-issued handles/preview tokens are actionable. */
final class NetworkTemplateScreen extends Screen {
    private static final long FRESH_MS=55_000;
    private static final MediaNetworkMapViewState.Throttle THROTTLE=new MediaNetworkMapViewState.Throttle();
    private final ComputerScreen desktop;private final ComputerMenu menu;private final ComputerEntity computer;private final UUID device;
    private MediaNetworkMapViewState session;
    private MediaNetworkMapViewState.Layout layout;
    private Snapshot snapshot;
    private record Pending(Snapshot source,Action action,UUID id,String name,List<Integer> handles){}
    private Pending queued;
    private long sentAt;
    private boolean closed,lost,waitingAction;
    private String name="";
    private UUID selectedTemplate;
    private final Set<Integer> selected=new LinkedHashSet<>();
    private int templatePage,outputPage,previewPage;
    private Component notice;
    private EditBox nameBox;
    private Button captureButton;
    private final Map<String,AbstractWidget> widgets=new LinkedHashMap<>();

    NetworkTemplateScreen(ComputerScreen desktop,ComputerMenu menu,ComputerEntity computer){
        super(tr("title"));this.desktop=desktop;this.menu=menu;this.computer=computer;device=computer.id;
    }
    static Component tr(String k,Object...args){return Component.translatable("templates.custommusic."+k,args);}
    private MediaNetworkMapViewState.Scope scope(){
        var mc=Minecraft.getInstance();
        return new MediaNetworkMapViewState.Scope(mc.level,mc.getConnection(),mc.player,mc.player==null?null:mc.player.containerMenu,
            mc.screen,computer,menu.pos,device,menu.containerId);
    }
    private boolean current(){
        var mc=Minecraft.getInstance();
        return !closed&&!lost&&session!=null&&session.current(scope())&&mc.screen==desktop&&desktop.isNetworkTemplatesActive(this)
            &&mc.level!=null&&mc.player!=null&&mc.level.hasChunkAt(menu.pos)&&computer.getLevel()==mc.level&&!computer.isRemoved()
            &&device.equals(computer.id)&&mc.level.getBlockEntity(menu.pos)==computer&&menu.computer()==computer&&menu.stillValid(mc.player)
            &&computer.powered&&computer.canView(mc.player)&&computer.allowed(mc.player)&&computer.canSettings(mc.player);
    }
    private boolean live(Snapshot source){return source!=null&&source.token()!=0&&source==snapshot&&current()&&queued==null&&!session.waiting()&&SharedPlayback.now()-sentAt<FRESH_MS;}
    public static void receive(Snapshot value){if(Minecraft.getInstance().screen instanceof ComputerScreen pc)pc.networkTemplateReply(value);}
    void accept(Snapshot value){
        if(!current()){lose();return;}
        if(!session.accept(scope(),value.pos(),value.device(),value.menuId(),value.nonce(),SharedPlayback.now()))return;
        snapshot=value;selected.clear();selectedTemplate=null;templatePage=outputPage=previewPage=0;waitingAction=false;
        notice=value.result()==Result.READY||value.result()==Result.PREVIEW?null:tr("result."+value.result().name().toLowerCase(Locale.ROOT));
        rebuild(value.preview()!=null?"cancel":null);
    }
    @Override protected void init(){
        boolean first=session==null;
        if(first)session=new MediaNetworkMapViewState(scope());
        layout=MediaNetworkMapViewState.Layout.fit(width,height);rebuild(focusKey());
        if(!current())lose();else if(first)request();
    }
    private void lose(){
        if(lost)return;lost=true;queued=null;snapshot=null;selected.clear();selectedTemplate=null;session.invalidate();notice=tr("context");rebuild(null);
    }
    private void request(){
        if(!current()||session.waiting())return;
        selected.clear();selectedTemplate=null;notice=null;snapshot=null;waitingAction=false;
        queued=new Pending(null,null,null,"",List.of());rebuild(null);sendQueued();
    }
    private void action(Snapshot source,Action action,UUID id,String name,List<Integer> handles){
        if(!live(source))return;
        waitingAction=true;notice=null;queued=new Pending(source,action,id,name,List.copyOf(handles));rebuild(null);sendQueued();
    }
    private void sendQueued(){
        if(queued==null||!current())return;
        long now=SharedPlayback.now();if(!THROTTLE.acquire(now))return;
        var work=queued;queued=null;snapshot=null;sentAt=now;var ticket=session.begin(now);
        try{
            if(work.action()==null)NetworkTemplateNetwork.send(new Request(menu.pos,device,menu.containerId,ticket.nonce()));
            else NetworkTemplateNetwork.send(new Intent(menu.pos,device,menu.containerId,ticket.nonce(),work.source().token(),work.source().revision(),work.action(),work.id(),work.name(),work.handles()));
        }catch(RuntimeException ex){session.invalidate();notice=tr("error");waitingAction=false;}
        rebuild(null);
    }
    @Override public void tick(){
        if(!current()){lose();return;}
        if(queued!=null){sendQueued();return;}
        long now=SharedPlayback.now();
        if(session.timedOut(now)){session.invalidate();snapshot=null;notice=tr("timeout");waitingAction=false;rebuild(null);}
        else if(snapshot!=null&&now-sentAt>=FRESH_MS){snapshot=null;selected.clear();notice=tr("expired");rebuild(null);}
    }
    private String focusKey(){for(var e:widgets.entrySet())if(e.getValue()==getFocused())return e.getKey();return null;}
    private Button button(String key,Component text,int x,int y,int w,int h,boolean active,Runnable callback){
        Button b=addRenderableWidget(StudioUi.button(text,a->callback.run()).bounds(x,y,w,h).tooltip(Tooltip.create(text)).build());
        b.active=active;widgets.put(key,b);return b;
    }
    private boolean validName(){try{NamedOutputGroups.name(name);return true;}catch(RuntimeException ex){return false;}}
    private void toggle(Snapshot source,int handle){
        if(!live(source))return;if(!selected.remove(handle)&&selected.size()<NetworkTemplates.MAX_MEMBERS)selected.add(handle);rebuild("output:"+handle);
    }
    private String kind(NamedOutputGroups.Kind k){return Component.translatable("groups.custommusic.kind."+k.name().toLowerCase(Locale.ROOT)).getString();}
    private Component location(Output value){return tr("device",kind(value.settings().kind()),value.x(),value.y(),value.z());}
    private Component values(NetworkTemplates.Values v){
        var n=v.values();
        if(v.kind()==NamedOutputGroups.Kind.SPEAKER)return tr("speaker_values",n.get(0),n.get(1),n.get(2),n.get(3),n.get(4),tr("role."+n.get(5)).getString());
        String[] aspects={Component.translatable("display.custommusic.auto").getString(),"16:9","21:9","4:3","9:16"};
        return tr("display_values",n.get(0),aspects[n.get(1)]);
    }
    private int normalRows(){return NetworkTemplateLayout.normalRows(layout.height());}
    private int previewRows(){return NetworkTemplateLayout.previewRows(layout.height());}
    private int pages(int total,int count){return Math.max(0,(total-1)/count);}
    private void rebuild(String focus){
        if(layout==null)return;
        int cursor=nameBox==null?name.length():nameBox.getCursorPosition();
        clearWidgets();widgets.clear();nameBox=null;captureButton=null;
        int x=layout.x(),w=layout.content(),height=layout.height();
        var source=snapshot;boolean ready=live(source);var view=source==null?null:source.preview();
        if(view!=null){
            int rows=previewRows(),total=view.rows().size();previewPage=Math.clamp(previewPage,0,pages(total,rows));
            button("prev",Component.literal("←"),x,height-89,48,20,previewPage>0,()->{previewPage--;rebuild("prev");});
            button("next",Component.literal("→"),x+w-48,height-89,48,20,previewPage<pages(total,rows),()->{previewPage++;rebuild("next");});
            button("confirm",tr("confirm"),x,height-55,(w-4)/2,20,ready&&view.confirmable(),()->action(source,Action.CONFIRM,null,"",List.of()));
            button("cancel",Component.translatable("gui.cancel"),x+(w+4)/2,height-55,(w-4)/2,20,true,this::request);
        }else{
            int left=(w-8)*35/100,rx=x+left+8,rw=w-left-8,rows=normalRows(),py=height-134;
            List<Summary> list=source==null?List.of():source.templates();List<Output> outputs=source==null?List.of():source.outputs();
            templatePage=Math.clamp(templatePage,0,pages(list.size(),rows));outputPage=Math.clamp(outputPage,0,pages(outputs.size(),rows));
            for(int i=0;i<rows&&templatePage*rows+i<list.size();i++){
                var t=list.get(templatePage*rows+i);
                String label=(t.id().equals(selectedTemplate)?"● ":"")+t.name()+" · "+(t.sameAnchor()?t.matched()+"/"+t.total():tr("other").getString());
                button("template:"+t.id(),Component.literal(label),x+4,NetworkTemplateLayout.normalY(i),left-8,19,ready,()->{if(live(source)){selectedTemplate=t.id();rebuild("template:"+t.id());}});
            }
            for(int i=0;i<rows&&outputPage*rows+i<outputs.size();i++){
                var o=outputs.get(outputPage*rows+i);
                Component label=Component.literal((selected.contains(o.handle())?"☑ ":"☐ ")+location(o).getString());
                var b=button("output:"+o.handle(),label,rx+4,NetworkTemplateLayout.normalY(i),rw-8,19,ready,()->toggle(source,o.handle()));
                b.setTooltip(Tooltip.create(Component.literal(location(o).getString()+"\n"+values(o.settings()).getString())));
            }
            button("tp",Component.literal("←"),x+4,py,40,20,ready&&templatePage>0,()->{templatePage--;rebuild("tp");});
            button("tn",Component.literal("→"),x+left-44,py,40,20,ready&&templatePage<pages(list.size(),rows),()->{templatePage++;rebuild("tn");});
            button("op",Component.literal("←"),rx+4,py,40,20,ready&&outputPage>0,()->{outputPage--;rebuild("op");});
            button("on",Component.literal("→"),rx+rw-44,py,40,20,ready&&outputPage<pages(outputs.size(),rows),()->{outputPage++;rebuild("on");});
            int ey=height-108;
            nameBox=new EditBox(font,x,ey,w/2-4,20,tr("name"));nameBox.setMaxLength(NetworkTemplates.MAX_NAME);nameBox.setHint(tr("name"));nameBox.setValue(name);nameBox.setCursorPosition(Math.min(cursor,name.length()));nameBox.active=ready;
            nameBox.setResponder(v->{name=v;if(captureButton!=null)captureButton.active=live(source)&&source.remaining()>0&&!selected.isEmpty()&&validName();});
            widgets.put("name",addRenderableWidget(nameBox));
            captureButton=button("capture",tr("capture",selected.size()),x+w/2,ey,w-w/2,20,ready&&source.remaining()>0&&!selected.isEmpty()&&validName(),
                ()->action(source,Action.CAPTURE,null,name,List.copyOf(selected)));
            int bw=(w-8)/3;
            button("restore",tr("restore"),x,height-82,bw,20,ready&&selectedTemplate!=null&&list.stream().anyMatch(t->t.id().equals(selectedTemplate)&&t.sameAnchor()),()->action(source,Action.RESTORE,selectedTemplate,"",List.of()));
            button("delete",tr("delete"),x+bw+4,height-82,bw,20,ready&&selectedTemplate!=null,()->action(source,Action.DELETE,selectedTemplate,"",List.of()));
            button("undo",tr("undo"),x+2*(bw+4),height-82,w-2*(bw+4),20,ready&&source.previousCount()>0,()->action(source,Action.UNDO,null,"",List.of()));
            button("refresh",tr("refresh"),x,height-27,110,20,current()&&queued==null&&!session.waiting(),this::request);
            button("back",Component.translatable("gui.back"),x+w-90,height-27,90,20,true,this::onClose);
        }
        var focused=widgets.get(focus);if(focused!=null&&focused.active)setFocused(focused);
    }
    private void text(GuiGraphics g,Component c,int x,int y,int max,int color){g.drawString(font,font.plainSubstrByWidth(c.getString(),Math.max(1,max)),x,y,color,false);}
    private void lines(GuiGraphics g,Component c,int x,int y,int w,int max,int color){
        if(c==null)return;var lines=font.split(c,w);
        for(int i=0;i<Math.min(max,lines.size());i++)g.drawString(font,lines.get(i),x,y+9*i,color,false);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        tick();if(layout==null)return;
        StudioUi.background(g,width,height);g.pose().pushPose();
        try{
            g.pose().scale(layout.scale(),layout.scale(),1);mx=(int)(mx/layout.scale());my=(int)(my/layout.scale());
            int x=layout.x(),w=layout.content(),height=layout.height();
            text(g,title,x,8,w,StudioUi.INK);
            lines(g,tr("scope"),x,25,w,3,StudioUi.MUTED);
            var source=snapshot;var view=source==null?null:source.preview();
            if(view==null){
                int left=(w-8)*35/100,rx=x+left+8,rw=w-left-8,py=height-134;
                StudioUi.panel(g,x,64,left,py-42);StudioUi.panel(g,rx,64,rw,py-42);
                text(g,tr("saved"),x+5,70,left-10,StudioUi.INK);
                text(g,Component.literal(tr("visible").getString()+" (≤"+NetworkTemplates.MAX_MEMBERS+")"),rx+5,70,rw-10,StudioUi.INK);
                if(source!=null){
                    if(source.templates().isEmpty())text(g,tr("empty"),x+5,88,left-10,StudioUi.MUTED);
                    if(source.outputs().isEmpty())text(g,tr("none"),rx+5,88,rw-10,StudioUi.MUTED);
                    text(g,tr("page",templatePage+1,pages(source.templates().size(),normalRows())+1),x+48,py+5,left-96,StudioUi.MUTED);
                    text(g,tr("page",outputPage+1,pages(source.outputs().size(),normalRows())+1),rx+48,py+5,rw-96,StudioUi.MUTED);
                    if(source.truncated())text(g,tr("truncated"),x,height-55,w,StudioUi.COPPER);
                    else text(g,tr("remaining",source.remaining(),source.previousCount()),x,height-55,w,StudioUi.MUTED);
                }
            }else{
                String title=view.action()==Action.UNDO?tr("undo").getString():view.name();
                text(g,tr("preview",title,view.rows().size(),view.total()),x,61,w,StudioUi.INK);
                if(view.missing()>0&&view.action()!=Action.DELETE)text(g,tr("missing",view.missing()),x,74,w,StudioUi.RED);
                else text(g,tr("review."+view.action().name().toLowerCase(Locale.ROOT)),x,74,w,StudioUi.MUTED);
                int rows=previewRows();
                for(int i=0;i<rows&&previewPage*rows+i<view.rows().size();i++){
                    var row=view.rows().get(previewPage*rows+i);int y=NetworkTemplateLayout.previewY(i);
                    StudioUi.panel(g,x,y,w,38);
                    text(g,location(row.current()),x+5,y+4,w-10,StudioUi.INK);
                    text(g,tr("before",values(row.current().settings()).getString()),x+5,y+15,w-10,StudioUi.MUTED);
                    text(g,tr("target",values(row.target()).getString()),x+5,y+26,w-10,StudioUi.COPPER);
                }
                g.drawCenteredString(font,tr("page",previewPage+1,pages(view.rows().size(),rows)+1),x+w/2,height-83,StudioUi.MUTED);
            }
            var message=notice;
            if(message==null&&(queued!=null||session.waiting()))message=tr(waitingAction?"working":"loading");
            if(message!=null)lines(g,message,x,view==null?height-43:height-28,w,2,StudioUi.COPPER);
            for(var widget:renderables)widget.render(g,mx,my,partial);
            for(var widget:widgets.values())if(widget instanceof Button&&widget.isMouseOver(mx,my)&&font.width(widget.getMessage())>widget.getWidth()-6){
                g.renderTooltip(font,widget.getMessage(),mx,my);break;
            }
        }finally{g.pose().popPose();}
    }
    @Override public boolean mouseClicked(double x,double y,int b){return layout!=null&&super.mouseClicked(x/layout.scale(),y/layout.scale(),b);}
    @Override public boolean mouseReleased(double x,double y,int b){return layout!=null&&super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){if(layout!=null)super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return layout!=null&&super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return layout!=null&&super.mouseScrolled(x/layout.scale(),y/layout.scale(),dx,dy);}
    @Override public void onClose(){if(snapshot!=null&&snapshot.preview()!=null&&current()){request();return;}desktop.closeNetworkTemplates(this);}
    @Override public void removed(){closed=true;queued=null;if(session!=null)session.invalidate();snapshot=null;selected.clear();super.removed();}
    @Override public boolean isPauseScreen(){return false;}
}
