package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class ModularStationGameTests {
    private static final class Participant extends ServerPlayer {
        Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"towerTester"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
    }
    private record Rig(ServerLevel l,BlockPos t,BlockPos m,Participant p,ComputerEntity c,ComputerMonitorEntity monitor){}
    private static Rig place(GameTestHelper h){
        var l=h.getLevel();var t=h.absolutePos(new BlockPos(1,1,1));var m=t.east();var p=new Participant(l);p.setPos(t.south().getCenter());
        var b=CustomMusic.COMPUTER_TOWER.get();l.setBlockAndUpdate(t,b.defaultBlockState());b.setPlacedBy(l,t,b.defaultBlockState(),p,ItemStack.EMPTY);
        var screen=CustomMusic.COMPUTER_MONITOR.get();l.setBlockAndUpdate(m,screen.defaultBlockState());screen.setPlacedBy(l,m,screen.defaultBlockState(),p,ItemStack.EMPTY);
        return new Rig(l,t,m,p,(ComputerEntity)l.getBlockEntity(t),(ComputerMonitorEntity)l.getBlockEntity(m));
    }
    @GameTest(template="test_empty")
    public static void towerNeedsExactPairedMonitorAndStopsOnRemoval(GameTestHelper h){
        var r=place(h);
        r.c.command(0);h.assertTrue(!r.c.powered&&r.c.createMenu(13,r.p.getInventory(),r.p)==null,"Unassembled tower cannot open or power on");
        h.assertTrue(r.monitor.bind(r.p)&&r.monitor.station()==r.c&&r.c.stationReady(),"Explicit adjacent same-facing monitor binds");
        var m=(ComputerMenu)r.c.createMenu(13,r.p.getInventory(),r.p);r.p.containerMenu=m;
        h.assertTrue(m.clickMenuButton(r.p,0)&&r.c.powered,"Real desktop uses same tower entity");
        var csave=r.c.saveWithoutMetadata(r.l.registryAccess());var msave=r.monitor.saveWithoutMetadata(r.l.registryAccess());
        r.c.loadWithComponents(csave,r.l.registryAccess());r.monitor.loadWithComponents(msave,r.l.registryAccess());
        h.assertTrue(r.monitor.station()==r.c&&r.c.stationReady()&&!m.stillValid(r.p),"Both exact peers persist; old menu invalid after reload");
        r.p.containerMenu=(ComputerMenu)r.c.createMenu(14,r.p.getInventory(),r.p);
        r.l.removeBlock(r.m,false);
        h.assertTrue(!r.c.powered&&!r.c.stationReady()&&!r.p.containerMenu.stillValid(r.p),"Disconnect powers off and invalidates menu");
        var block=CustomMusic.COMPUTER_MONITOR.get();r.l.setBlockAndUpdate(r.m,block.defaultBlockState());block.setPlacedBy(r.l,r.m,block.defaultBlockState(),r.p,ItemStack.EMPTY);
        var replaced=(ComputerMonitorEntity)r.l.getBlockEntity(r.m);
        h.assertTrue(replaced.station()==null&&r.c.stationPeer()==null,"Replacement does not silently pair");
        h.assertTrue(replaced.bind(r.p),"Explicit repair");
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void newlyPlacedTowerNeverResumesCopiedLivePresentation(GameTestHelper h){
        var r=place(h);
        // Item/block NBT is applied before the placement hook; emulate copied powered live data.
        var saved=r.c.saveWithoutMetadata(r.l.registryAccess());saved.putBoolean("Powered",true);saved.putBoolean("Presenting",true);
        saved.putString("StorageSource","storage:"+UUID.randomUUID());
        r.c.loadWithComponents(saved,r.l.registryAccess());
        h.assertTrue(r.c.powered&&r.c.presenting&&!r.c.storageSource.isEmpty(),"Copied live-state fixture");
        var tower=CustomMusic.COMPUTER_TOWER.get();tower.setPlacedBy(r.l,r.t,r.c.getBlockState(),r.p,ItemStack.EMPTY);
        h.assertTrue(!r.c.powered&&!r.c.presenting&&r.c.desktopLayout.isEmpty()&&r.c.storageSource.isEmpty(),"New placement keeps content but discards live presentation/session pointers");
        h.assertTrue(r.monitor.bind(r.p),"Pair after placement");r.c.command(0);
        h.assertTrue(r.c.powered&&!r.c.presenting&&r.c.storageSource.isEmpty(),"Normal first boot cannot resume copied playback/presentation");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void legacyPCRemainsStandaloneAndAmbiguousOrForeignCannotBind(GameTestHelper h){
        var r=place(h);var other=new Participant(r.l);other.setPos(r.t.south().getCenter());
        h.assertTrue(!r.monitor.bind(other),"Foreign placement may not rewire");
        var tower=CustomMusic.COMPUTER_TOWER.get();var extra=r.m.east();r.l.setBlockAndUpdate(extra,tower.defaultBlockState());tower.setPlacedBy(r.l,extra,tower.defaultBlockState(),r.p,ItemStack.EMPTY);
        h.assertTrue(!r.monitor.bind(r.p),"Ambiguous candidates rejected");
        r.l.removeBlock(extra,false);
        r.l.setBlockAndUpdate(extra,CustomMusic.COMPUTER.get().defaultBlockState());var legacy=(ComputerEntity)r.l.getBlockEntity(extra);
        legacy.command(0);
        h.assertTrue(legacy.powered&&legacy.stationReady(),"Legacy saves work without new monitor");
        h.assertTrue(r.monitor.bind(r.p),"Legacy block is never captured as modular peer");h.succeed();
    }
}
