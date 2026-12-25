package ru.custommusic.testing;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class MediaRouteRecoveryGameTests {
    private record Room(ServerLevel level,BlockPos pos,ComputerEntity source,DisplayEntity display,SpeakerEntity speaker){}
    private static Room room(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(3,1,3));
        l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
        l.setBlockAndUpdate(p.east().south(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var c=(ComputerEntity)l.getBlockEntity(p);c.powered=true;c.owner=UUID.randomUUID();
        var d=(DisplayEntity)l.getBlockEntity(p.east(2));d.owner=UUID.randomUUID();d.brightness=43;
        var s=(SpeakerEntity)l.getBlockEntity(p.east().south());s.volumePercent=37;
        MediaNetworks.flush(l);
        h.assertTrue(c.id.equals(d.computerId)&&c.id.equals(s.mediaComputerId),"Initial actual wired routes assigned");
        return new Room(l,p,c,d,s);
    }
    private static boolean routed(Room r,UUID id){return id.equals(r.display.computerId)&&id.equals(r.speaker.mediaComputerId);}
    private static boolean clear(Room r){return r.display.computerId==null&&r.speaker.mediaComputerId==null&&r.display.computer==null&&r.speaker.mediaComputer==null;}
    @GameTest(template="test_empty",batch="media_route_recovery")
    public static void cableRestorationOnlyRestoresSamePhysicalIdentity(GameTestHelper h){
        var r=room(h);var id=r.source.id;
        r.level.removeBlock(r.pos.east(),false);MediaNetworks.flush(r.level);
        h.assertTrue(clear(r),"Physical cut clears active routes");
        r.level.setBlockAndUpdate(r.pos.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());MediaNetworks.flush(r.level);
        h.assertTrue(routed(r,id),"Reconnecting the same source restores routes");
        r.level.removeBlock(r.pos,false);r.level.setBlockAndUpdate(r.pos,CustomMusic.COMPUTER.get().defaultBlockState());
        var replacement=(ComputerEntity)r.level.getBlockEntity(r.pos);replacement.powered=true;replacement.owner=r.source.owner;
        MediaNetworks.flush(r.level);
        h.assertTrue(!replacement.id.equals(id)&&clear(r),"Same-coordinate replacement must not silently receive old automatic links");
        h.assertTrue(r.display.brightness==43&&r.speaker.volumePercent==37,"Repair never changes output settings");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="media_route_recovery")
    public static void nativeCopyAndNonPlayerPlacementNeverReusesComputerId(GameTestHelper h){
        var r=room(h);var copy=new ItemStack(CustomMusic.COMPUTER_ITEM.get());r.source.theme=2;r.source.saveToItem(copy,r.level.registryAccess());
        var tag=copy.get(DataComponents.BLOCK_ENTITY_DATA);
        h.assertTrue(tag!=null&&tag.copyTag().getInt("Theme")==2&&!tag.copyTag().contains("Device"),"Native copy keeps settings but not source identity");
        var id=r.source.id;
        r.source.getBlockState().getBlock().setPlacedBy(r.level,r.pos,r.source.getBlockState(),null,copy);
        h.assertTrue(!id.equals(r.source.id),"Non-player placement of copied PC cannot reuse saved identity");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="media_route_recovery")
    public static void serverOnLoadClearsUnvalidatedCachedRouteBeforeRepair(GameTestHelper h){
        var r=room(h);var dpos=r.display.getBlockPos();var spos=r.speaker.getBlockPos();var id=r.source.id;
        var dn=r.display.saveWithFullMetadata(r.level.registryAccess());var sn=r.speaker.saveWithFullMetadata(r.level.registryAccess());
        r.level.removeBlockEntity(dpos);r.level.removeBlockEntity(spos);
        var d=(DisplayEntity)BlockEntity.loadStatic(dpos,r.level.getBlockState(dpos),dn,r.level.registryAccess());
        var s=(SpeakerEntity)BlockEntity.loadStatic(spos,r.level.getBlockState(spos),sn,r.level.registryAccess());
        r.level.setBlockEntity(d);r.level.setBlockEntity(s);
        d.onLoad();s.onLoad();
        h.assertTrue(d.computerId==null&&s.mediaComputerId==null&&d.computer==null&&s.mediaComputer==null,
            "Real saved block entity lifecycle clears stale route data before graph validation");
        MediaNetworks.flush(r.level);
        h.assertTrue(id.equals(d.computerId)&&id.equals(s.mediaComputerId),"Loaded graph authorizes exact remembered source");
        h.assertTrue(d.brightness==43&&s.volumePercent==37,"Native serialization preserves output settings");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="media_route_recovery")
    public static void duplicateIdAndChangedSourceOwnerDoNotRestoreOldRoute(GameTestHelper h){
        var r=room(h);var otherPos=r.pos.east().north();
        r.level.setBlockAndUpdate(otherPos,CustomMusic.COMPUTER.get().defaultBlockState());
        var other=(ComputerEntity)r.level.getBlockEntity(otherPos);other.id=r.source.id;other.powered=true;other.owner=r.source.owner;
        r.display.preferredComputer=r.source.id;r.speaker.preferredMedia=r.source.id;r.speaker.mediaPreferred=true;
        MediaNetworks.flush(r.level);
        h.assertTrue(clear(r),"Duplicated source identity is ambiguous, not first-match restoration");
        r.level.removeBlock(otherPos,false);MediaNetworks.flush(r.level);
        h.assertTrue(routed(r,r.source.id),"Removing ambiguous duplicate restores the original verified identity");
        r.source.owner=UUID.randomUUID();MediaNetworks.changed(r.level,r.pos);MediaNetworks.flush(r.level);
        h.assertTrue(clear(r),"Changed ownership cannot implicitly reuse old authorization");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="media_route_recovery")
    public static void wrongDimensionAndCopiedReceiverTagsDoNotRestoreAuthorization(GameTestHelper h){
        var r=room(h);var dp=r.display.getBlockPos();var sp=r.speaker.getBlockPos();
        var dt=r.display.saveWithFullMetadata(r.level.registryAccess());var st=r.speaker.saveWithFullMetadata(r.level.registryAccess());
        dt.getCompound("RememberedMediaRoute").putString("Dimension","minecraft:the_nether");
        st.getCompound("RememberedMediaRoute").putString("Dimension","minecraft:the_nether");
        r.level.removeBlockEntity(dp);r.level.removeBlockEntity(sp);
        var d=(DisplayEntity)BlockEntity.loadStatic(dp,r.level.getBlockState(dp),dt,r.level.registryAccess());
        var s=(SpeakerEntity)BlockEntity.loadStatic(sp,r.level.getBlockState(sp),st,r.level.registryAccess());
        r.level.setBlockEntity(d);r.level.setBlockEntity(s);d.onLoad();s.onLoad();MediaNetworks.flush(r.level);
        h.assertTrue(d.computerId==null&&s.mediaComputerId==null,"Saved identity from another dimension must not bind to the local PC");
        var dc=new ItemStack(d.getBlockState().getBlock().asItem());var sc=new ItemStack(s.getBlockState().getBlock().asItem());
        d.saveToItem(dc,r.level.registryAccess());s.saveToItem(sc,r.level.registryAccess());
        var dn=dc.get(DataComponents.BLOCK_ENTITY_DATA).copyTag();var sn=sc.get(DataComponents.BLOCK_ENTITY_DATA).copyTag();
        h.assertTrue(!dn.contains("RememberedMediaRoute")&&!dn.contains("ComputerId")&&!sn.contains("RememberedMediaRoute")&&!sn.contains("MediaComputerId"),"Copied receivers cannot inherit prior route authority");
        h.succeed();
    }
    private static void boundaryPort(GameTestHelper h,net.minecraft.world.level.block.Block portBlock){
        var l=h.getLevel();var origin=h.absolutePos(new BlockPos(1,1,1));
        var port=new BlockPos((origin.getX()&~15)+15,origin.getY(),origin.getZ());
        var cable=port.east();
        l.setBlockAndUpdate(port,portBlock.defaultBlockState());
        l.setBlockAndUpdate(cable,CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(cable.east(),CustomMusic.COMPUTER.get().defaultBlockState());
        MediaNetworks.flush(l);
        var portChunk=l.getChunkAt(port);var cableChunk=l.getChunkAt(cable);
        h.assertTrue(MediaNetworks.connected(l,port).contains(cable),"Loaded adjacent-chunk port indexed");
        // Same production reindex callbacks, without unloading the shared GameTestServer chunk.
        MediaNetworks.reindexForTest(l,cableChunk,false);
        h.assertTrue(MediaNetworks.connected(l,port).isEmpty(),"Port with no loaded cable is no longer indexed, even before physical chunk eviction");
        MediaNetworks.reindexForTest(l,cableChunk,true);
        h.assertTrue(MediaNetworks.connected(l,port).contains(cable),"Later cable-chunk load marks the previously loaded neighbouring port dirty");
        MediaNetworks.reindexForTest(l,portChunk,false);
        h.assertTrue(!MediaNetworks.connected(l,cable).contains(port),"Unloaded port never remains a phantom endpoint");
        MediaNetworks.reindexForTest(l,portChunk,true);
        h.assertTrue(MediaNetworks.connected(l,cable).contains(port),"Opposite loading order also reconnects");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="media_route_chunk_boundary")
    public static void storagePortTracksAdjacentCableChunkLifecycle(GameTestHelper h){boundaryPort(h,CustomMusic.STORAGE.get());}
    @GameTest(template="test_empty",batch="media_route_chunk_boundary")
    public static void webWallPortTracksAdjacentCableChunkLifecycle(GameTestHelper h){boundaryPort(h,CustomMusic.WEB_DISPLAY.get());}
    @GameTest(template="test_empty",batch="media_route_recovery_restart")
    public static void optionalRealWorldRestartFixture(GameTestHelper h){
        // Opt-in only in an isolated GameTestServer world. Its fixed spawn area is
        // already loaded by the server; never add chunk tickets or touch a normal world.
        String mode=System.getProperty("custommusic.recoveryFixture","");
        if(mode.isEmpty()){h.succeed();return;}
        var l=h.getLevel();var p=l.getSharedSpawnPos().offset(4,2,4);
        h.assertTrue(l.hasChunkAt(p)&&l.hasChunkAt(p.east(2))&&l.hasChunkAt(p.east().south()),"Fixture area already loaded");
        var id=UUID.fromString("ab7c9a03-9581-4c66-afd1-ee48cd85b5cd");var actor=UUID.fromString("9f18768d-d931-4a70-a2de-d2e89d56f976");
        if(mode.equals("write")){
            l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
            l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
            l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
            l.setBlockAndUpdate(p.east().south(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
            var c=(ComputerEntity)l.getBlockEntity(p);c.id=id;c.owner=actor;c.powered=true;c.sync();
            var d=(DisplayEntity)l.getBlockEntity(p.east(2));d.owner=actor;d.brightness=61;
            var s=(SpeakerEntity)l.getBlockEntity(p.east().south());s.volumePercent=39;
            MediaNetworks.flush(l);MediaNetworks.selectDisplay(d,c);MediaNetworks.selectSpeaker(s,c,actor);d.sync();s.sync();
            h.assertTrue(id.equals(d.computerId)&&id.equals(s.mediaComputerId),"Real server fixture saved with exact chosen route");
            System.out.println("CUSTOMMUSIC_ROUTE_RESTART_FIXTURE_WRITTEN "+p.toShortString()+" "+id);
        }else if(mode.equals("read")){
            h.assertTrue(l.getBlockEntity(p) instanceof ComputerEntity&&l.getBlockEntity(p.east(2)) instanceof DisplayEntity&&l.getBlockEntity(p.east().south()) instanceof SpeakerEntity,"Actual prior world chunks loaded without recreating blocks");
            var c=(ComputerEntity)l.getBlockEntity(p);var d=(DisplayEntity)l.getBlockEntity(p.east(2));var s=(SpeakerEntity)l.getBlockEntity(p.east().south());
            MediaNetworks.flush(l);
            h.assertTrue(id.equals(c.id)&&actor.equals(c.owner)&&id.equals(d.computerId)&&id.equals(s.mediaComputerId)
                &&d.brightness==61&&s.volumePercent==39&&!c.presenting,"Separate server process restored original persisted authorized identities and settings");
            System.out.println("CUSTOMMUSIC_ROUTE_RESTART_FIXTURE_READ "+p.toShortString()+" "+id);
        }else throw new IllegalArgumentException("Unknown isolated test fixture mode");
        h.succeed();
    }
}
