package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.network.chat.Component;
import java.util.*;

/** Catalog metadata is always requested from the authorized server. Collections/preferences are local IDs only. */
public final class MediaLibraryScreen extends Screen {
    private enum Mode { ALL,FAVORITES,COLLECTIONS,CONTINUE }
    private final Screen parent;
    private final DisplayEntity display;
    private final boolean enqueue;
    private MediaLibraryViewState requests;
    private MediaLibraryViewState.Layout layout;
    private PersonalMediaCollections profile;
    private Mode mode=Mode.ALL;
    private UUID selectedCollection,confirmDelete;
    private EditBox search,name;
    private String query="",nameDraft="";
    private MediaCatalogPayload page;
    private int offset;
    private long changed,pageReceived;
    private boolean debounce,contextLost,commandsReady;
    private List<UUID> requestedFilter;
    private Component catalogStatus,notice;
    private final Map<String,AbstractWidget> widgets=new HashMap<>();

    public MediaLibraryScreen(Screen parent,DisplayEntity display){this(parent,display,false);}
    public MediaLibraryScreen(Screen parent,DisplayEntity display,boolean enqueue){
        super(Component.translatable("shared.custommusic.library"));
        this.parent=parent;this.display=display;this.enqueue=enqueue;
    }
    private static Component tr(String key,Object... args){return Component.translatable("collections.custommusic."+key,args);}
    private static Component shared(String key){return Component.translatable("shared.custommusic."+key);}
    private MediaLibraryViewState.Context context(){
        var mc=Minecraft.getInstance();
        return new MediaLibraryViewState.Context(mc.level,mc.getConnection(),mc.player,
            mc.player==null?null:mc.player.containerMenu,display,display.id);
    }
    private boolean currentContext(){
        var mc=Minecraft.getInstance();
        if(contextLost||requests==null||!requests.current(context())||mc.screen!=this||mc.level==null||mc.player==null||
                display.getLevel()!=mc.level||display.isRemoved()||!mc.level.hasChunkAt(display.getBlockPos())||
                mc.level.getBlockEntity(display.getBlockPos())!=display||!display.canView(mc.player))return false;
        var menu=mc.player.containerMenu;
        return menu instanceof DisplayMenu m&&m.stillValid(mc.player)&&m.display()==display
            ||menu instanceof ProjectorMenu projector&&projector.stillValid(mc.player)&&projector.projector()==display
            ||menu instanceof CinemaControllerMenu cinema&&cinema.stillValid(mc.player)&&cinema.controller()!=null
                &&cinema.controller().target()==display&&cinema.controller().connected();
    }
    private boolean currentProfile(){return currentContext()&&profile!=null&&MediaCollectionProfile.current()==profile;}
    private boolean canCommand(){return currentContext()&&display.canSettings(minecraft.player)&&SharedVideoClient.canCommand(display);}

    public static void receive(MediaCatalogPayload data){
        if(Minecraft.getInstance().screen instanceof MediaLibraryScreen s)s.accept(data);
    }
    private void accept(MediaCatalogPayload data){
        if(!currentContext())return;
        var ticket=requests.accept(context(),data.device(),data.nonce());
        if(ticket==null)return; // Wrong screen, context, request, or duplicate reply.
        if(!Objects.equals(ticket.ids(),filterIds())){request(0);return;}
        if(!data.error().isEmpty()){
            page=null;catalogStatus=shared("error."+data.error());rebuild();return;
        }
        if(!MediaLibraryViewState.validPage(ticket,data.offset(),data.total(),data.entries().stream().map(MediaCatalogPayload.Entry::id).toList())){
            page=null;catalogStatus=shared("error.command");rebuild();return;
        }
        if(data.entries().isEmpty()&&data.total()>0&&data.offset()>=data.total()){
            request(MediaLibraryViewState.lastPage(data.total()));return; // Catalog shrank between pages.
        }
        page=data;pageReceived=SharedPlayback.now();offset=data.offset();catalogStatus=null;rebuild();
    }
    private List<UUID> filterIds(){
        if(mode==Mode.ALL)return null;
        if(profile==null)return List.of();
        return MediaLibraryViewState.filter(switch(mode){
            case ALL->null;
            case FAVORITES->profile.favorites();
            case COLLECTIONS->selectedCollection==null?List.of():profile.items(selectedCollection);
            case CONTINUE->profile.resumeAssets();
        });
    }
    private void invalidatePage(){
        requests.invalidate();page=null;catalogStatus=null;
    }
    private void loseContext(){
        if(contextLost)return;
        contextLost=true;invalidatePage();debounce=false;confirmDelete=null;commandsReady=false;
        profile=null;selectedCollection=null;mode=Mode.ALL;nameDraft="";if(name!=null)name.setValue("");
        catalogStatus=tr("context_lost");rebuild();
    }
    private void request(int requestedOffset){
        if(!currentContext()){loseContext();return;}
        invalidatePage();debounce=false;offset=Math.max(0,requestedOffset);
        requestedFilter=filterIds();
        var ticket=requests.begin(offset,requestedFilter,SharedPlayback.now());
        try{
            String encoded=LibraryBrowseQuery.encode(query,requestedFilter);
            SharedVideoNetwork.send(new SharedVideoNetwork.Request(display.getBlockPos(),display.id,new UUID(0,0),0,
                SharedVideoNetwork.LIBRARY,encoded,offset,ticket.nonce()));
        }catch(IllegalArgumentException invalid){
            requests.invalidate();catalogStatus=shared("error.command");
        }
        rebuild();
    }
    private void searchChanged(String value){
        query=value;offset=0;invalidatePage();changed=SharedPlayback.now();debounce=true;rebuild();
    }
    private void changeMode(Mode next){
        if(next==mode||!currentProfile()&&next!=Mode.ALL)return;
        mode=next;confirmDelete=null;request(0);
    }
    private List<PersonalMediaCollections.Collection> collections(){return profile==null?List.of():profile.collections();}
    private PersonalMediaCollections.Collection selected(){
        return collections().stream().filter(c->c.id().equals(selectedCollection)).findFirst().orElse(null);
    }
    private void syncSelectedName(){
        var c=selected();nameDraft=c==null?"":c.name();
        if(name!=null)name.setValue(nameDraft);
    }
    private void cycleCollection(int direction){
        if(!currentProfile())return;
        var list=collections();if(list.isEmpty())return;
        int i=0;for(int n=0;n<list.size();n++)if(list.get(n).id().equals(selectedCollection)){i=n;break;}
        selectedCollection=list.get(Math.floorMod(i+direction,list.size())).id();confirmDelete=null;
        syncSelectedName();request(0);
    }
    private boolean saveChange(boolean ok){
        if(!ok){notice=tr("operation_failed");return false;}
        notice=profile.save()?null:tr("save_failed");return true;
    }
    private void createCollection(){
        if(!currentProfile())return;
        UUID id=profile.create(nameDraft);
        if(saveChange(id!=null)){
            selectedCollection=id;confirmDelete=null;mode=Mode.COLLECTIONS;syncSelectedName();request(0);
        }else rebuild();
    }
    private void renameCollection(){
        if(!currentProfile()||selectedCollection==null)return;
        if(saveChange(profile.rename(selectedCollection,nameDraft)))syncSelectedName();
        rebuild();
    }
    private void confirmCollectionDelete(){
        if(!currentProfile()||confirmDelete==null||!confirmDelete.equals(selectedCollection))return;
        UUID target=confirmDelete;confirmDelete=null;
        if(saveChange(profile.delete(target))){
            selectedCollection=collections().isEmpty()?null:collections().getFirst().id();
            syncSelectedName();request(0);
        }else rebuild();
    }
    private boolean usableRow(MediaCatalogPayload source,UUID id){
        return currentContext()&&source!=null&&page==source&&!debounce&&!requests.waiting()
            &&!MediaLibraryViewState.pageExpired(pageReceived,SharedPlayback.now())
            &&(mode==Mode.ALL||currentProfile())&&Objects.equals(requestedFilter,filterIds())&&source.error().isEmpty()
            &&source.entries().stream().anyMatch(e->e.id().equals(id));
    }
    private void localRowChange(Mode affected,boolean ok){
        if(saveChange(ok)&&mode==affected)request(0);else rebuild();
    }
    private void favorite(MediaCatalogPayload source,UUID id){
        if(!usableRow(source,id)||!currentProfile())return;
        localRowChange(Mode.FAVORITES,profile.setFavorite(id,!profile.isFavorite(id)));
    }
    private void membership(MediaCatalogPayload source,UUID id,UUID collection){
        if(!usableRow(source,id)||!currentProfile()||collection==null||!collection.equals(selectedCollection))return;
        boolean present=profile.items(collection).contains(id);
        localRowChange(Mode.COLLECTIONS,present?profile.remove(collection,id):profile.add(collection,id));
    }
    private void forget(MediaCatalogPayload source,UUID id){
        if(!usableRow(source,id)||!currentProfile()||profile.position(id)<=0)return;
        profile.clearPosition(id);localRowChange(Mode.CONTINUE,true);
    }
    private void select(MediaCatalogPayload source,UUID id,boolean resume){
        if(!usableRow(source,id)||!currentContext())return;
        if(!display.canSettings(minecraft.player)||resume&&!display.allowed(minecraft.player)){notice=shared("error.permission");rebuild();return;}
        long position=resume&&currentProfile()?profile.position(id):0;
        if(resume&&(enqueue||position<=0))return;
        int action=resume?SharedVideoNetwork.RESUME_LIBRARY:enqueue?SharedVideoNetwork.ENQUEUE:SharedVideoNetwork.SOURCE;
        // Do not issue a second SEEK: explicit Resume is one server-validated
        // command; a queue selection never seeks or resumes.
        if(SharedVideoClient.command(display,action,"library:"+id,position))onClose();
        else {notice=shared("connecting");rebuild();}
    }

    @Override protected void init(){
        String focused=focusKey();
        int searchCursor=search==null?query.length():search.getCursorPosition();
        int nameCursor=name==null?nameDraft.length():name.getCursorPosition();
        boolean first=requests==null;
        if(first){
            requests=new MediaLibraryViewState(context());
            profile=MediaCollectionProfile.current();
            selectedCollection=collections().isEmpty()?null:collections().getFirst().id();syncSelectedName();
        }
        layout=MediaLibraryViewState.Layout.fit(width,height,ru.custommusic.ClientUiConfig.scale());
        int x=layout.x(),w=layout.contentWidth();
        search=new EditBox(font,x,56,w,20,Component.translatable("guide.custommusic.search"));
        search.setMaxLength(128);search.setValue(query);search.setHint(Component.translatable("guide.custommusic.search"));
        search.setCursorPosition(Math.min(searchCursor,query.length()));search.setResponder(this::searchChanged);
        name=new EditBox(font,x,104,w-280,20,tr("name"));
        name.setMaxLength(PersonalMediaCollections.MAX_NAME_LENGTH*2);name.setValue(nameDraft);name.setHint(tr("name"));
        name.setCursorPosition(Math.min(nameCursor,nameDraft.length()));name.setResponder(value->nameDraft=value);
        commandsReady=canCommand();rebuild(focused);
        if(!currentContext())loseContext();else if(first||page==null&&!requests.waiting()&&!debounce&&catalogStatus==null)request(offset);
    }
    private String focusKey(){
        var focused=getFocused();
        for(var e:widgets.entrySet())if(e.getValue()==focused)return e.getKey();
        return null;
    }
    private void rebuild(){rebuild(focusKey());}
    private <T extends AbstractWidget> T widget(String key,T widget){widgets.put(key,widget);return addRenderableWidget(widget);}
    private Button button(String key,Component label,Component tip,int x,int y,int w,int h,boolean enabled,Runnable action){
        var builder=StudioUi.button(label,b->action.run()).bounds(x,y,w,h);
        if(tip!=null)builder.tooltip(Tooltip.create(tip));
        Button button=widget(key,builder.build());button.active=enabled;return button;
    }
    private void rebuild(String focused){
        if(layout==null||search==null)return;
        int x=layout.x(),w=layout.contentWidth();
        clearWidgets();widgets.clear();
        boolean live=!contextLost&&currentContext(),personal=live&&profile!=null;
        int gap=4,bw=(w-3*gap)/4;
        for(Mode option:Mode.values()){
            String key="mode."+option.name().toLowerCase(Locale.ROOT);
            Component label=mode==option?Component.literal("● "+tr(key).getString()):tr(key);
            button(key,label,tr(key),x+option.ordinal()*(bw+gap),32,bw,20,live&&mode!=option&&(personal||option==Mode.ALL),()->changeMode(option));
        }
        search.setEditable(live);search.active=live;widget("search",search);
        var c=selected();
        button("prev_collection",Component.literal("◀"),tr("prev_collection"),x,80,32,20,personal&&collections().size()>1,()->cycleCollection(-1));
        Component collectionLabel=c==null?tr("none"):tr("selected",c.name());
        button("selected_collection",collectionLabel,collectionLabel,x+36,80,w-72,20,false,()->{});
        button("next_collection",Component.literal("▶"),tr("next_collection"),x+w-32,80,32,20,personal&&collections().size()>1,()->cycleCollection(1));
        if(confirmDelete!=null&&c!=null&&confirmDelete.equals(c.id())){
            button("confirm_delete",tr("confirm_delete"),tr("delete_confirm",c.name()),x+4,104,145,20,personal,this::confirmCollectionDelete);
            button("cancel_delete",Component.translatable("gui.cancel"),null,x+w-104,104,104,20,true,()->{confirmDelete=null;rebuild();});
        }else{
            name.setEditable(personal);name.active=personal;widget("name",name);
            button("create",tr("create"),null,x+w-276,104,74,20,personal&&collections().size()<PersonalMediaCollections.MAX_COLLECTIONS,this::createCollection);
            button("rename",tr("rename"),null,x+w-198,104,86,20,personal&&c!=null,this::renameCollection);
            button("delete",tr("delete"),tr("delete"),x+w-108,104,108,20,personal&&c!=null,()->{if(currentProfile()){confirmDelete=selectedCollection;rebuild();}});
        }
        MediaCatalogPayload visiblePage=page;
        if(live&&visiblePage!=null){
            for(int i=0;i<visiblePage.entries().size();i++){
                var entry=visiblePage.entries().get(i);UUID id=entry.id();int y=layout.rowY(i),right=x+w;
                long pos=personal?profile.position(id):0;
                int forgetX=right-52;right=forgetX-4;
                int resumeX=right-70;if(!enqueue)right=resumeX-4;
                int collectionX=right-90;right=collectionX-4;
                int favoriteX=right-74;right=favoriteX-4;
                button("select:"+id,Component.literal(entry.title()),Component.literal(entry.title()).append("\n").append(tr(enqueue?"enqueue_tip":"select_tip")),
                    x,y,right-x,18,commandsReady,()->select(visiblePage,id,false));
                String favoriteKey=personal&&profile.isFavorite(id)?"favorite_remove":"favorite_add";
                button("favorite:"+id,tr(favoriteKey),tr(favoriteKey),favoriteX,y,74,18,personal,()->favorite(visiblePage,id));
                UUID target=selectedCollection;boolean contains=personal&&c!=null&&profile.items(target).contains(id);
                String memberKey=contains?"collection_remove":"collection_add";
                button("member:"+id,tr(memberKey),c==null?tr("no_collection"):tr(memberKey),collectionX,y,90,18,personal&&c!=null,()->membership(visiblePage,id,target));
                if(!enqueue&&pos>0)button("resume:"+id,tr("resume"),tr("resume_tip",formatPosition(pos)),resumeX,y,70,18,
                    commandsReady&&display.allowed(minecraft.player),()->select(visiblePage,id,true));
                if(pos>0)button("forget:"+id,tr("forget"),tr("forget_tip"),forgetX,y,52,18,personal,()->forget(visiblePage,id));
            }
        }
        int fy=layout.footerY();
        boolean paged=live&&page!=null&&!requests.waiting()&&!debounce;
        button("previous",Component.literal("←"),null,x,fy,38,20,paged&&offset>0,()->request(Math.max(0,offset-MediaLibraryViewState.PAGE_SIZE)));
        button("next",Component.literal("→"),null,x+42,fy,38,20,paged&&offset+MediaLibraryViewState.PAGE_SIZE<page.total(),()->request(offset+MediaLibraryViewState.PAGE_SIZE));
        button("retry",tr("retry"),null,x+84,fy,78,20,live,()->request(offset));
        button("back",Component.translatable("gui.back"),null,x+w-88,fy,88,20,true,this::onClose);
        AbstractWidget nextFocus=focused==null?null:widgets.get(focused);
        if(nextFocus!=null&&nextFocus.active)setFocused(nextFocus);
        else if(focused!=null&&live)setFocused(search);
    }
    @Override public void tick(){
        if(!currentContext()){loseContext();return;}
        SharedVideoClient.observe(display);
        var model=MediaCollectionProfile.current();
        if(model!=profile){
            profile=model;mode=Mode.ALL;selectedCollection=collections().isEmpty()?null:collections().getFirst().id();confirmDelete=null;syncSelectedName();request(0);return;
        }
        if(selectedCollection!=null&&selected()==null){
            selectedCollection=collections().isEmpty()?null:collections().getFirst().id();confirmDelete=null;syncSelectedName();request(0);return;
        }
        long now=SharedPlayback.now();
        if(debounce&&now-changed>=250){request(0);return;}
        if(!debounce&&!Objects.equals(requestedFilter,filterIds())){request(0);return;}
        // Current server ACL/catalog may change while the screen is open.
        // Clear expired metadata/actions before requesting the same page.
        if(page!=null&&!debounce&&!requests.waiting()&&MediaLibraryViewState.pageExpired(pageReceived,now)){request(offset);return;}
        if(requests.timedOut(now)){requests.invalidate();catalogStatus=tr("timeout");rebuild();}
        boolean ready=canCommand();
        if(ready!=commandsReady){commandsReady=ready;rebuild();}
    }
    private static String formatPosition(long ms){long seconds=ms/1000;return String.format(Locale.ROOT,"%d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);}
    private void statusLine(GuiGraphics g,MediaReadoutTips tips,Component line,int y,int color){
        if(line==null)return;
        int x=layout.x(),w=layout.contentWidth();
        StudioUi.label(g,font,line,x,y,w,color);tips.line(line,x,y,w);
    }
    @Override public void render(GuiGraphics g,int mx,int my,float partial){
        if(!currentContext())loseContext();
        else if(page!=null&&!debounce&&!requests.waiting()&&MediaLibraryViewState.pageExpired(pageReceived,SharedPlayback.now()))request(offset);
        StudioUi.background(g,width,height);int px=mx,py=my;
        mx=(int)(mx/layout.scale());my=(int)(my/layout.scale());var tips=new MediaReadoutTips(font,mx,my);
        g.pose().pushPose();try{
            g.pose().scale(layout.scale(),layout.scale(),1);
            int x=layout.x(),w=layout.contentWidth();
            StudioUi.frame(g,x-6,6,w+12,layout.height()-12);
            StudioUi.panel(g,x-3,27,w+6,100);StudioUi.panel(g,x-3,127,w+6,layout.statusY()-130);
            StudioUi.centeredLabel(g,font,title,layout.width()/2,15,w-12,StudioUi.INK);tips.line(title,x+6,15,w-12);
            Component center=catalogStatus;
            if(center==null&&(debounce||requests.waiting()))center=tr("loading");
            if(center==null&&page!=null&&page.entries().isEmpty())center=mode==Mode.ALL&&query.isBlank()?shared("library_empty"):tr("empty");
            boolean populated=page!=null&&!page.entries().isEmpty();
            if(center!=null&&!populated)statusLine(g,tips,center,layout.rowY(1)+5,catalogStatus==null?StudioUi.MUTED:StudioUi.RED);
            if(confirmDelete!=null&&selected()!=null){
                Component prompt=tr("delete_confirm",selected().name());
                StudioUi.wrapLabel(g,font,prompt,x,layout.statusY(),w,3,StudioUi.COPPER);tips.wrap(prompt,x,layout.statusY(),w,3);
            }else{
                statusLine(g,tips,tr(enqueue?"queue_hint":"choose_hint"),layout.statusY(),StudioUi.MUTED);
                Component detail=notice!=null?notice:center!=null&&populated?center:profile==null&&!contextLost?tr("profile_unavailable"):
                    !commandsReady&&page!=null?(display.canSettings(minecraft.player)?shared("connecting"):shared("error.permission")):null;
                statusLine(g,tips,detail,layout.statusY()+12,notice!=null||catalogStatus!=null&&populated?StudioUi.RED:StudioUi.MUTED);
            }
            if(page!=null){
                int first=page.total()==0?0:offset+1,last=offset+page.entries().size();
                int cx=x+162+(w-162-88)/2;
                StudioUi.centeredLabel(g,font,Component.literal(first+"–"+last+" / "+page.total()),cx,layout.footerY()+6,Math.max(20,w-258),StudioUi.MUTED);
            }
            for(var widget:renderables)widget.render(g,mx,my,partial);
        }finally{g.pose().popPose();}
        if(!tips.render(g,px,py))StudioUi.renderClippedTooltip(g,font,children(),mx,my,px,py,layout.scale());
    }
    @Override public boolean mouseClicked(double x,double y,int b){return super.mouseClicked(x/layout.scale(),y/layout.scale(),b);}
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){return super.mouseScrolled(x/layout.scale(),y/layout.scale(),dx,dy);}
    @Override public void removed(){if(requests!=null)requests.invalidate();page=null;debounce=false;super.removed();}
    @Override public void onClose(){boolean valid=currentContext();if(requests!=null)requests.invalidate();page=null;debounce=false;minecraft.setScreen(valid?parent:null);}
    @Override public boolean isPauseScreen(){return false;}
}
