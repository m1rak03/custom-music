package ru.custommusic.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.*;
import ru.custommusic.NamedOutputGroupNetwork.*;

/** Private groups of currently reachable and controllable wired outputs. The server owns every mutation. */
public final class NamedOutputGroupScreen extends Screen {
    private static final long FRESH_MS=55_000;
    private static final int MAX_GROUPS=16,MAX_OUTPUTS=256;
    private static final MediaNetworkMapViewState.Throttle THROTTLE=new MediaNetworkMapViewState.Throttle();
    private final ComputerScreen desktop;
    private final ComputerMenu menu;
    private final ComputerEntity computer;
    private final UUID device;
    private final NamedOutputGroupViewState view=new NamedOutputGroupViewState();
    private final Map<String,AbstractWidget> controls=new LinkedHashMap<>();
    private MediaNetworkMapViewState session;
    private NamedOutputGroupViewState.Layout layout;
    private Snapshot snapshot;
    private Map<Integer,Output> outputs=Map.of();
    private Map<Integer,SpeakerEntity> zoneOutputs=Map.of();
    private boolean listening,acoustics;
    private final BookUi bookUi=new BookUi();
    private EditBox nameBox;
    private Button save;
    private Component notice;
    private int groupPage,outputPage;
    private long sentAt;
    private boolean queued,closed,mutation;

    NamedOutputGroupScreen(ComputerScreen desktop,ComputerMenu menu,ComputerEntity computer){
        super(tr("title"));this.desktop=desktop;this.menu=menu;this.computer=computer;device=computer.id;
    }
    static Component tr(String key,Object... args){return Component.translatable("groups.custommusic."+key,args);}
    private MediaNetworkMapViewState.Scope scope(){
        var mc=Minecraft.getInstance();
        return new MediaNetworkMapViewState.Scope(mc.level,mc.getConnection(),mc.player,mc.player==null?null:mc.player.containerMenu,
                mc.screen,computer,menu.pos,device,menu.containerId);
    }
    private boolean current(){
        var mc=Minecraft.getInstance();
        return !closed&&view.contextCurrent(computer.powered)&&session!=null&&session.current(scope())&&mc.screen==desktop&&desktop.isOutputGroupsActive(this)
                &&mc.level!=null&&mc.player!=null&&mc.level.hasChunkAt(menu.pos)&&computer.getLevel()==mc.level
                &&!computer.isRemoved()&&device.equals(computer.id)&&mc.level.getBlockEntity(menu.pos)==computer
                &&menu.computer()==computer&&menu.stillValid(mc.player)&&computer.canView(mc.player)&&computer.allowed(mc.player);
    }
    private boolean live(Snapshot value){
        return value!=null&&value.token()!=0&&snapshot==value&&current()&&!queued&&!session.waiting()&&SharedPlayback.now()-sentAt<FRESH_MS;
    }
    public static void receive(Snapshot value){
        if(Minecraft.getInstance().screen instanceof ComputerScreen desktop)desktop.outputGroupReply(value);
    }
    void accept(Snapshot value){
        if(!current()){loseContext();return;}
        long now=SharedPlayback.now();
        if(!session.accept(scope(),value.pos(),value.device(),value.menuId(),value.nonce(),now)){
            if(session.timedOut(now))timeout();
            return;
        }
        clearSnapshot();
        if(!validSnapshot(value)){notice=tr("error");rebuild();return;}
        snapshot=value;outputs=new LinkedHashMap<>();for(var output:value.outputs())outputs.put(output.handle(),output);
        // Capture only loaded speaker objects from this exact authorized projection.
        // A later replacement at the same coordinates does not inherit focus.
        var speakers=new LinkedHashMap<Integer,SpeakerEntity>();var level=Minecraft.getInstance().level;
        for(var output:value.outputs())if(output.kind()==Kind.SPEAKER){
            var pos=menu.pos.offset(output.x(),output.y(),output.z());
            if(level!=null&&level.hasChunkAt(pos)&&level.getBlockEntity(pos) instanceof SpeakerEntity speaker&&!speaker.isRemoved()&&speaker.equipment().emits())speakers.put(output.handle(),speaker);
        }
        zoneOutputs=Map.copyOf(speakers);
        view.bind(value,value.groups().stream().map(Group::id).toList());
        groupPage=Math.clamp(groupPage,0,MediaNetworkMapViewState.lastPage(value.groups().size(),layout.rows()));
        notice=switch(value.result()){
            case READY -> null;
            case OK -> mutation?tr("ok"):null;
            case PARTIAL -> mutation?tr("partial"):null;
            case STALE -> tr("stale");
            case INVALID -> tr("invalid");
            case LIMIT -> tr("limit");
            case UNAVAILABLE -> tr("unavailable");
        };
        mutation=false;rebuild();
    }
    static boolean validSnapshot(Snapshot s){
        if(s==null||s.result()==null||s.outputs()==null||s.groups()==null||s.revision()<0||s.outputs().size()>MAX_OUTPUTS||s.groups().size()>MAX_GROUPS
                ||s.token()==0&&(s.result()!=Result.UNAVAILABLE||!s.outputs().isEmpty()||!s.groups().isEmpty()))return false;
        Map<Integer,Kind> handles=new HashMap<>();Set<UUID> ids=new HashSet<>();Set<String> names=new HashSet<>();Set<List<Integer>> positions=new HashSet<>();
        for(var o:s.outputs())if(o==null||o.handle()<=0||o.kind()==null||Math.abs((long)o.x())>64||Math.abs((long)o.y())>64||Math.abs((long)o.z())>64
                ||handles.putIfAbsent(o.handle(),o.kind())!=null||!positions.add(List.of(o.x(),o.y(),o.z())))return false;
        for(var group:s.groups()){
            if(group==null||group.id()==null||!ids.add(group.id())||group.name()==null||group.name().isBlank()
                    ||!NamedOutputGroupViewState.safeName(group.name())||!NamedOutputGroupViewState.nonblank(group.name())||!names.add(group.name().toLowerCase(Locale.ROOT))
                    ||group.members()==null||group.members().size()>NamedOutputGroupViewState.MAX_MEMBERS)return false;
            Set<Integer> own=new HashSet<>();
            for(var member:group.members()){
                if(member==null||member.handle()<=0||member.kind()==null||!own.add(member.handle()))return false;
                Kind known=handles.putIfAbsent(member.handle(),member.kind());if(known!=null&&known!=member.kind())return false;
            }
        }
        return true;
    }
    private void clearSnapshot(){
        bookUi.stop();
        snapshot=null;outputs=Map.of();zoneOutputs=Map.of();view.clear();outputPage=0;
    }
    private void loseContext(){
        if(view.contextLost())return;
        view.loseContext();queued=false;if(session!=null)session.invalidate();clearSnapshot();notice=tr("context_lost");rebuild();
    }
    private void timeout(){
        session.invalidate();queued=false;clearSnapshot();notice=tr("timeout");rebuild();
    }
    private void request(){
        if(!current()){loseContext();return;}
        if(session.waiting())return;
        session.invalidate();clearSnapshot();mutation=false;queued=true;notice=null;rebuild();sendQueued();
    }
    private void sendQueued(){
        if(!queued||!current())return;
        long now=SharedPlayback.now();
        if(!THROTTLE.acquire(now))return;
        queued=false;sentAt=now;var ticket=session.begin(now);
        try{NamedOutputGroupNetwork.send(new Request(menu.pos,device,menu.containerId,ticket.nonce()));}
        catch(RuntimeException ignored){session.invalidate();notice=tr("error");}
        rebuild();
    }
    private Group selected(){
        if(snapshot==null||view.selected()==null)return null;
        for(var g:snapshot.groups())if(g.id().equals(view.selected()))return g;
        return null;
    }
    private static Component zone(String key,Object...args){return Component.translatable("zone.custommusic."+key,args);}
    private boolean visibleZone(Group group){
        return group!=null&&group.members().stream().anyMatch(member->member.kind()==Kind.SPEAKER&&zoneOutputs.containsKey(member.handle()));
    }
    private void focusZone(Snapshot source,Group group){
        if(!listening||!live(source)||group==null||selected()!=group)return;
        var groups=source.groups().stream().map(row->row.members().stream()
            .filter(member->member.kind()==Kind.SPEAKER).map(Member::handle).toList()).toList();
        var selection=ZoneGroupProjection.resolve(zoneOutputs,groups,source.groups().indexOf(group));
        notice=selection!=null&&LocalZoneAudio.select(computer,group.id(),selection.available(),selection.focused())?zone("applied"):zone("no_visible");rebuild();
    }
    private void clearZone(){if(!listening||!current())return;LocalZoneAudio.clear();notice=zone("cleared");rebuild();}
    private void cycleZoneSetting(net.neoforged.neoforge.common.ModConfigSpec.IntValue value,int...choices){
        if(!listening||!current()||!LocalZoneConfig.SPEC.isLoaded())return;
        int previous=LocalZoneConfig.value(value),next=choices[0];
        for(int i=0;i<choices.length;i++)if(choices[i]==previous){next=choices[(i+1)%choices.length];break;}
        try{value.set(next);LocalZoneConfig.SPEC.save();notice=null;if(value==LocalZoneConfig.OUTSIDE_PERCENT)LocalZoneAudio.refreshFloor();}
        catch(RuntimeException failure){try{value.set(previous);}catch(RuntimeException ignored){}notice=zone("save_error");}
        rebuild();
    }
    private void cycleProfile(){
        if(!listening||!acoustics||!current()||!LocalZoneConfig.SPEC.isLoaded())return;
        var before=LocalZoneConfig.profile();var choices=AcousticZoneProfile.Preset.values();
        try{LocalZoneConfig.PROFILE.set(choices[(before.ordinal()+1)%choices.length]);LocalZoneConfig.SPEC.save();notice=null;}
        catch(RuntimeException failure){try{LocalZoneConfig.PROFILE.set(before);}catch(RuntimeException ignored){}notice=zone("save_error");}
        rebuild();
    }
    private static String signed(int value){return (value>0?"+":"")+value;}
    private Set<Integer> members(Group group){
        if(group==null)return Set.of();
        var result=new HashSet<Integer>();for(var member:group.members())result.add(member.handle());return result;
    }
    private List<Integer> unknown(Group group){
        if(group==null)return List.of();
        return group.members().stream().map(Member::handle).filter(h->!outputs.containsKey(h)).toList();
    }
    private List<Output> candidates(Group group){
        Set<Integer> already=members(group);
        return outputs.values().stream().filter(o->!already.contains(o.handle())).toList();
    }
    private List<Output> listed(){
        var group=selected();return switch(view.edit()){
            case CREATE -> candidates(null);
            case ADD -> candidates(group);
            default -> {
                var ids=members(group);
                yield outputs.values().stream().filter(o->ids.contains(o.handle())).toList();
            }
        };
    }
    private void start(Snapshot source,NamedOutputGroupViewState.Edit edit){
        if(!live(source))return;
        var group=selected();
        List<Integer> allowed=switch(edit){
            case CREATE -> candidates(null).stream().map(Output::handle).toList();
            case ADD -> candidates(group).stream().map(Output::handle).toList();
            case REMOVE -> group==null?List.of():group.members().stream().map(Member::handle).toList();
            default -> List.of();
        };
        int max=switch(edit){
            case CREATE,REMOVE -> NamedOutputGroupViewState.MAX_MEMBERS;
            case ADD -> group==null?0:NamedOutputGroupViewState.MAX_MEMBERS-group.members().size();
            default -> 0;
        };
        if(view.start(source,edit,allowed,max,edit==NamedOutputGroupViewState.Edit.RENAME&&group!=null?group.name():"")){
            outputPage=0;notice=null;rebuild(null);
            if(nameBox!=null)setFocused(nameBox);
        }
    }
    private void cancel(){
        view.cancel();outputPage=0;notice=null;rebuild(null);
    }
    private void save(Snapshot source){
        if(!live(source)||!view.ready(source))return;
        long now=SharedPlayback.now();
        if(!THROTTLE.acquire(now)){notice=tr("wait");return;}
        Operation operation=Operation.valueOf(view.edit().name());
        UUID group=operation==Operation.CREATE?null:view.selected();
        String name=operation==Operation.CREATE||operation==Operation.RENAME?view.name(source):"";
        var handles=view.handles(source);
        var ticket=session.begin(now);
        var intent=new Intent(menu.pos,device,menu.containerId,ticket.nonce(),source.token(),source.revision(),operation,group,name,handles);
        LocalZoneAudio.clearFor(computer); // Groups edited: require a fresh explicit local selection.
        mutation=true;queued=false;sentAt=now;clearSnapshot();notice=null;rebuild();
        try{NamedOutputGroupNetwork.send(intent);}
        catch(RuntimeException ignored){session.invalidate();notice=tr("error");rebuild();}
    }
    @Override protected void init(){
        boolean first=session==null;
        if(first)session=new MediaNetworkMapViewState(scope());
        String focus=focusKey();layout=NamedOutputGroupViewState.Layout.fit(width,height,ru.custommusic.ClientUiConfig.scale());rebuild(focus);
        if(!current())loseContext();else if(first)request();
    }
    private String focusKey(){
        var field=getFocused();
        for(var e:controls.entrySet())if(e.getValue()==field)return e.getKey();
        return null;
    }
    private <T extends AbstractWidget>T widget(String key,T value){controls.put(key,value);return addRenderableWidget(value);}
    private Button button(String key,Component text,int x,int y,int width,int height,boolean active,Runnable action){
        var b=widget(key,StudioUi.button(text,w->action.run()).bounds(x,y,width,height).tooltip(Tooltip.create(text)).build());
        b.active=active;return b;
    }
    private void rebuild(){rebuild(focusKey());}
    private void rebuild(String focus){
        if(layout==null)return;
        clearWidgets();controls.clear();nameBox=null;save=null;
        if(bookUi.shown){bookUi.controls(focus);return;}
        var source=snapshot;boolean ready=live(source),editing=view.edit()!=NamedOutputGroupViewState.Edit.NONE;
        int x=layout.x(),w=layout.content(),left=layout.leftWidth(),rx=layout.rightX(),rw=layout.rightWidth(),rows=layout.rows();
        button("listening",zone(listening?"manage":"open"),x+w-302,4,146,20,current()&&!editing,()->{if(current()){listening=!listening;acoustics=false;notice=null;rebuild();}});
        var list=source==null?List.<Group>of():source.groups();
        groupPage=Math.clamp(groupPage,0,MediaNetworkMapViewState.lastPage(list.size(),rows));
        for(int i=0;i<rows&&groupPage*rows+i<list.size();i++){
            var group=list.get(groupPage*rows+i);
            String label=(group.id().equals(view.selected())?"● ":"")+group.name()+" · "+group.members().size();
            button("group:"+group.id(),Component.literal(label),x+5,layout.rowY(i),left-10,18,ready&&!editing,
                    ()->{if(live(source)&&view.pick(source,group.id())){outputPage=0;notice=null;rebuild();}});
        }
        var group=selected();var shown=listed();var unavailable=unknown(group);
        boolean selectable=view.edit()==NamedOutputGroupViewState.Edit.CREATE||view.edit()==NamedOutputGroupViewState.Edit.ADD||view.edit()==NamedOutputGroupViewState.Edit.REMOVE;
        boolean aggregate=!unavailable.isEmpty()&&view.edit()!=NamedOutputGroupViewState.Edit.CREATE&&view.edit()!=NamedOutputGroupViewState.Edit.ADD;
        int rightTotal=shown.size()+(aggregate?1:0);
        outputPage=Math.clamp(outputPage,0,MediaNetworkMapViewState.lastPage(rightTotal,rows));
        var chosen=view.handles(source);
        for(int i=0;i<rows&&outputPage*rows+i<rightTotal;i++){
            int index=outputPage*rows+i,y=layout.rowY(i);
            if(index==shown.size()){
                boolean all=chosen.containsAll(unavailable);
                Component label=tr("hidden_count",unavailable.size());
                if(view.edit()==NamedOutputGroupViewState.Edit.REMOVE){
                    button("hidden",Component.literal((all?"☑ ":"☐ ")+label.getString()),rx+5,y,rw-10,18,ready,
                            ()->{if(!live(source))return;if(all){for(int h:unavailable)view.toggle(source,h);}else view.selectAll(source,unavailable);rebuild();});
                }else button("hidden",label,rx+5,y,rw-10,18,false,()->{});
                continue;
            }
            var output=shown.get(index);
            Component label=tr("output",tr("kind."+output.kind().name().toLowerCase(Locale.ROOT)),output.x(),output.y(),output.z(),
                    tr(output.enabled()?"on":"off"));
            if(selectable)label=Component.literal((chosen.contains(output.handle())?"☑ ":"☐ ")+label.getString());
            button("member:"+output.handle(),label,rx+5,y,rw-10,18,ready&&selectable,
                    ()->{if(live(source)&&view.toggle(source,output.handle()))rebuild();});
        }
        int py=layout.pagesY();
        button("group-prev",Component.literal("←"),x+5,py,35,18,ready&&groupPage>0,()->{groupPage--;rebuild();});
        button("group-next",Component.literal("→"),x+left-40,py,35,18,ready&&groupPage<MediaNetworkMapViewState.lastPage(list.size(),rows),()->{groupPage++;rebuild();});
        button("member-prev",Component.literal("←"),rx+5,py,35,18,ready&&outputPage>0,()->{outputPage--;rebuild();});
        button("member-next",Component.literal("→"),rx+rw-40,py,35,18,ready&&outputPage<MediaNetworkMapViewState.lastPage(rightTotal,rows),()->{outputPage++;rebuild();});
        int ey=layout.editorY(),ay=layout.actionsY();
        if(listening&&!editing){
            int half=(w-4)/2,third=(w-8)/3;
            boolean settings=current()&&LocalZoneConfig.SPEC.isLoaded();
            if(acoustics){
                var preset=LocalZoneConfig.profile();var offsets=LocalZoneConfig.offsets();boolean custom=settings&&preset==AcousticZoneProfile.Preset.CUSTOM;
                button("preset",zone("profile",zone("preset."+preset.name().toLowerCase(Locale.ROOT))),x,ey,third,20,settings,this::cycleProfile);
                button("book",zone("book_title"),x+third+4,ey,third,20,settings,bookUi::open);
                button("zone_back",zone("zone_back"),x+2*(third+4),ey,w-2*(third+4),20,current(),()->{acoustics=false;notice=null;rebuild();});
                button("profile_bass",zone("bass_offset",signed(offsets.bass())),x,ay,third,20,custom,()->cycleZoneSetting(LocalZoneConfig.CUSTOM_BASS,-6,-4,-2,0,2,4,6));
                button("profile_mid",zone("mid_offset",signed(offsets.mid())),x+third+4,ay,third,20,custom,()->cycleZoneSetting(LocalZoneConfig.CUSTOM_MID,-6,-4,-2,0,2,4,6));
                button("profile_treble",zone("treble_offset",signed(offsets.treble())),x+2*(third+4),ay,w-2*(third+4),20,custom,()->cycleZoneSetting(LocalZoneConfig.CUSTOM_TREBLE,-6,-4,-2,0,2,4,6));
            }else{
                button("focus_zone",zone("focus"),x,ey,half,20,ready&&visibleZone(group),()->focusZone(source,group));
                button("clear_zone",zone("clear"),x+half+4,ey,w-half-4,20,current()&&LocalZoneAudio.hasFocus(),this::clearZone);
                button("fade_zone",zone("fade",LocalZoneConfig.value(LocalZoneConfig.FADE_MS)),x,ay,third,20,settings,()->cycleZoneSetting(LocalZoneConfig.FADE_MS,300,600,1200));
                button("outside_zone",zone("outside",LocalZoneConfig.value(LocalZoneConfig.OUTSIDE_PERCENT)+"%"),x+third+4,ay,third,20,settings,()->cycleZoneSetting(LocalZoneConfig.OUTSIDE_PERCENT,0,25,50,75,100));
                button("acoustics",zone("acoustics"),x+2*(third+4),ay,w-2*(third+4),20,current(),()->{acoustics=true;notice=null;rebuild();});
            }
        }else if(editing){
            if(view.edit()==NamedOutputGroupViewState.Edit.CREATE||view.edit()==NamedOutputGroupViewState.Edit.RENAME){
                nameBox=new EditBox(font,x,ey,Math.max(120,w/2),20,tr("name"));
                nameBox.setMaxLength(NamedOutputGroupViewState.MAX_NAME);nameBox.setValue(view.rawName(source));nameBox.setHint(tr("name"));
                nameBox.setFilter(NamedOutputGroupViewState::safeName);
                nameBox.setResponder(v->{if(live(source)){view.name(source,v);if(save!=null)save.active=view.ready(source);}});
                widget("name",nameBox);
            }
            button("cancel",tr("cancel"),x+w-188,ay,90,20,true,this::cancel);
            save=button("save",tr(switch(view.edit()){case DELETE,ENABLE,DISABLE->"confirm";default->"save";}),
                    x+w-94,ay,94,20,ready&&view.ready(source),()->save(source));
        }else{
            var edits=List.of(NamedOutputGroupViewState.Edit.CREATE,NamedOutputGroupViewState.Edit.RENAME,
                    NamedOutputGroupViewState.Edit.ADD,NamedOutputGroupViewState.Edit.REMOVE,NamedOutputGroupViewState.Edit.DELETE,
                    NamedOutputGroupViewState.Edit.ENABLE,NamedOutputGroupViewState.Edit.DISABLE);
            int cell=(w-24)/7;
            for(int i=0;i<edits.size();i++){
                var edit=edits.get(i);
                boolean enabled=ready&&switch(edit){
                    case CREATE -> list.size()<MAX_GROUPS;
                    case RENAME,DELETE -> group!=null;
                    case ADD -> group!=null&&group.members().size()<NamedOutputGroupViewState.MAX_MEMBERS&&!candidates(group).isEmpty();
                    case REMOVE -> group!=null&&!group.members().isEmpty();
                    case ENABLE,DISABLE -> group!=null&&shown.stream().anyMatch(o->o.enabled()!=(edit==NamedOutputGroupViewState.Edit.ENABLE));
                    default -> false;
                };
                button("edit:"+edit,tr(edit.name().toLowerCase(Locale.ROOT)),x+i*(cell+4),ay,i==6?w-6*(cell+4):cell,20,enabled,()->start(source,edit));
            }
        }
        button("announcements",AnnouncementSelectionScreen.tr("title"),x+w-251,layout.footerY(),156,20,current()&&!editing&&computer.canSettings(Minecraft.getInstance().player),()->desktop.openAnnouncement(this));
        button("templates",NetworkTemplateScreen.tr("title"),x+w-152,4,152,20,current()&&!editing&&computer.canSettings(Minecraft.getInstance().player),()->desktop.openNetworkTemplates(this));
        button("refresh",tr("refresh"),x,layout.footerY(),108,20,current()&&!queued&&!session.waiting(),this::request);
        button("back",Component.translatable("gui.back"),x+w-90,layout.footerY(),90,20,true,this::onClose);
        var restored=focus==null?null:controls.get(focus);
        if(restored!=null&&restored.active)setFocused(restored);
    }
    @Override public void tick(){
        if(!current()){loseContext();return;}
        if(queued){sendQueued();return;}
        long now=SharedPlayback.now();
        if(session.timedOut(now)){timeout();return;}
        if(snapshot!=null&&now-sentAt>=FRESH_MS){
            clearSnapshot();notice=tr("expired");rebuild();
        }
    }
    private void text(GuiGraphics gui,Component text,int x,int y,int max,int color){
        gui.drawString(font,font.plainSubstrByWidth(text.getString(),Math.max(1,max)),x,y,color,false);
    }
    @Override public void render(GuiGraphics gui,int mouseX,int mouseY,float partial){
        tick();
        StudioUi.background(gui,width,height);
        gui.pose().pushPose();gui.pose().scale(layout.scale(),layout.scale(),1);
        int mx=(int)(mouseX/layout.scale()),my=(int)(mouseY/layout.scale());
        int x=layout.x(),w=layout.content(),rx=layout.rightX(),rw=layout.rightWidth(),left=layout.leftWidth();
        if(bookUi.shown){bookUi.draw(gui,mx,my,partial);gui.pose().popPose();return;}
        text(gui,title,x,7,w-314,StudioUi.INK);
        gui.drawWordWrap(font,tr("scope"),x,30,w,StudioUi.MUTED);
        int top=layout.panelTop(),bottom=layout.pagesY()+22;
        StudioUi.panel(gui,x,top,left,bottom-top);StudioUi.panel(gui,rx,top,rw,bottom-top);
        text(gui,tr("groups"),x+6,top+6,left-12,StudioUi.INK);
        text(gui,tr(view.edit()==NamedOutputGroupViewState.Edit.CREATE||view.edit()==NamedOutputGroupViewState.Edit.ADD?"available":"members"),rx+6,top+6,rw-12,StudioUi.INK);
        var group=selected();boolean ready=live(snapshot);
        if(ready){
            if(snapshot.groups().isEmpty())text(gui,tr("empty"),x+6,layout.rowY(0)+5,left-12,StudioUi.MUTED);
            if(view.edit()==NamedOutputGroupViewState.Edit.CREATE||view.edit()==NamedOutputGroupViewState.Edit.ADD){
                if(listed().isEmpty())text(gui,tr("no_outputs"),rx+6,layout.rowY(0)+5,rw-12,StudioUi.MUTED);
            }else if(group==null)text(gui,tr("select"),rx+6,layout.rowY(0)+5,rw-12,StudioUi.MUTED);
            else if(group.members().isEmpty())text(gui,tr("no_members"),rx+6,layout.rowY(0)+5,rw-12,StudioUi.MUTED);
            text(gui,tr("page",groupPage+1,MediaNetworkMapViewState.lastPage(snapshot.groups().size(),layout.rows())+1),x+43,layout.pagesY()+5,left-86,StudioUi.MUTED);
            int n=listed().size()+(!unknown(group).isEmpty()&&view.edit()!=NamedOutputGroupViewState.Edit.CREATE&&view.edit()!=NamedOutputGroupViewState.Edit.ADD?1:0);
            text(gui,tr("page",outputPage+1,MediaNetworkMapViewState.lastPage(n,layout.rows())+1),rx+43,layout.pagesY()+5,rw-86,StudioUi.MUTED);
            Component prompt=switch(view.edit()){
                case NONE -> group==null?tr("select"):tr("selected",group.name(),group.members().size());
                case CREATE,RENAME -> tr("edit_name");
                case ADD,REMOVE -> tr("chosen",view.handles(snapshot).size());
                case DELETE -> tr("confirm_delete");
                case ENABLE -> tr("confirm_enable");
                case DISABLE -> tr("confirm_disable");
            };
            if(!listening){
                if(nameBox!=null)text(gui,prompt,x+w/2+8,layout.editorY()+6,w/2-8,StudioUi.MUTED);
                else text(gui,prompt,x,layout.editorY()+6,w,StudioUi.MUTED);
            }
            text(gui,tr("expires",Math.max(0,(FRESH_MS-(SharedPlayback.now()-sentAt)+999)/1000)),x+112,layout.footerY()+6,w-370,StudioUi.MUTED);
        }
        Component status=notice;
        if(status==null&&(queued||session.waiting()))status=tr(mutation?"saving":"loading");
        if(listening){
            boolean selectedHere=group!=null&&LocalZoneAudio.focusedGroup(computer,group.id());
            text(gui,zone(selectedHere?"selected_active":LocalZoneAudio.hasFocus()?"active":"inactive"),x,layout.statusY(),w,StudioUi.GREEN);
            var lines=font.split(zone(acoustics?"acoustic_scope":"scope"),w);
            for(int i=0;i<Math.min(2,lines.size());i++)gui.drawString(font,lines.get(i),x,layout.statusY()+12+i*9,StudioUi.MUTED,false);
            if(status!=null)text(gui,status,x,layout.statusY()+33,w,StudioUi.INK);
        }else if(status!=null)gui.drawWordWrap(font,status,x,layout.statusY(),w,notice==null?StudioUi.MUTED:StudioUi.INK);
        for(var widget:renderables)widget.render(gui,mx,my,partial);
        for(var widget:controls.values()){
            if(widget instanceof Button&&widget.isMouseOver(mx,my)&&font.width(widget.getMessage())>widget.getWidth()-6){
                gui.renderTooltip(font,widget.getMessage(),mx,my);break;
            }
        }
        gui.pose().popPose();
    }
    @Override public boolean mouseClicked(double x,double y,int b){boolean ok=super.mouseClicked(x/layout.scale(),y/layout.scale(),b);if(getFocused()!=null&&!children().contains(getFocused()))setFocused(null);return ok;}
    @Override public boolean mouseReleased(double x,double y,int b){return super.mouseReleased(x/layout.scale(),y/layout.scale(),b);}
    @Override public void mouseMoved(double x,double y){super.mouseMoved(x/layout.scale(),y/layout.scale());}
    @Override public boolean mouseDragged(double x,double y,int b,double dx,double dy){return super.mouseDragged(x/layout.scale(),y/layout.scale(),b,dx/layout.scale(),dy/layout.scale());}
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy){
        return super.mouseScrolled(x/layout.scale(),y/layout.scale(),dx,dy);
    }
    @Override public boolean keyPressed(int key,int scan,int mods){
        if(bookUi.shown&&key==GLFW.GLFW_KEY_F5&&current()){bookUi.reload();rebuild();return true;}
        if(key==GLFW.GLFW_KEY_F5&&current()&&!queued&&!session.waiting()){request();return true;}
        if(key==GLFW.GLFW_KEY_ENTER&&view.edit()!=NamedOutputGroupViewState.Edit.NONE&&(getFocused()==save||getFocused()==nameBox)){
            // Destructive/batch operations require focus on their explicit confirm button, never generic Enter.
            if(view.edit()==NamedOutputGroupViewState.Edit.CREATE||view.edit()==NamedOutputGroupViewState.Edit.RENAME){save(snapshot);return true;}
        }
        return super.keyPressed(key,scan,mods);
    }
    @Override public void onClose(){
        if(bookUi.shown){if(bookUi.deleting())bookUi.gate.cancel();else bookUi.close();rebuild();return;}
        if(listening&&acoustics&&current()){acoustics=false;notice=null;rebuild();return;}
        if(listening&&current()){listening=false;notice=null;rebuild();return;}
        if(view.edit()!=NamedOutputGroupViewState.Edit.NONE&&current()){cancel();return;}
        desktop.closeOutputGroups(this);
    }
    @Override public void removed(){closed=true;queued=false;if(session!=null)session.invalidate();view.loseContext();clearSnapshot();super.removed();}
    /** This panel projects local profile data only. It never writes to the group network. */
    private final class BookUi {
        final ZoneProfiles.DeleteGate gate=new ZoneProfiles.DeleteGate();
        ZoneProfiles.Store store;
        ZoneProfiles.Book book;
        boolean shown,previewing;
        int idx=-1,page;
        String draft="";
        Component note;

        void stop(){if(previewing){LocalZoneAudio.endPreview();previewing=false;}}
        void close(){stop();gate.cancel();shown=false;idx=-1;page=0;draft="";book=null;note=null;}
        void open(){if(!listening||!acoustics||!current())return;close();shown=true;
            store=new ZoneProfiles.Store(minecraft.gameDirectory.toPath().resolve("config"));reload();rebuild();}
        void reload(){stop();gate.cancel();idx=-1;page=0;draft="";note=null;try{book=store.read();}
            catch(java.io.IOException|RuntimeException failure){book=null;note=zone("save_error");}}
        boolean ready(){return shown&&current()&&book!=null&&LocalZoneConfig.SPEC.isLoaded();}
        boolean entry(){return book!=null&&idx>=0&&idx<book.rows().size();}
        boolean deleting(){return book!=null&&gate.armed(book,idx);}
        boolean check(){
            if(!ready())return false;
            try{if(store.read().equals(book))return true;}catch(java.io.IOException|RuntimeException ignored){}
            reload();note=tr("stale");rebuild();return false;
        }
        void mutate(String op){
            if(!check()||deleting()&&!op.equals("confirm"))return;
            try{
                var old=book;
                ZoneProfiles.Book next=switch(op){
                    case "save"->old.add(draft,ZoneProfileConfig.read());
                    case "rename"->old.rename(idx,draft);
                    case "confirm"->{if(!gate.confirm(old,idx))throw new IllegalStateException();yield old.remove(idx);}
                    default->throw new IllegalStateException();
                };
                stop();store.replace(old,next);book=next;
                idx=op.equals("save")?next.rows().size()-1:Math.min(idx,next.rows().size()-1);
                draft=entry()?book.rows().get(idx).name():"";page=entry()?idx/rows():0;note=tr("ok");
            }catch(IllegalArgumentException invalid){note=zone("book_bad_name");}
            catch(java.io.IOException|RuntimeException failure){reload();note=zone("save_error");}
            rebuild();
        }
        boolean canHear(Snapshot source,Group group){return shown&&live(source)&&group!=null&&selected()==group&&LocalZoneAudio.focusedGroup(computer,group.id());}
        void listen(){
            if(previewing){stop();rebuild();return;}
            if(!check()||!entry())return;
            var src=snapshot;var g=selected();int i=idx;
            if(canHear(src,g))previewing=LocalZoneAudio.preview(computer,g.id(),book.rows().get(i).tone(),()->idx==i&&canHear(src,g));
            rebuild();
        }
        void commit(boolean reset){if(!check()||!reset&&!entry())return;stop();
            note=ZoneProfileConfig.apply(reset?ZoneProfiles.Tone.DEFAULT:book.rows().get(idx).tone())?tr("ok"):zone("save_error");rebuild();}
        int rows(){return Math.max(1,Math.min(ZoneProfiles.MAX,layout.rows()));}
        void controls(String focus){
            int x=layout.x(),w=layout.content(),y=layout.editorY(),ay=layout.actionsY(),half=(w-4)/2,third=(w-8)/3,n=rows();
            boolean ok=ready(),del=deleting();
            if(book!=null)for(int j=0;j<n&&page*n+j<book.rows().size();j++){
                int i=page*n+j;
                var row=book.rows().get(i);
                button("profile:"+i,Component.literal((i==idx?"● ":"")+row.name()),x+5,layout.rowY(j),half-10,18,ok&&!del,()->{
                    if(!ready())return;stop();gate.cancel();idx=i;draft=row.name();note=null;rebuild();
                });
            }
            button("book-prev",Component.literal("←"),x,layout.pagesY(),42,18,ok&&page>0&&!del,()->{page--;rebuild();});
            button("book-next",Component.literal("→"),x+47,layout.pagesY(),42,18,ok&&book!=null&&(page+1)*n<book.rows().size()&&!del,()->{page++;rebuild();});
            if(del){
                button("book-cancel",tr("cancel"),x,y,half,20,true,()->{gate.cancel();rebuild();});
                button("book-confirm",tr("confirm"),x+half+4,y,w-half-4,20,ok,()->mutate("confirm"));
            }else{
                var field=new EditBox(font,x,y,third,20,zone("book_name"));field.setMaxLength(64);field.setValue(draft);field.setHint(zone("book_name"));
                field.setResponder(v->draft=v);field.active=ok;widget("book-name",field);
                button("book-save",tr("save"),x+third+4,y,third,20,ok&&book.rows().size()<ZoneProfiles.MAX,()->mutate("save"));
                button("book-rename",tr("rename"),x+2*(third+4),y,w-2*(third+4),20,ok&&entry(),()->mutate("rename"));
                int c=(w-12)/4;
                button("book-preview",zone(previewing?"book_stop":"book_preview"),x,ay,c,20,ok&&entry()&&(previewing||canHear(snapshot,selected())),this::listen);
                button("book-apply",Component.translatable("accessibility.custommusic.apply"),x+c+4,ay,c,20,ok&&entry(),()->commit(false));
                button("book-reset",Component.translatable("accessibility.custommusic.reset"),x+2*(c+4),ay,c,20,ok,()->commit(true));
                button("book-delete",tr("delete"),x+3*(c+4),ay,w-3*(c+4),20,ok&&entry(),()->{if(check()){stop();gate.arm(book,idx);rebuild();}});
            }
            button("book-refresh",tr("refresh"),x,layout.footerY(),108,20,current(),()->{reload();if(!live(snapshot)&&current()&&!queued&&!session.waiting())request();rebuild();});
            button("book-back",Component.translatable("gui.back"),x+w-90,layout.footerY(),90,20,true,NamedOutputGroupScreen.this::onClose);
            var prior=focus==null?null:controls.get(focus);if(prior!=null&&prior.active)setFocused(prior);
        }
        void draw(GuiGraphics gui,int mx,int my,float partial){
            int x=layout.x(),w=layout.content(),half=(w-4)/2,rx=x+half+4,y=layout.panelTop();
            text(gui,zone("book_title"),x,9,w,StudioUi.INK);
            text(gui,zone("book_scope"),x,31,w,StudioUi.MUTED);
            StudioUi.panel(gui,x,y,half,layout.pagesY()-y-3);
            StudioUi.panel(gui,rx,y,w-half-4,layout.pagesY()-y-3);
            text(gui,zone("book_title"),x+6,y+6,half-12,StudioUi.INK);
            if(entry()){
                var row=book.rows().get(idx);var t=row.tone();var off=t.offsets();
                Component[] values={Component.literal(row.name()),zone("profile",zone("preset."+t.preset().name().toLowerCase(Locale.ROOT))),
                    zone("fade",t.fade()),zone("outside",t.outside()+"%"),zone("bass_offset",signed(off.bass())),zone("mid_offset",signed(off.mid())),zone("treble_offset",signed(off.treble()))};
                for(int i=0;i<values.length;i++)text(gui,values[i],rx+7,y+7+16*i,w-half-20,i==0?StudioUi.INK:StudioUi.MUTED);
            }
            if(deleting())text(gui,tr("delete").copy().append(": "+book.rows().get(idx).name()+"?"),x,layout.actionsY()+5,w,StudioUi.COPPER);
            if(note!=null)text(gui,note,x,layout.statusY()+5,w,StudioUi.INK);
            for(var widget:renderables)widget.render(gui,mx,my,partial);
            for(var b:controls.values())if(b instanceof Button&&b.isMouseOver(mx,my)&&font.width(b.getMessage())>b.getWidth()-6){
                gui.renderTooltip(font,b.getMessage(),mx,my);break;
            }
        }
    }
    @Override public boolean isPauseScreen(){return false;}
}
