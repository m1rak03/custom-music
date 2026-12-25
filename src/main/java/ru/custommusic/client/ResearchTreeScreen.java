package ru.custommusic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.ProgressionNetwork;
import ru.custommusic.TechnologyProgression;

import java.util.*;
import static ru.custommusic.client.ResearchTreeNavigation.*;

/** Inspect the public dependency tree and the server's own-player research snapshot. No craft or unlock actions. */
public final class ResearchTreeScreen extends Screen {
    private enum Detail { PREREQUISITES,EVIDENCE }
    private static final int W=ResearchTreeNavigation.WIDTH,H=ResearchTreeNavigation.HEIGHT;
    private static final int PREREQ_ROWS=3,EVIDENCE_LINES=6;
    private final Screen parent;
    private final AbstractContainerMenu menu;
    private final int menuId;
    private final String preferred;
    private final ResearchTreeNavigation nav=new ResearchTreeNavigation();
    private final Map<String,TechnologyProgression.Milestone> definitions=new LinkedHashMap<>();
    private final Map<String,ProgressionNetwork.Stage> stages=new HashMap<>();
    private final Map<String,AbstractWidget> controls=new LinkedHashMap<>();
    private ResearchClient client;
    private ResearchTreeNavigation.Layout layout;
    private ProgressionNetwork.Snapshot bound;
    private ResearchClient.Status boundStatus;
    private Detail detail=Detail.PREREQUISITES;
    private int detailPage;
    private boolean started,preferredApplied,closed,dispatchingClick,rebuildQueued;
    private List<ResearchTreeNavigation.Entry> entries=List.of();
    private List<String> prerequisites=List.of();
    private record TextLine(FormattedCharSequence line,int color){}
    private List<TextLine> evidenceLines=List.of();

    ResearchTreeScreen(Screen parent,AbstractContainerMenu menu,int menuId,String preferred){
        super(ResearchLabels.tr("title"));this.parent=parent;this.menu=menu;this.menuId=menuId;this.preferred=preferred;
    }
    static Component tr(String key,Object...args){return ResearchLabels.tr(key,args);}
    @Override protected void init(){
        layout=ResearchTreeNavigation.Layout.fit(width,height,ru.custommusic.ClientUiConfig.scale());
        if(!started){
            started=true;
            // Public definitions are bundled with the mod. They describe goals, never grant research.
            try{for(var milestone:TechnologyProgression.bundled().milestones())definitions.put(milestone.id(),milestone);}
            catch(java.io.IOException|RuntimeException invalid){definitions.clear();}
            client=new ResearchClient(this,menu,menuId);client.tick();
        }
        updateView(true);
    }
    void researchReply(ProgressionNetwork.Snapshot value){if(client!=null&&!closed){client.accept(value);updateView(false);}}
    @Override public void tick(){if(client!=null&&!closed){client.tick();updateView(false);}}
    private void updateView(boolean force){
        if(client==null||layout==null)return;
        var current=client.snapshot();var status=client.status();
        if(!force&&current==bound&&status==boundStatus)return;
        bound=current;boundStatus=status;stages.clear();
        var tree=new LinkedHashMap<String,Integer>();
        if(current==null||!current.progressAvailable())for(var definition:definitions.values())tree.put(definition.id(),definition.tier());
        if(current!=null){
            // Server tier/identity wins for visible reported stages; static definitions remain informative offline.
            for(var stage:current.stages()){
                if(stage==null||stage.id()==null||stage.tier()<0||stage.tier()>=ResearchTreeNavigation.LEVELS)continue;
                tree.put(stage.id(),stage.tier());
                if(current.progressAvailable())stages.put(stage.id(),stage);
            }
        }
        entries=tree.entrySet().stream().map(e->new ResearchTreeNavigation.Entry(e.getKey(),e.getValue())).toList();
        nav.bind(entries);
        if(!preferredApplied&&preferred!=null&&nav.reveal(preferred)){preferredApplied=true;detail=Detail.PREREQUISITES;detailPage=0;}
        var stage=stages.get(nav.selected());
        if(!preferredApplied&&preferred==null){preferredApplied=true;if(stage!=null&&stage.missingPrerequisites().isEmpty()&&!stage.completed())detail=Detail.EVIDENCE;}
        rebuild();
    }
    private String focusKey(){var focus=getFocused();for(var item:controls.entrySet())if(item.getValue()==focus)return item.getKey();return null;}
    private Button button(String key,Component label,Component tip,int x,int y,int w,int h,boolean active,Runnable onPress){
        var b=new StudioUi.ActionButton(layout.left()+x,layout.top()+y,w,h,label,onPress);b.active=active;
        if(tip!=null)b.setTooltip(Tooltip.create(tip));controls.put(key,b);return addRenderableWidget(b);
    }
    /** Two-line labels remain real narration/tooltip-bearing buttons with the same input rectangle. */
    private final class MilestoneButton extends Button {
        private final List<FormattedCharSequence> lines;
        private final String id;
        private final boolean selected;
        MilestoneButton(String id,int row){
            super(layout.left()+LIST_X+4,layout.top()+93+row*21,LIST_W-8,20,
                ResearchLabels.milestone(id),b->select(id),DEFAULT_NARRATION);
            this.id=id;this.selected=id.equals(nav.selected());
            lines=font.split(getMessage(),getWidth()-17);
            setTooltip(Tooltip.create(tip(id)));
        }
        @Override protected void renderWidget(GuiGraphics g,int mx,int my,float partial){
            int x=getX(),y=getY(),w=getWidth(),h=getHeight();
            int edge=selected?StudioUi.COPPER:isHoveredOrFocused()?StudioUi.MUTED:StudioUi.OUTLINE;
            g.fill(x,y,x+w,y+h,edge);
            g.fill(x+1,y+1,x+w-1,y+h-1,selected?0xff3a5266:0xff304454);
            if(isFocused())StudioUi.keyboardFocus(g,x,y,w,h);
            int middle=y+(h-font.lineHeight)/2;
            g.drawString(font,symbol(id).strip(),x+3,middle,statusColor(id),false);
            int count=Math.min(2,lines.size()),top=y+(h-count*font.lineHeight)/2;
            for(int i=0;i<count;i++)g.drawString(font,lines.get(i),x+13,top+i*font.lineHeight,StudioUi.INK,false);
        }
    }
    private Component statusOf(String id){
        var stage=stages.get(id);
        if(stage==null)return tr("state_unknown");
        if(stage.completed())return tr("earned");
        return stage.missingPrerequisites().isEmpty()?tr("available"):tr("locked");
    }
    private String symbol(String id){var stage=stages.get(id);return stage==null?"? ":stage.completed()?"✓ ":stage.missingPrerequisites().isEmpty()?"○ ":"! ";}
    private int statusColor(String id){var stage=stages.get(id);return stage==null?StudioUi.MUTED:stage.completed()?StudioUi.GREEN:stage.missingPrerequisites().isEmpty()?StudioUi.COPPER:StudioUi.RED;}
    private Component label(String id){return Component.literal(symbol(id)+ResearchLabels.milestone(id).getString());}
    private Component tip(String id){return Component.literal(ResearchLabels.milestone(id).getString()+" · "+statusOf(id).getString());}
    private boolean live(){return client!=null&&client.current();}
    private void refresh(){if(live()){client.refresh();updateView(false);}}
    private void chooseLevel(int level){if(nav.chooseLevel(level)){newSelection();rebuild();}}
    private void select(String id){if(nav.reveal(id)){newSelection();rebuild();}}
    private void moveList(int delta){if(nav.movePage(delta)){newSelection();rebuild();}}
    private void newSelection(){detailPage=0;var s=stages.get(nav.selected());detail=s!=null&&!s.completed()&&s.missingPrerequisites().isEmpty()?Detail.EVIDENCE:Detail.PREREQUISITES;}
    private void changeDetail(Detail value){if(detail!=value){detail=value;detailPage=0;rebuild();}}
    private void moveDetail(int delta){int next=Math.clamp(detailPage+Integer.signum(delta),0,detailLastPage());if(next!=detailPage){detailPage=next;rebuild();}}
    private int detailLastPage(){return detail==Detail.PREREQUISITES?ResearchTreeNavigation.lastPage(prerequisites.size(),PREREQ_ROWS):ResearchTreeNavigation.lastPage(evidenceLines.size(),EVIDENCE_LINES);}
    private void prepareDetails(){
        String id=nav.selected();var definition=definitions.get(id);var state=stages.get(id);
        var requirements=new LinkedHashSet<String>();
        if(definition!=null)requirements.addAll(definition.prerequisites());
        if(state!=null)requirements.addAll(state.missingPrerequisites());
        prerequisites=List.copyOf(requirements);
        var lines=new ArrayList<TextLine>();
        if(state!=null){addLines(lines,tr(state.completed()?"earned":state.evidenceReady()?"evidence_ready":"evidence_needed"),state.completed()||state.evidenceReady()?StudioUi.GREEN:StudioUi.COPPER);}
        else addLines(lines,tr("state_unknown"),StudioUi.MUTED);
        if(definition==null){addLines(lines,tr("unavailable"),StudioUi.MUTED);}
        else {
            var groups=definition.allOf();if(groups.size()>1)addLines(lines,tr("all_groups"),StudioUi.MUTED);
            for(int i=0;i<groups.size();i++){
                var group=groups.get(i);
                if(groups.size()>1)addLines(lines,tr("group",i+1),StudioUi.COPPER);
                if(group.anyOf().size()>1)addLines(lines,tr("any_of"),StudioUi.MUTED);
                for(var fact:group.anyOf())addLines(lines,ResearchLabels.fact(fact),StudioUi.INK);
            }
        }
        evidenceLines=List.copyOf(lines);detailPage=Math.clamp(detailPage,0,detailLastPage());
    }
    private void addLines(List<TextLine> lines,Component text,int color){for(var line:font.split(text,DETAIL_W-14))lines.add(new TextLine(line,color));}
    private void rebuild(){
        if(layout==null)return;
        // Vanilla assigns mouse focus after onPress. Replacing the children during
        // onPress would leave its keyboard focus pointing at a removed button.
        if(dispatchingClick){rebuildQueued=true;return;}
        String focus=focusKey();clearWidgets();controls.clear();prepareDetails();
        button("back",tr(menuId>=0?"back":"return"),null,266,5,110,18,true,this::onClose);
        button("refresh",tr("refresh"),tr("refresh"),199,5,64,18,live(),this::refresh);
        for(int i=0;i<ResearchTreeNavigation.LEVELS;i++){
            final int level=i;Component title=tr("level",i+1);
            button("level:"+i,Component.literal((nav.level()==i?"● ":"")+title.getString()),title,8+i*74,51,70,19,true,()->chooseLevel(level));
        }
        int row=0;for(var entry:nav.visible()){
            String id=entry.id();var node=new MilestoneButton(id,row++);
            controls.put("node:"+id,node);addRenderableWidget(node);
        }
        int pages=ResearchTreeNavigation.lastPage(nav.levelEntries().size(),ResearchTreeNavigation.ROWS);
        button("prev",Component.literal("<"),null,LIST_X+4,218,29,18,nav.page()>0,()->moveList(-1));
        button("next",Component.literal(">"),null,LIST_X+LIST_W-33,218,29,18,nav.page()<pages,()->moveList(1));
        if(nav.selected()!=null){
            Component prereq=tr("prerequisites"),ev=tr("evidence");
            button("prereq",Component.literal((detail==Detail.PREREQUISITES?"● ":"")+prereq.getString()),prereq,DETAIL_X+5,116,DETAIL_W-10,17,true,()->changeDetail(Detail.PREREQUISITES));
            button("evidence",Component.literal((detail==Detail.EVIDENCE?"● ":"")+ev.getString()),ev,DETAIL_X+5,135,DETAIL_W-10,17,true,()->changeDetail(Detail.EVIDENCE));
            if(detail==Detail.PREREQUISITES){
                for(int i=0;i<PREREQ_ROWS&&detailPage*PREREQ_ROWS+i<prerequisites.size();i++){
                    String id=prerequisites.get(detailPage*PREREQ_ROWS+i);
                    boolean known=entries.stream().anyMatch(e->e.id().equals(id));
                    button("link:"+id,label(id),tip(id),DETAIL_X+5,157+i*20,DETAIL_W-10,18,known,()->select(id));
                }
            }
            button("detail-prev",Component.literal("<"),null,DETAIL_X+5,218,29,18,detailPage>0,()->moveDetail(-1));
            button("detail-next",Component.literal(">"),null,DETAIL_X+DETAIL_W-34,218,29,18,detailPage<detailLastPage(),()->moveDetail(1));
        }
        if(focus!=null){
            var target=controls.get(focus);
            if(target==null||!target.active){
                // At the end of a page the clicked arrow may have become disabled.
                target=controls.get(onDetail(focus)?(detail==Detail.EVIDENCE?"evidence":"prereq"):"node:"+nav.selected());
            }
            setFocused(target);
        }
    }
    private static boolean onDetail(String key){return key!=null&&(key.startsWith("detail-")||key.startsWith("link:")||key.equals("prereq")||key.equals("evidence"));}
    private Component modeText(){
        if(bound==null)return tr(switch(boundStatus==null?ResearchClient.Status.LOADING:boundStatus){
            case CONTEXT_LOST -> "context_lost";case TIMEOUT -> "timeout";case ERROR -> "unavailable";default -> "loading";});
        if(bound.mode()==ProgressionNetwork.Mode.UNAVAILABLE)return tr("unavailable");
        Component mode=tr(bound.creative()?"creative":bound.mode()==ProgressionNetwork.Mode.LEGACY?"legacy":"gated");
        return bound.progressAvailable()?mode:Component.literal(mode.getString()+" · "+tr("state_unknown").getString());
    }
    private boolean knownProgress(){return bound!=null&&bound.progressAvailable();}
    private int completed(List<ResearchTreeNavigation.Entry> values){int count=0;for(var e:values){var s=stages.get(e.id());if(s!=null&&s.completed())count++;}return count;}
    private Component nextStep(){
        var s=stages.get(nav.selected());
        if(s==null)return tr("state_unknown");
        if(s.completed())return tr("next_done");
        if(!s.missingPrerequisites().isEmpty())return tr("next_prereq");
        return tr(s.evidenceReady()?"evidence_ready":"next_evidence");
    }
    private void text(GuiGraphics g,Component c,int x,int y,int max,int color){g.drawString(font,font.plainSubstrByWidth(c.getString(),Math.max(1,max)),layout.left()+x,layout.top()+y,color,false);}
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        if(client!=null)updateView(false); // reject expired/mismatched state even before next tick
        if(layout==null)return;
        StudioUi.background(g,width,height);g.pose().pushPose();
        try {
            g.pose().scale(layout.scale(),layout.scale(),1);
            super.render(g,(int)Math.floor(mx/layout.scale()),(int)Math.floor(my/layout.scale()),partial);
        } finally {g.pose().popPose();}
    }
    /** Screen.render calls this before its widgets. Never draw labels and then apply vanilla's blur over them. */
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float partial){
        if(layout==null)return;
        int l=layout.left(),t=layout.top();StudioUi.frame(g,l,t,W,H);
        text(g,title,10,8,183,StudioUi.INK);
        text(g,modeText(),10,29,W-20,knownProgress()?StudioUi.INK:StudioUi.MUTED);
        if(knownProgress()){
            int done=completed(entries);Component progress=tr("progress",done,entries.size());
            text(g,progress,10,40,169,StudioUi.COPPER);StudioUi.progress(g,l+182,t+41,194,entries.isEmpty()?0:done/(double)entries.size(),StudioUi.GREEN);
        }else text(g,tr("state_unknown"),10,40,W-20,StudioUi.MUTED);
        StudioUi.panel(g,l+LIST_X,t+PANEL_Y,LIST_W,PANEL_H);StudioUi.panel(g,l+DETAIL_X,t+PANEL_Y,DETAIL_W,PANEL_H);
        var level=nav.levelEntries();
        text(g,knownProgress()?tr("level_progress",completed(level),level.size()):tr("level",nav.level()+1),LIST_X+5,83,LIST_W-10,StudioUi.MUTED);
        if(nav.visible().isEmpty())text(g,tr("empty"),LIST_X+5,99,LIST_W-10,StudioUi.MUTED);
        g.drawCenteredString(font,(nav.page()+1)+" / "+(ResearchTreeNavigation.lastPage(level.size(),ResearchTreeNavigation.ROWS)+1),l+LIST_X+LIST_W/2,t+223,StudioUi.MUTED);
        String id=nav.selected();
        if(id!=null){
            var titleLines=font.split(ResearchLabels.milestone(id),DETAIL_W-12);for(int i=0;i<Math.min(2,titleLines.size());i++)g.drawString(font,titleLines.get(i),l+DETAIL_X+6,t+83+i*font.lineHeight,StudioUi.INK,false);
            text(g,statusOf(id),DETAIL_X+6,105,DETAIL_W-12,statusColor(id));
            if(detail==Detail.PREREQUISITES&&prerequisites.isEmpty())text(g,tr(definitions.containsKey(id)?"none":"state_unknown"),DETAIL_X+6,157,DETAIL_W-12,StudioUi.MUTED);
            if(detail==Detail.EVIDENCE)for(int i=0;i<EVIDENCE_LINES&&detailPage*EVIDENCE_LINES+i<evidenceLines.size();i++){
                var line=evidenceLines.get(detailPage*EVIDENCE_LINES+i);g.drawString(font,line.line(),l+DETAIL_X+6,t+157+i*font.lineHeight,line.color(),false);
            }
            g.drawCenteredString(font,(detailPage+1)+" / "+(detailLastPage()+1),l+DETAIL_X+DETAIL_W/2,t+223,StudioUi.MUTED);
            var nextLines=font.split(Component.literal(tr("next").getString()+": "+nextStep().getString()),W-20);
            for(int i=0;i<Math.min(2,nextLines.size());i++)g.drawString(font,nextLines.get(i),l+10,t+242+i*font.lineHeight,StudioUi.COPPER,false);
        }
    }
    @Override public boolean mouseClicked(double x,double y,int b){
        if(layout==null)return false;
        dispatchingClick=true;
        try{return super.mouseClicked(x/layout.scale(),y/layout.scale(),b);}
        finally{dispatchingClick=false;if(rebuildQueued){rebuildQueued=false;rebuild();}}
    }
    @Override public boolean mouseReleased(double x,double y,int b){return layout!=null&&super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){if(layout!=null)super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return layout!=null&&super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double x,double y,double h,double v){
        if(v==0||layout==null)return false;
        return switch(layout.paneAt(x,y)){
            case MILESTONES -> {moveList(v>0?-1:1);yield true;}
            case DETAILS -> {moveDetail(v>0?-1:1);yield true;}
            case OUTSIDE -> super.mouseScrolled(x/layout.scale(),y/layout.scale(),h,v);
        };
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(key==GLFW.GLFW_KEY_F5){refresh();return true;}
        if(key==GLFW.GLFW_KEY_PAGE_UP||key==GLFW.GLFW_KEY_PAGE_DOWN){
            int dir=key==GLFW.GLFW_KEY_PAGE_UP?-1:1;
            if(onDetail(focusKey()))moveDetail(dir);else moveList(dir);
            return true;
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){
        var mc=Minecraft.getInstance();if(mc.screen!=this)return;
        boolean returnToParent=live();if(client!=null)client.close();
        mc.setScreen(returnToParent?parent:null);
    }
    @Override public void removed(){closed=true;if(client!=null)client.close();stages.clear();bound=null;super.removed();}
}
