package ru.custommusic.client;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;
import ru.custommusic.SharedCollectionLedger.*;
import static ru.custommusic.SharedCollectionLedger.*;
import ru.custommusic.SharedCollectionNetwork.*;
import ru.custommusic.UnifiedMediaSearch.*;

/** Explicitly shared world-local groups, only current rows and roles returned by the server. */
final class SharedCollectionPanel extends PrivateMediaOverlay{
    private static final long FRESH=8_000_000_000L,RATE=300_000_000L;
    private static final AtomicLong NONCES=new AtomicLong();
    private static final int ROWS=8;
    private final String copyName;private final List<Ref> copyRefs;private final Ref candidate;
    private UUID group=SharedCollectionNetwork.ZERO,nameFor=SharedCollectionNetwork.ZERO,selectedGrant;
    private Ref selected;private View view;private long sent,received;private boolean hasSent,initialized,confirmDelete;
    private Request queued,pending;private int page;
    private Component status;
    private EditBox name,nick;
    private Button previous,next,prevPage,nextPage,create,copy,rename,delete,add,remove,viewer,editor,prevGrant,nextGrant,revoke;
    private final Button[] rows=new Button[ROWS];
    SharedCollectionPanel(ComputerScreen d,ComputerMenu m,ComputerEntity c,String copyName,List<Ref> copyRefs,Ref candidate){
        super(tr("title"),d,m,c);this.copyName=copyName;this.copyRefs=copyRefs==null?null:List.copyOf(copyRefs);this.candidate=candidate;
    }
    private static Component tr(String k,Object... args){return Component.translatable("sharedlists.custommusic."+k,args);}
    private static Component g(String k,Object... args){return Component.translatable("groups.custommusic."+k,args);}
    private static Component role(Role r){return tr(switch(r){case OWNER->"owner";case EDITOR->"editor";case VIEWER->"viewer";});}
    private boolean fresh(){return current()&&view!=null&&System.nanoTime()-received<FRESH;}
    private boolean owns(){return fresh()&&view.selected()!=null&&view.selected().role()==Role.OWNER;}
    private boolean edits(){return fresh()&&view.selected()!=null&&view.selected().role()!=Role.VIEWER;}
    private boolean idle(){return current()&&queued==null&&pending==null;}
    private void clear(){view=null;selected=null;confirmDelete=false;}
    private void request(Action action,UUID id,long revision,String n,String target,UUID grant,List<Ref> refs){
        if(!idle())return;
        queued=new Request(menu.pos,device,menu.containerId,NONCES.incrementAndGet(),action,id,revision,n,target,grant,refs);
        clear();status=g("loading");refresh();
    }
    private void query(UUID id){request(Action.QUERY,id,0,"","",SharedCollectionNetwork.ZERO,List.of());}
    private void action(Action action,List<Ref> refs){
        if(!fresh()||view.selected()==null)return;
        String groupName=action==Action.RENAME?name.getValue():"";
        String targetName=action==Action.GRANT_VIEWER||action==Action.GRANT_EDITOR?nick.getValue():"";
        UUID target=action==Action.REVOKE&&selectedGrant!=null?selectedGrant:SharedCollectionNetwork.ZERO;
        request(action,view.selected().id(),view.revision(),groupName,targetName,target,refs);
    }
    private void create(boolean useCopy){
        if(!idle()||!fresh()||useCopy&&copyRefs==null)return;
        request(Action.CREATE,SharedCollectionNetwork.ZERO,0,name.getValue(),"",SharedCollectionNetwork.ZERO,useCopy?copyRefs:List.of());
    }
    private void grant(Action action){if(owns())action(action,List.of());}
    private void delete(){
        if(!owns())return;
        if(!confirmDelete){confirmDelete=true;status=tr("confirm_delete");refresh();return;}
        action(Action.DELETE,List.of());
    }
    private void changeGroup(int direction){
        if(!fresh()||!idle()||view.groups().isEmpty())return;
        var ids=view.groups().stream().map(Summary::id).toList();
        query(ids.get(Math.floorMod(ids.indexOf(group)+direction,ids.size())));
    }
    private void changeGrant(int direction){
        if(!owns()||view.grants().isEmpty())return;
        var ids=view.grants().stream().map(Grant::player).toList();selectedGrant=ids.get(Math.floorMod(ids.indexOf(selectedGrant)+direction,ids.size()));refresh();
    }
    private Grant chosenGrant(){return !owns()?null:view.grants().stream().filter(v->v.player().equals(selectedGrant)).findFirst().orElse(null);}
    private Row chosen(){return !fresh()||selected==null?null:view.rows().stream().filter(r->r.ref().equals(selected)).findFirst().orElse(null);}
    static void receive(Result r){if(Minecraft.getInstance().screen instanceof ComputerScreen pc)pc.sharedCollectionReply(r);}
    void accept(Result r){
        if(!current()||pending==null||r.nonce()!=pending.nonce()||!r.pos().equals(menu.pos)||!device.equals(r.device())||r.menu()!=menu.containerId)return;
        var op=pending.action();pending=null;
        if(System.nanoTime()-sent>=FRESH){clear();status=g("timeout");return;}
        view=r.view();received=System.nanoTime();group=view.selected()==null?SharedCollectionNetwork.ZERO:view.selected().id();selected=null;page=0;confirmDelete=false;
        if(!r.success())status=tr("denied");else status=op==Action.QUERY?null:g("ok");
        if(view.selected()!=null&&!group.equals(nameFor)){nameFor=group;name.setValue(view.selected().name());}
        if(owns()&&(chosenGrant()==null))selectedGrant=view.grants().isEmpty()?null:view.grants().getFirst().player();
        if(!owns())selectedGrant=null;
        if(view.selected()==null&&!view.groups().isEmpty())query(view.groups().getFirst().id());
        refresh();
    }
    private void dispatch(){
        if(queued==null||!current())return;long now=System.nanoTime();if(hasSent&&now-sent<RATE)return;
        pending=queued;queued=null;sent=now;hasSent=true;
        try{SharedCollectionNetwork.send(pending);}catch(RuntimeException ex){pending=null;clear();status=g("timeout");}
    }
    @Override public void tick(){
        if(!current()){onClose();return;}
        long now=System.nanoTime();if(pending!=null&&now-sent>=FRESH){pending=null;clear();status=g("timeout");}
        if(view!=null&&now-received>=FRESH&&idle())query(group);
        dispatch();refresh();
    }
    @Override protected void init(){
        fit(640,400);String n=name==null?(copyName==null?"":copyName):name.getValue(),u=nick==null?"":nick.getValue();
        previous=button(Component.literal("‹"),10,44,36,()->changeGroup(-1));next=button(Component.literal("›"),w-46,44,36,()->changeGroup(1));
        button(g("refresh"),w-151,9,141,()->query(group));
        for(int i=0;i<ROWS;i++){int index=i;rows[i]=button(Component.empty(),10,70+17*i,w-20,()->{int at=page*ROWS+index;if(fresh()&&at<view.rows().size()){selected=view.rows().get(at).ref();refresh();}});rows[i].setHeight(16);}
        prevPage=button(Component.literal("‹"),10,208,36,()->{if(page>0)page--;refresh();});
        nextPage=button(Component.literal("›"),w-46,208,36,()->{if(fresh()&&(page+1)*ROWS<view.rows().size())page++;refresh();});
        name=field(Component.translatable("collections.custommusic.name"),10,234,w-370,MAX_NAME,n);
        create=button(tr("create"),w-350,234,100,()->create(false));copy=button(tr("copy"),w-244,234,100,()->create(true));
        rename=button(g("save"),w-138,234,60,()->{if(owns())action(Action.RENAME,List.of());});
        delete=button(g("delete"),w-72,234,62,this::delete);
        add=button(tr("add_selected"),10,260,(w-30)/2,()->{if(edits()&&candidate!=null)action(Action.ADD,List.of(candidate));});
        remove=button(g("remove"),15+(w-30)/2,260,(w-30)/2,()->{if(edits()&&chosen()!=null)action(Action.REMOVE,List.of(selected));});
        nick=field(tr("nick"),10,295,w-338,16,u);
        viewer=button(tr("grant_viewer"),w-318,295,150,()->grant(Action.GRANT_VIEWER));
        editor=button(tr("grant_editor"),w-162,295,152,()->grant(Action.GRANT_EDITOR));
        prevGrant=button(Component.literal("‹"),10,321,36,()->changeGrant(-1));nextGrant=button(Component.literal("›"),w-174,321,36,()->changeGrant(1));
        revoke=button(tr("revoke"),w-132,321,122,()->{if(owns()&&chosenGrant()!=null)action(Action.REVOKE,List.of());});
        button(Component.translatable("gui.back"),w-104,h-28,94,this::onClose);
        if(!initialized){initialized=true;query(group);}
        refresh();
    }
    private void refresh(){
        if(previous==null)return;boolean ready=fresh()&&idle();
        previous.active=next.active=ready&&view.groups().size()>1;
        create.active=ready;copy.active=ready&&copyRefs!=null;rename.active=delete.active=owns()&&idle();
        delete.setMessage(confirmDelete?g("confirm"):g("delete"));
        add.active=edits()&&idle()&&candidate!=null;remove.active=edits()&&idle()&&chosen()!=null;
        viewer.active=editor.active=owns()&&idle();prevGrant.active=nextGrant.active=owns()&&view.grants().size()>1;
        revoke.active=owns()&&idle()&&chosenGrant()!=null;
        prevPage.active=ready&&page>0;nextPage.active=ready&&(page+1)*ROWS<view.rows().size();
        for(int i=0;i<rows.length;i++){int at=page*ROWS+i;boolean show=ready&&at<view.rows().size();rows[i].active=rows[i].visible=show;
            if(show){var row=view.rows().get(at);String name=(row.ref().equals(selected)?"● ":"")+Component.translatable("mediasearch.custommusic."+(row.ref().kind()==Kind.VIDEO?"video":"audio")).getString()+" · "+row.title();rows[i].setMessage(Component.literal(name));rows[i].setTooltip(Tooltip.create(Component.literal(row.title())));}}
    }
    private void readout(GuiGraphics g,MediaReadoutTips tips,Component c,int x,int y,int width,int color){StudioUi.label(g,font,c,x,y,width,color);tips.line(c,x,y,width);}
    @Override public void render(GuiGraphics g2,int mx,int my,float dt){
        refresh();int lx=(int)(mx/scale),ly=(int)(my/scale);var tips=new MediaReadoutTips(font,lx,ly);
        StudioUi.background(g2,width,height);g2.pose().pushPose();try{
            g2.pose().scale(scale,scale,1);StudioUi.frame(g2,4,5,w-8,h-10);
            StudioUi.panel(g2,6,40,w-12,26);StudioUi.panel(g2,6,67,w-12,139);StudioUi.panel(g2,6,231,w-12,58);StudioUi.panel(g2,6,292,w-12,52);
            readout(g2,tips,title,10,14,w-170,StudioUi.INK);readout(g2,tips,tr("scope"),10,28,w-20,StudioUi.MUTED);
            if(fresh()&&view.selected()!=null){var v=view.selected();readout(g2,tips,Component.literal(v.name()).append(" · ").append(role(v.role())),51,49,w-104,StudioUi.COPPER);
                readout(g2,tips,tr("count",view.rows().size()),51,213,w-104,StudioUi.MUTED);}
            if(copyName!=null)readout(g2,tips,tr("copy_from",copyName),10,282,w-20,StudioUi.MUTED);
            var grant=chosenGrant();if(grant!=null)readout(g2,tips,Component.literal(grant.name()).append(" · ").append(role(grant.role())),52,326,w-236,StudioUi.INK);
            readout(g2,tips,status==null?tr("hint"):status,10,h-23,w-124,StudioUi.COPPER);
            paintWidgets(g2,mx,my,dt);
        }finally{g2.pose().popPose();}
        if(!tips.render(g2,mx,my))StudioUi.renderClippedTooltip(g2,font,children(),lx,ly,mx,my,scale);
    }
}
