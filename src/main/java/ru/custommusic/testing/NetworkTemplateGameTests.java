package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import ru.custommusic.*;
import ru.custommusic.NetworkTemplateNetwork.*;
import ru.custommusic.network.MediaNetworks;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class NetworkTemplateGameTests {
    private static final int MENU=83;
    private static final class Actor extends ServerPlayer{
        Actor(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"TemplateUser"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
        @Override public void displayClientMessage(net.minecraft.network.chat.Component message,boolean overlay){}
    }
    private record Room(ServerLevel l,BlockPos p,ComputerEntity pc,SpeakerEntity speaker,DisplayEntity display){}
    private static Room room(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(3,1,3));
        l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(3),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
        l.setBlockAndUpdate(p.east().north(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var pc=(ComputerEntity)l.getBlockEntity(p);pc.powered=true;MediaNetworks.flush(l);
        return new Room(l,p,pc,(SpeakerEntity)l.getBlockEntity(p.east().north()),(DisplayEntity)l.getBlockEntity(p.east(3)));
    }
    private static void open(Actor a,Room r){a.setPos(r.p.getCenter());a.containerMenu=new ComputerMenu(MENU,a.getInventory(),r.p);}
    private static Snapshot query(Actor a,Room r){return NetworkTemplateNetwork.query(a,new Request(r.p,r.pc.id,MENU,1));}
    private static Snapshot change(Actor a,Snapshot s,Action action,UUID id,String name,List<Integer> handles){
        return NetworkTemplateNetwork.apply(a,new Intent(s.pos(),s.device(),s.menuId(),s.nonce(),s.token(),s.revision(),action,id,name,handles));
    }
    private static Snapshot confirm(Actor a,Snapshot s){return change(a,s,Action.CONFIRM,null,"",List.of());}
    private static Snapshot capture(Actor a,Room r){
        var s=query(a,r);
        return confirm(a,change(a,s,Action.CAPTURE,null,"Studio",s.outputs().stream().map(Output::handle).toList()));
    }

    @GameTest(template="test_empty",batch="network_templates")
    public static void selectedSettingsPreviewApplyUndoAndPrivateStorage(GameTestHelper h){
        var r=room(h);var a=new Actor(r.l);var b=new Actor(r.l);open(a,r);open(b,r);
        r.speaker.volumePercent=47;r.speaker.bassDb=-4;r.display.brightness=61;r.display.aspect=2;r.speaker.enabled=false;r.display.enabled=false;
        var base=query(a,r);h.assertTrue(base.outputs().size()==2,"Two authorized wired outputs");
        var draft=change(a,base,Action.CAPTURE,null,"Studio",base.outputs().stream().map(Output::handle).toList());
        h.assertTrue(draft.preview()!=null&&draft.preview().rows().size()==2&&draft.templates().isEmpty(),"Capture preview is read-only");
        var saved=confirm(a,draft);h.assertTrue(saved.result()==Result.OK&&saved.templates().size()==1,"Confirmed selected device settings only");
        h.assertTrue(query(b,r).templates().isEmpty(),"Separate player has no private template");
        UUID id=saved.templates().getFirst().id();
        r.speaker.volumePercent=83;r.speaker.bassDb=1;r.display.brightness=79;r.display.aspect=4;
        var preview=change(a,query(a,r),Action.RESTORE,id,"",List.of());
        h.assertTrue(preview.preview().rows().size()==2&&preview.preview().missing()==0,"Real matching identity preview");
        h.assertTrue(r.speaker.volumePercent==83&&r.display.brightness==79,"Preview did not mutate");
        r.speaker.volumePercent=82;
        var stale=confirm(a,preview);h.assertTrue(stale.result()==Result.STALE&&r.speaker.volumePercent==82&&r.display.brightness==79,"Changed settings reject whole stale apply");
        var apply=confirm(a,change(a,query(a,r),Action.RESTORE,id,"",List.of()));
        h.assertTrue(apply.result()==Result.OK&&r.speaker.volumePercent==47&&r.speaker.bassDb==-4&&r.display.brightness==61&&r.display.aspect==2&&!r.speaker.enabled&&!r.display.enabled,"Apply only selected settings; no power action");
        var undo=confirm(a,change(a,query(a,r),Action.UNDO,null,"",List.of()));
        h.assertTrue(undo.result()==Result.OK&&r.speaker.volumePercent==82&&r.speaker.bassDb==1&&r.display.brightness==79&&r.display.aspect==4,"Explicit undo restores previous safe values");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="network_templates")
    public static void obsoleteForeignAnchorTemplateOnlyAllowsDeletion(GameTestHelper h){
        var r=room(h);var a=new Actor(r.l);open(a,r);
        var saved=capture(a,r);var id=saved.templates().getFirst().id();
        BlockPos another=r.p.west(2);r.l.setBlockAndUpdate(another,CustomMusic.COMPUTER.get().defaultBlockState());
        var pc=(ComputerEntity)r.l.getBlockEntity(another);pc.powered=true;MediaNetworks.flush(r.l);
        var other=new Room(r.l,another,pc,r.speaker,r.display);open(a,other);
        var view=query(a,other);
        h.assertTrue(view.templates().size()==1&&!view.templates().getFirst().sameAnchor()&&view.templates().getFirst().matched()==0,"Own obsolete template summary exposes no match at other anchor");
        var denied=change(a,view,Action.RESTORE,id,"",List.of());
        h.assertTrue(denied.result()==Result.UNAVAILABLE,"No restore from a foreign anchor");
        var deletion=change(a,denied,Action.DELETE,id,"",List.of());
        h.assertTrue(deletion.preview()!=null&&deletion.preview().rows().isEmpty()&&deletion.preview().confirmable(),"Foreign deletion preview includes no device coordinates");
        var cleared=confirm(a,deletion);
        h.assertTrue(cleared.result()==Result.OK&&cleared.templates().isEmpty()&&cleared.remaining()==NetworkTemplates.MAX_TEMPLATES,"Explicit deletion frees personal capacity");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="network_templates")
    public static void directReachAndPowerEpochInvalidatePreview(GameTestHelper h){
        var r=room(h);var a=new Actor(r.l);open(a,r);
        r.speaker.volumePercent=30;r.display.brightness=45;var saved=capture(a,r);var id=saved.templates().getFirst().id();
        r.speaker.volumePercent=80;r.display.brightness=90;
        a.setPos(r.p.west(6).getCenter());
        var limited=change(a,query(a,r),Action.RESTORE,id,"",List.of());
        h.assertTrue(limited.preview().missing()==1&&limited.preview().rows().size()==1,"Ordinary device reach excludes distant screen");
        var rejected=confirm(a,limited);
        h.assertTrue(rejected.result()==Result.UNAVAILABLE&&r.speaker.volumePercent==80&&r.display.brightness==90,"No partial write when member out of reach");
        a.setPos(r.p.getCenter());var preview=change(a,query(a,r),Action.RESTORE,id,"",List.of());
        r.pc.command(0);r.pc.command(0);
        var stale=confirm(a,preview);
        h.assertTrue(stale.result()==Result.STALE&&r.speaker.volumePercent==80&&r.display.brightness==90,"Power cycle invalidates prior preview");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="network_templates")
    public static void missingReplacementAndLostMenuRejectWithoutForcedTraversal(GameTestHelper h){
        var r=room(h);var a=new Actor(r.l);open(a,r);
        r.speaker.volumePercent=30;r.display.brightness=45;var saved=capture(a,r);var id=saved.templates().getFirst().id();
        var pos=r.speaker.getBlockPos();r.l.removeBlock(pos,false);r.l.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var replacement=(SpeakerEntity)r.l.getBlockEntity(pos);replacement.volumePercent=97;r.display.brightness=88;MediaNetworks.flush(r.l);
        var preview=change(a,query(a,r),Action.RESTORE,id,"",List.of());
        h.assertTrue(preview.preview().missing()==1&&preview.preview().rows().size()==1&&preview.preview().rows().getFirst().current().settings().kind()==NamedOutputGroups.Kind.DISPLAY,"Missing original exposed only as aggregate");
        var rejected=confirm(a,preview);h.assertTrue(rejected.result()==Result.UNAVAILABLE&&replacement.volumePercent==97&&r.display.brightness==88,"No partial apply or replacement");
        var fresh=query(a,r);var next=change(a,fresh,Action.CAPTURE,null,"Replacement",fresh.outputs().stream().map(Output::handle).toList());
        a.containerMenu=new ComputerMenu(MENU,a.getInventory(),r.p);
        var closed=confirm(a,next);h.assertTrue(closed==null||closed.result()==Result.STALE,"Same numeric menu ID cannot reuse preview");
        r.l.removeBlock(r.p.east(),false);long before=MediaNetworks.traversals(r.l);
        h.assertTrue(query(a,r).outputs().isEmpty()&&MediaNetworks.traversals(r.l)==before,"No forced network traversal on dirty topology");
        h.succeed();
    }
}
