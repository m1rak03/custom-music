package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import ru.custommusic.*;
import ru.custommusic.VirtualSwitchNetwork.*;
import ru.custommusic.network.MediaNetworks;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class MediaFallbackGameTests {
    private static final int MENU=81;
    private static final class Actor extends ServerPlayer{
        Actor(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"FallbackUser"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
        @Override public void displayClientMessage(net.minecraft.network.chat.Component msg,boolean overlay){}
    }
    private record Room(ServerLevel l,BlockPos p,ComputerEntity a,ComputerEntity b,DisplayEntity display,SpeakerEntity speaker,Actor actor){}
    private static Room room(GameTestHelper h){
        return create(h,h.absolutePos(new BlockPos(3,1,3)));
    }
    private static Room create(GameTestHelper h,BlockPos p){
        var l=h.getLevel();l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(3),CustomMusic.COMPUTER.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2).north(),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2).south(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var a=(ComputerEntity)l.getBlockEntity(p);var b=(ComputerEntity)l.getBlockEntity(p.east(3));
        var d=(DisplayEntity)l.getBlockEntity(p.east(2).north());var s=(SpeakerEntity)l.getBlockEntity(p.east(2).south());
        var actor=new Actor(l);actor.setPos(p.getCenter());actor.containerMenu=new ComputerMenu(MENU,actor.getInventory(),p);
        a.powered=b.powered=true;d.brightness=42;s.volumePercent=31;
        MediaNetworks.flush(l);MediaNetworks.selectDisplay(d,a);MediaNetworks.selectSpeaker(s,a,actor.getUUID());
        h.assertTrue(a.id.equals(d.computerId)&&a.id.equals(s.mediaComputerId)&&d.backupRoute==null&&s.backupRoute==null,"No fallback configured by default");
        return new Room(l,p,a,b,d,s,actor);
    }
    private static Reply query(Room r,Operation op){return VirtualSwitchNetwork.execute(r.actor,new Request(r.p,r.a.id,MENU,1,op,0,0));}
    private static Reply act(Room r,Reply reply,Operation op,int handle){return VirtualSwitchNetwork.execute(r.actor,new Request(r.p,r.a.id,MENU,reply.nonce()+1,op,reply.token(),handle));}
    private static int handle(Room r,Reply reply,BlockPos p){var at=p.subtract(r.p);return reply.nodes().stream().filter(n->n.x()==at.getX()&&n.y()==at.getY()&&n.z()==at.getZ()).findFirst().orElseThrow().handle();}
    private static Reply backupPreview(Room r,BlockPos receiver){
        var q=query(r,Operation.QUERY_BACKUP);var pick=act(r,q,Operation.RECEIVER,handle(r,q,receiver));
        return act(r,pick,Operation.PREVIEW,handle(r,pick,r.b.getBlockPos()));
    }
    private static void configure(Room r){act(r,backupPreview(r,r.display.getBlockPos()),Operation.CONFIRM,0);act(r,backupPreview(r,r.speaker.getBlockPos()),Operation.CONFIRM,0);}
    private static boolean active(Room r,UUID id){return id.equals(r.display.computerId)&&id.equals(r.speaker.mediaComputerId);}
    private static boolean usingBackup(Room r){return r.display.usingBackup&&r.speaker.usingBackup;}
    @GameTest(template="test_empty",batch="media_fallback")
    public static void explicitConfigurationPreviewAndRemovalAreNonDestructive(GameTestHelper h){
        var r=room(h);var d=r.display;
        var initial=d.saveWithoutMetadata(r.l.registryAccess());
        var q=query(r,Operation.QUERY_BACKUP);var pick=act(r,q,Operation.RECEIVER,handle(r,q,d.getBlockPos()));
        h.assertTrue(pick.nodes().stream().noneMatch(n->n.kind()==Kind.COMPUTER&&n.x()==0),"Primary source cannot be its own fallback");
        var pv=act(r,pick,Operation.PREVIEW,handle(r,pick,r.b.getBlockPos()));
        h.assertTrue(pv.stage()==Stage.PREVIEW&&pv.mode()==Mode.BACKUP&&d.backupRoute==null&&initial.equals(d.saveWithoutMetadata(r.l.registryAccess())),"Preview does not configure backup or change primary");
        var oldToken=new Request(r.p,r.a.id,MENU,pv.nonce()+1,Operation.CONFIRM,pv.token(),0);
        h.assertTrue(VirtualSwitchNetwork.execute(r.actor,oldToken).stage()==Stage.APPLIED&&r.b.id.equals(d.backupRoute.id())&&r.a.id.equals(d.preferredComputer)&&r.a.id.equals(d.computerId),"Explicit backup leaves primary working");
        var replay=VirtualSwitchNetwork.execute(r.actor,oldToken);h.assertTrue(replay==null||replay.stage()==Stage.REJECTED,"Old confirmation cannot repeat change");
        var nbt=d.saveWithoutMetadata(r.l.registryAccess());var clone=new DisplayEntity(d.getBlockPos(),d.getBlockState());clone.loadWithComponents(nbt,r.l.registryAccess());
        h.assertTrue(d.backupRoute.equals(clone.backupRoute)&&r.a.id.equals(clone.preferredComputer),"Primary and backup separately persist");
        var clear=query(r,Operation.QUERY_CLEAR_BACKUP);var review=act(r,clear,Operation.RECEIVER,handle(r,clear,d.getBlockPos()));
        h.assertTrue(review.stage()==Stage.PREVIEW&&review.mode()==Mode.CLEAR_BACKUP&&d.backupRoute!=null,"Removal requires its own preview");
        h.assertTrue(act(r,review,Operation.CONFIRM,0).stage()==Stage.APPLIED&&d.backupRoute==null&&r.a.id.equals(d.computerId)&&r.a.id.equals(d.preferredComputer),"Explicit removal leaves primary intact");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="media_fallback",timeoutTicks=100)
    public static void ordinaryPowerChangesFailOverAndFailBackWithHysteresis(GameTestHelper h){
        var r=room(h);configure(r);
        h.assertTrue(active(r,r.a.id)&&!usingBackup(r),"Primary wins while available");
        var menu=(ComputerMenu)r.actor.containerMenu;
        h.assertTrue(menu.clickMenuButton(r.actor,0)&&!r.a.powered,"Normal power-off event");
        h.assertTrue(r.display.computerId==null&&r.speaker.mediaComputerId==null,"Invalid active route clears immediately");
        h.runAfterDelay(5,()->h.assertTrue(!usingBackup(r),"Backup not activated during initial stability window"));
        h.runAfterDelay(12,()->{
            h.assertTrue(active(r,r.b.id)&&usingBackup(r)&&r.a.id.equals(r.display.preferredComputer)&&r.a.id.equals(r.speaker.preferredMedia),"Both receivers now use exact backup; primary preferences unchanged");
            h.assertTrue(menu.clickMenuButton(r.actor,0)&&r.a.powered,"Normal power-on event");
        });
        h.runAfterDelay(17,()->{
            h.assertTrue(active(r,r.b.id)&&usingBackup(r),"Short recovery does not switch back");
            menu.clickMenuButton(r.actor,0); // flap resets stability
        });
        h.runAfterDelay(22,()->menu.clickMenuButton(r.actor,0));
        h.runAfterDelay(49,()->h.assertTrue(active(r,r.b.id)&&usingBackup(r),"Primary flap resets the forty-tick stable return window"));
        h.runAfterDelay(66,()->{
            h.assertTrue(active(r,r.a.id)&&!usingBackup(r)&&r.display.brightness==42&&r.speaker.volumePercent==31&&!r.a.presenting&&!r.b.presenting,"Stable return, no content/power/volume change");
            h.succeed();
        });
    }
    @GameTest(template="test_empty",batch="media_fallback",timeoutTicks=80)
    public static void cutAndSamePositionReplacementNeverHijackBackup(GameTestHelper h){
        var r=room(h);configure(r);
        r.l.removeBlock(r.p.east(),false);MediaNetworks.flush(r.l);
        h.runAfterDelay(12,()->{
            h.assertTrue(active(r,r.b.id)&&usingBackup(r),"Real cable cut fails over only to configured backup");
            var at=r.b.getBlockPos();r.l.removeBlock(at,false);r.l.setBlockAndUpdate(at,CustomMusic.COMPUTER.get().defaultBlockState());
            var replacement=(ComputerEntity)r.l.getBlockEntity(at);replacement.powered=true;replacement.sync();MediaNetworks.flush(r.l);
            h.assertTrue(r.display.computerId==null&&r.speaker.mediaComputerId==null&&!usingBackup(r),"Replacement at backup coordinate never gains authorization");
        });
        h.runAfterDelay(18,()->{
            r.l.setBlockAndUpdate(r.p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());MediaNetworks.flush(r.l);
            h.assertTrue(active(r,r.a.id)&&!usingBackup(r),"Exact primary recovers when valid; invalid replacement excluded");
            h.succeed();
        });
    }
    @GameTest(template="test_empty",batch="media_fallback")
    public static void ownershipChangeAfterPreviewCannotBeSilentlyReauthorized(GameTestHelper h){
        var r=room(h);var pv=backupPreview(r,r.display.getBlockPos());
        r.b.owner=UUID.randomUUID();
        var reply=act(r,pv,Operation.CONFIRM,0);
        h.assertTrue((reply==null||reply.stage()==Stage.REJECTED)&&r.display.backupRoute==null,"Changed source owner invalidates earlier backup confirmation");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="media_fallback",timeoutTicks=70)
    public static void activeBackupOwnerChangeAndNoDefaultFailover(GameTestHelper h){
        var r=room(h);var menu=(ComputerMenu)r.actor.containerMenu;
        menu.clickMenuButton(r.actor,0);
        h.assertTrue(active(r,r.a.id)&&!usingBackup(r),"Without a configured backup, the old physical primary remains and no other source is selected");
        menu.clickMenuButton(r.actor,0);configure(r);menu.clickMenuButton(r.actor,0);
        h.runAfterDelay(12,()->{
            h.assertTrue(active(r,r.b.id)&&usingBackup(r),"Configured backup selected");
            r.b.owner=UUID.randomUUID();r.b.sync();MediaNetworks.flush(r.l);
            h.assertTrue(r.display.computerId==null&&r.speaker.mediaComputerId==null&&!usingBackup(r)&&r.display.backupRoute!=null,
                "An authoritative source owner change invalidates the active backup without erasing preference");
            menu.clickMenuButton(r.actor,0);
            h.assertTrue(active(r,r.a.id)&&!usingBackup(r),"Primary recovers when validated");
            h.succeed();
        });
    }
    @GameTest(template="test_empty",batch="media_fallback_restart",timeoutTicks=70)
    public static void optionalRealBackupWorldRestart(GameTestHelper h){
        String mode=System.getProperty("custommusic.fallbackFixture","");
        if(mode.isEmpty()){h.succeed();return;}
        var l=h.getLevel();var p=l.getSharedSpawnPos().offset(8,2,8);
        h.assertTrue(l.hasChunkAt(p)&&l.hasChunkAt(p.east(3))&&l.hasChunkAt(p.east(2).south()),"Fixture already in loaded spawn chunk");
        var aId=UUID.fromString("0c928a2d-7e30-4fe4-8932-02494d18e941");var bId=UUID.fromString("5590769a-a858-413e-8e65-ef371e3f9300");
        if(mode.equals("write")){
            var r=create(h,p);
            r.a.id=aId;r.b.id=bId;r.a.sync();r.b.sync();
            MediaNetworks.selectDisplay(r.display,r.a);MediaNetworks.selectSpeaker(r.speaker,r.a,r.actor.getUUID());
            r.actor.containerMenu=new ComputerMenu(MENU,r.actor.getInventory(),r.p);MediaNetworks.flush(l);
            configure(r);r.actor.containerMenu.clickMenuButton(r.actor,0);
            h.runAfterDelay(12,()->{
                h.assertTrue(active(r,bId)&&usingBackup(r)&&aId.equals(r.display.preferredComputer)&&aId.equals(r.speaker.preferredMedia),"Backup world fixture uses actual backup while primary off");
                System.out.println("CUSTOMMUSIC_FALLBACK_RESTART_WRITTEN "+p.toShortString()+" "+aId+" "+bId);
                h.succeed();
            });
        }else if(mode.equals("read")){
            h.assertTrue(l.getBlockEntity(p) instanceof ComputerEntity&&l.getBlockEntity(p.east(3)) instanceof ComputerEntity
                &&l.getBlockEntity(p.east(2).north()) instanceof DisplayEntity&&l.getBlockEntity(p.east(2).south()) instanceof SpeakerEntity,"Original world BEs loaded, no recreating blocks");
            var a=(ComputerEntity)l.getBlockEntity(p);var b=(ComputerEntity)l.getBlockEntity(p.east(3));var d=(DisplayEntity)l.getBlockEntity(p.east(2).north());var s=(SpeakerEntity)l.getBlockEntity(p.east(2).south());
            h.runAfterDelay(12,()->{
                h.assertTrue(aId.equals(a.id)&&bId.equals(b.id)&&!a.powered&&b.powered&&aId.equals(d.preferredComputer)&&aId.equals(s.preferredMedia)
                    &&bId.equals(d.backupRoute.id())&&bId.equals(s.backupRoute.id())&&bId.equals(d.computerId)&&bId.equals(s.mediaComputerId)
                    &&d.usingBackup&&s.usingBackup&&d.brightness==42&&s.volumePercent==31&&!a.presenting&&!b.presenting,
                    "Actual restarted server checks saved primary+backup and restores valid backup only");
                System.out.println("CUSTOMMUSIC_FALLBACK_RESTART_READ "+p.toShortString()+" "+aId+" "+bId);
                h.succeed();
            });
        }else throw new IllegalArgumentException("Unknown isolated fallback fixture");
    }
    @GameTest(template="test_empty",batch="media_fallback",timeoutTicks=60)
    public static void explicitNewPrimaryOverridesAutomaticHysteresisImmediately(GameTestHelper h){
        var r=room(h);configure(r);
        var thirdPos=r.p.east().north();r.l.setBlockAndUpdate(thirdPos,CustomMusic.COMPUTER.get().defaultBlockState());
        var third=(ComputerEntity)r.l.getBlockEntity(thirdPos);third.powered=true;third.sync();MediaNetworks.flush(r.l);
        r.actor.containerMenu.clickMenuButton(r.actor,0);
        h.runAfterDelay(12,()->{
            h.assertTrue(active(r,r.b.id)&&usingBackup(r),"Both outputs currently use the backup");
            // Open another real powered PC so the ordinary virtual-switch protocol is still usable.
            r.actor.setPos(r.b.getBlockPos().getCenter());r.actor.containerMenu=new ComputerMenu(MENU,r.actor.getInventory(),r.b.getBlockPos());
            var anchor=r.b.getBlockPos();
            var q=VirtualSwitchNetwork.execute(r.actor,new Request(anchor,r.b.id,MENU,1,Operation.QUERY,0,0));
            var relative=r.display.getBlockPos().subtract(anchor);
            int receiver=q.nodes().stream().filter(n->n.x()==relative.getX()&&n.y()==relative.getY()&&n.z()==relative.getZ()).findFirst().orElseThrow().handle();
            var choices=VirtualSwitchNetwork.execute(r.actor,new Request(anchor,r.b.id,MENU,2,Operation.RECEIVER,q.token(),receiver));
            var pos=thirdPos.subtract(anchor);
            int source=choices.nodes().stream().filter(n->n.x()==pos.getX()&&n.y()==pos.getY()&&n.z()==pos.getZ()).findFirst().orElseThrow().handle();
            var preview=VirtualSwitchNetwork.execute(r.actor,new Request(anchor,r.b.id,MENU,3,Operation.PREVIEW,choices.token(),source));
            var reply=VirtualSwitchNetwork.execute(r.actor,new Request(anchor,r.b.id,MENU,4,Operation.CONFIRM,preview.token(),0));
            h.assertTrue(reply.stage()==Stage.APPLIED&&third.id.equals(r.display.preferredComputer)&&third.id.equals(r.display.computerId)
                &&!r.display.usingBackup&&r.b.id.equals(r.display.backupRoute.id()),"Manual primary confirmation immediately supersedes automatic-return delay, keeping independent backup");
            h.succeed();
        });
    }
}
