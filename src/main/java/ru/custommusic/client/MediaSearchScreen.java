package ru.custommusic.client;

import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import ru.custommusic.*;
import ru.custommusic.UnifiedMediaSearch.*;

/** Search only the current permitted metadata projection, then manage private typed references. No playback. */
final class MediaSearchScreen extends Screen {
    private enum Mode{ALL,MANUAL,SMART,TAGGED}
    static final class QueryClock{
        private final AtomicLong ids=new AtomicLong();private long last;private boolean used;
        long next(long now){if(used&&now-last<RATE)return 0;used=true;last=now;return ids.incrementAndGet();}
    }
    private static final QueryClock CLOCK=new QueryClock();
    static long nextRequestNonce(long now){return CLOCK.next(now);}
    private static final long FRESH=8_000_000_000L, RATE=300_000_000L, DEADLINE=8_000_000_000L;
    private final ComputerScreen desktop;private final ComputerMenu menu;private final ComputerEntity computer;
    private final UUID device;private final Object level,connection,player;
    private PersonalMediaCollections profile;
    private Mode mode=Mode.ALL;private Kind kind;private UUID manual,smart,deleting;
    private Page page;private Query expected;private Ref selected;
    private long pending,sent,received,changed;private boolean initialized,closed,queued,hasSent;
    private int offset,w,h;private float scale;
    private Component localStatus,networkStatus;
    private EditBox search,name,rule,tagEntry;
    private Button modes,types,backPage,nextPage,prevGroup,nextGroup,createManual,createSmart,rename,delete,tagOn,tagOff,add,remove,shared,bookmarks;
    private final Button[] rows=new Button[UnifiedMediaSearch.PAGE_SIZE];
    MediaSearchScreen(ComputerScreen desktop,ComputerMenu menu,ComputerEntity computer){
        super(tr("title"));this.desktop=desktop;this.menu=menu;this.computer=computer;device=computer.id;
        var mc=Minecraft.getInstance();level=mc.level;connection=mc.getConnection();player=mc.player;
    }
    private static Component tr(String key,Object... xs){return Component.translatable("mediasearch.custommusic."+key,xs);}
    private static Component col(String key,Object... xs){return Component.translatable("collections.custommusic."+key,xs);}
    private static Component grp(String key,Object... xs){return Component.translatable("groups.custommusic."+key,xs);}
    private boolean current(){
        var mc=Minecraft.getInstance();
        return !closed&&mc.screen==desktop&&desktop.mediaSearchOpen(this)&&mc.level!=null&&mc.level==level&&mc.getConnection()==connection&&mc.player!=null&&mc.player==player
            &&mc.player.containerMenu==menu&&mc.level.hasChunkAt(menu.pos)&&mc.level.getBlockEntity(menu.pos)==computer&&menu.computer()==computer&&!computer.isRemoved()
            &&device.equals(computer.id)&&computer.powered&&menu.stillValid(mc.player)&&computer.allowed(mc.player);
    }
    private boolean personal(){return current()&&profile!=null&&MediaCollectionProfile.current()==profile;}
    private boolean fresh(){return current()&&page!=null&&System.nanoTime()-received<FRESH;}
    private List<PersonalMediaCollections.Collection> manuals(){return profile==null?List.of():profile.collections();}
    private List<PersonalMediaCollections.Smart> smarts(){return profile==null?List.of():profile.smartCollections();}
    private PersonalMediaCollections.Collection manualGroup(){return manuals().stream().filter(g->g.id().equals(manual)).findFirst().orElse(null);}
    private PersonalMediaCollections.Smart smartGroup(){return smarts().stream().filter(g->g.id().equals(smart)).findFirst().orElse(null);}
    private boolean smartMode(){return mode==Mode.SMART;}
    private UUID group(){return mode==Mode.TAGGED?null:smartMode()?smart:manual;}
    private String groupName(){var m=manualGroup();var s=smartGroup();return smartMode()?(s==null?"":s.name()):(m==null?"":m.name());}
    private void chooseFirst(){
        if(manualGroup()==null)manual=manuals().isEmpty()?null:manuals().getFirst().id();
        if(smartGroup()==null)smart=smarts().isEmpty()?null:smarts().getFirst().id();
        deleting=null;syncName();
    }
    private void syncName(){
        if(name!=null)name.setValue(groupName());
        if(rule!=null){var sg=smartGroup();rule.setValue(smartMode()&&sg!=null?String.join(", ",sg.tags()):"");}
    }
    private void checkProfile(){
        var next=MediaCollectionProfile.current();
        if(next==profile)return;
        profile=next;mode=Mode.ALL;manual=smart=null;chooseFirst();queue(0);
    }
    private void invalidate(){page=null;selected=null;pending=0;expected=null;}
    private void queue(int offset){invalidate();this.offset=Math.max(0,offset);changed=System.nanoTime();queued=true;deleting=null;networkStatus=col("loading");}
    private List<Ref> filter(){
        return switch(mode){case ALL->null;case MANUAL->profile==null||manual==null?List.of():profile.mediaItems(manual);case SMART->profile==null||smart==null?List.of():profile.smartItems(smart);case TAGGED->profile==null?List.of():profile.taggedItems(rule.getValue());};
    }
    private void dispatch(){
        if(!current()||!queued)return;
        long now=System.nanoTime();if(now-changed<RATE||hasSent&&now-sent<RATE)return;
        long nonce=nextRequestNonce(now);if(nonce==0)return;queued=false;pending=nonce;sent=now;hasSent=true;
        try{expected=new Query(search.getValue(),filter(),kind);UnifiedMediaSearchNetwork.send(new UnifiedMediaSearchNetwork.Request(menu.pos,device,menu.containerId,pending,offset,expected));}
        catch(RuntimeException unavailable){invalidate();networkStatus=col("timeout");}
    }
    static void receive(UnifiedMediaSearchNetwork.Result result){if(Minecraft.getInstance().screen instanceof ComputerScreen pc)pc.mediaSearchReply(result);}
    void accept(UnifiedMediaSearchNetwork.Result result){
        if(!current()||pending==0||result.nonce()!=pending||result.menuId()!=menu.containerId||!result.pos().equals(menu.pos)||!result.device().equals(device))return;
        if(expected==null||System.nanoTime()-sent>=DEADLINE){invalidate();networkStatus=col("timeout");return;}
        var request=expected;invalidate();
        if(!result.available()){networkStatus=Component.translatable("library.custommusic.disabled");return;}
        var data=result.page();
        if(data.rows().stream().anyMatch(r->request.kind()!=null&&request.kind()!=r.ref().kind()||request.refs()!=null&&!request.refs().contains(r.ref()))){networkStatus=col("operation_failed");return;}
        if(data.offset()!=offset){queue(Math.max(0,((Math.max(1,data.total())-1)/UnifiedMediaSearch.PAGE_SIZE)*UnifiedMediaSearch.PAGE_SIZE));return;}
        received=System.nanoTime();page=data;networkStatus=data.rows().isEmpty()?tr("empty"):null;refresh();
    }
    private Row chosen(){return !fresh()||selected==null?null:page.rows().stream().filter(r->r.ref().equals(selected)).findFirst().orElse(null);}
    private void select(int index){if(!fresh()||index>=page.rows().size())return;selected=page.rows().get(index).ref();deleting=null;localStatus=null;refresh();}
    private void cycleMode(){if(!personal())return;mode=Mode.values()[(mode.ordinal()+1)%Mode.values().length];chooseFirst();queue(0);}
    private void cycleGroup(int direction){
        if(!personal()||mode==Mode.TAGGED)return;
        List<UUID> ids=smartMode()?smarts().stream().map(PersonalMediaCollections.Smart::id).toList():manuals().stream().map(PersonalMediaCollections.Collection::id).toList();
        if(ids.isEmpty())return;
        UUID next=ids.get(Math.floorMod(ids.indexOf(group())+direction,ids.size()));
        if(smartMode())smart=next;else manual=next;
        deleting=null;syncName();if(mode!=Mode.ALL)queue(0);else refresh();
    }
    private void persist(boolean ok,boolean update){
        if(!ok){localStatus=col("operation_failed");return;}
        localStatus=profile.save()?grp("ok"):col("save_failed");
        if(update)queue(0);else refresh();
    }
    private void create(boolean isSmart){
        if(!personal())return;deleting=null;
        UUID id=isSmart?profile.createSmart(name.getValue(),rule.getValue()):profile.create(name.getValue());
        if(id==null){persist(false,false);return;}
        if(isSmart){smart=id;mode=Mode.SMART;}else{manual=id;mode=Mode.ALL;}
        syncName();persist(true,true);
    }
    private void rename(){
        if(!personal()||group()==null)return;deleting=null;
        persist(smartMode()?profile.updateSmart(smart,name.getValue(),rule.getValue()):profile.rename(manual,name.getValue()),true);
    }
    private void delete(){
        if(!personal()||group()==null)return;UUID id=group();
        if(!id.equals(deleting)){deleting=id;localStatus=col("delete_confirm",groupName());refresh();return;}
        boolean ok=smartMode()?profile.deleteSmart(id):profile.delete(id);chooseFirst();persist(ok,true);
    }
    private void membership(boolean add){
        if(!personal()||manualGroup()==null||chosen()==null||smartMode()||mode==Mode.TAGGED)return;
        deleting=null;persist(add?profile.addMedia(manual,selected):profile.removeMedia(manual,selected),mode!=Mode.ALL);
    }
    private void tag(boolean add){
        if(!personal()||chosen()==null)return;
        deleting=null;persist(profile.setTag(selected,tagEntry.getValue(),add),smartMode()||mode==Mode.TAGGED);
    }
    private void openShared(){
        if(!current())return;
        var m=personal()&&!smartMode()&&mode!=Mode.TAGGED?manualGroup():null;
        var row=chosen();desktop.openSharedCollections(this,m==null?null:m.name(),m==null?null:profile.mediaItems(m.id()),row==null?null:row.ref());
    }
    private void openBookmarks(){var row=chosen();if(row!=null&&row.ref().kind()==Kind.VIDEO)desktop.openVideoBookmarks(this,row.ref());}
    private Button button(Component label,int x,int y,int width,Runnable action){return addRenderableWidget(StudioUi.button(label,b->action.run()).bounds(x,y,width,18).build());}
    private EditBox field(Component label,int x,int y,int width,int max,String value){
        var box=addRenderableWidget(new EditBox(font,x,y,width,18,label));box.setMaxLength(max);box.setValue(value);box.setHint(label);return box;
    }
    @Override protected void init(){
        var viewport=UiViewport.fit(width,height,620,430,ClientUiConfig.scale());scale=viewport.scale();w=viewport.width();h=viewport.height();
        String q=search==null?"":search.getValue(),n=name==null?"":name.getValue(),r=rule==null?"":rule.getValue(),t=tagEntry==null?"":tagEntry.getValue();
        search=field(tr("search"),10,42,w-220,UnifiedMediaSearch.MAX_SEARCH,q);search.setResponder(input->queue(0));
        types=button(tr("kind_all"),w-204,42,96,()->{kind=kind==null?Kind.VIDEO:kind==Kind.VIDEO?Kind.AUDIO:null;queue(0);});
        button(grp("refresh"),w-102,42,92,()->queue(0));
        modes=button(col("mode.all"),10,66,110,this::cycleMode);
        prevGroup=button(Component.literal("‹"),126,66,32,()->cycleGroup(-1));nextGroup=button(Component.literal("›"),w-42,66,32,()->cycleGroup(1));
        for(int i=0;i<rows.length;i++){int index=i;rows[i]=button(Component.empty(),10,92+i*17,w-20,()->select(index));rows[i].setHeight(16);}
        backPage=button(Component.literal("‹"),10,232,40,()->queue(Math.max(0,offset-UnifiedMediaSearch.PAGE_SIZE)));
        nextPage=button(Component.literal("›"),w-50,232,40,()->queue(offset+UnifiedMediaSearch.PAGE_SIZE));
        name=field(col("name"),10,278,w-405,80,n);
        createManual=button(tr("create_manual"),w-390,278,105,()->create(false));
        createSmart=button(tr("create_smart"),w-279,278,105,()->create(true));
        rename=button(grp("save"),w-168,278,72,this::rename);
        delete=button(grp("delete"),w-90,278,80,this::delete);
        rule=field(tr("rule"),10,303,w-20,160,r);rule.setResponder(t0->{if(mode==Mode.TAGGED)queue(0);});
        tagEntry=field(tr("tag"),10,329,w-244,32,t);
        tagOn=button(tr("tag_add"),w-224,329,104,()->tag(true));tagOff=button(tr("tag_remove"),w-114,329,104,()->tag(false));
        add=button(col("collection_add"),10,355,(w-30)/2,()->membership(true));
        remove=button(col("collection_remove"),15+(w-30)/2,355,(w-30)/2,()->membership(false));
        shared=button(Component.translatable("sharedlists.custommusic.title"),10,380,(w-30)/2,this::openShared);
        bookmarks=button(Component.translatable("videobookmark.custommusic.title"),15+(w-30)/2,380,(w-30)/2,this::openBookmarks);
        button(Component.translatable("gui.back"),w-102,h-28,92,this::onClose);
        if(!initialized){initialized=true;profile=MediaCollectionProfile.current();chooseFirst();queue(0);}
        refresh();
    }
    @Override public void tick(){
        if(!current()){onClose();return;}checkProfile();long now=System.nanoTime();
        if(pending!=0&&now-sent>=DEADLINE){invalidate();networkStatus=col("timeout");}
        if(page!=null&&now-received>=FRESH)queue(offset);dispatch();refresh();
    }
    private void refresh(){
        if(modes==null)return;boolean p=personal(),live=fresh();var row=chosen();
        modes.active=p;modes.setMessage(mode==Mode.TAGGED?tr("tag_filter"):smartMode()?tr("smart"):col(mode==Mode.ALL?"mode.all":"mode.collections"));
        types.setMessage(tr(kind==null?"kind_all":kind==Kind.VIDEO?"video":"audio"));
        prevGroup.active=nextGroup.active=p&&mode!=Mode.TAGGED&&(smartMode()?smarts().size():manuals().size())>1;
        createManual.active=p&&manuals().size()<PersonalMediaCollections.MAX_COLLECTIONS;createSmart.active=p&&smarts().size()<PersonalMediaCollections.MAX_SMART;
        rename.active=delete.active=p&&group()!=null;delete.setMessage(deleting!=null?grp("confirm"):grp("delete"));
        shared.active=current();bookmarks.active=row!=null&&row.ref().kind()==Kind.VIDEO;tagOn.active=tagOff.active=p&&row!=null;boolean manualReady=p&&mode!=Mode.TAGGED&&!smartMode()&&row!=null&&manualGroup()!=null;
        boolean member=manualReady&&profile.mediaItems(manual).contains(row.ref());add.active=manualReady&&!member;remove.active=manualReady&&member;
        backPage.active=live&&offset>0;nextPage.active=live&&offset+UnifiedMediaSearch.PAGE_SIZE<page.total();
        for(int i=0;i<rows.length;i++){
            boolean present=live&&i<page.rows().size();rows[i].active=present;rows[i].visible=present;
            if(present){var v=page.rows().get(i);String text=(v.ref().equals(selected)?"● ":"")+tr(v.ref().kind()==Kind.VIDEO?"video":"audio").getString()+" · "+v.title();
                rows[i].setMessage(Component.literal(text));
                rows[i].setTooltip(Tooltip.create(Component.literal(v.title()).append(v.ownPublication()?Component.literal(" · ").append(tr("own")):Component.empty())));}
        }
    }
    private void line(GuiGraphics g,MediaReadoutTips tips,Component c,int x,int y,int width,int color){StudioUi.label(g,font,c,x,y,width,color);tips.line(c,x,y,width);}
    @Override public void render(GuiGraphics g,int mx,int my,float dt){
        refresh();int px=mx,py=my;mx=(int)(mx/scale);my=(int)(my/scale);var tips=new MediaReadoutTips(font,mx,my);
        StudioUi.background(g,width,height);g.pose().pushPose();try{
            g.pose().scale(scale,scale,1);StudioUi.frame(g,4,5,w-8,h-10);
            StudioUi.panel(g,6,38,w-12,48);StudioUi.panel(g,6,89,w-12,138);
            StudioUi.panel(g,6,250,w-12,148);
            line(g,tips,title,10,13,w-20,StudioUi.INK);line(g,tips,tr("scope"),10,27,w-20,StudioUi.MUTED);
            line(g,tips,mode==Mode.TAGGED?tr("rule"):groupName().isEmpty()?col("none"):col("selected",groupName()),163,71,w-210,StudioUi.COPPER);
            if(fresh())line(g,tips,tr("count",page.total(),page.total()==0?0:page.offset()+1,page.offset()+page.rows().size()),55,237,w-110,StudioUi.MUTED);
            else if(networkStatus!=null)line(g,tips,networkStatus,55,237,w-110,StudioUi.COPPER);
            var row=chosen();if(row!=null){
                line(g,tips,Component.literal(row.title()),10,253,w-20,StudioUi.INK);
                line(g,tips,tr("tags",personal()?String.join(", ",profile.tags(row.ref())):""),10,266,w-20,StudioUi.MUTED);
            }
            Component status=localStatus!=null?localStatus:!personal()?col("profile_unavailable"):tr("hint");line(g,tips,status,10,h-23,w-120,StudioUi.MUTED);
            for(var part:renderables)part.render(g,mx,my,dt);
        }finally{g.pose().popPose();}
        if(!tips.render(g,px,py))StudioUi.renderClippedTooltip(g,font,children(),mx,my,px,py,scale);
    }
    @Override public boolean mouseClicked(double x,double y,int b){boolean ok=super.mouseClicked(x/scale,y/scale,b);if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return ok;}
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/scale,y/scale,b);}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/scale,y/scale,b,dx/scale,dy/scale);}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x/scale,y/scale,dx,dy);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/scale,y/scale);}
    @Override public void onClose(){closed=true;invalidate();desktop.closeMediaSearch(this);}
    @Override public boolean isPauseScreen(){return false;}
}
