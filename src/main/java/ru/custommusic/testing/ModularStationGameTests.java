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
        BlockPos receivedTower,receivedMonitor;
        UUID receivedTowerId,receivedMonitorId;
        ComputerMenu decodedOpening;
        Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"towerTester"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
        @Override public void displayClientMessage(net.minecraft.network.chat.Component m,boolean overlay){}
        @Override public java.util.OptionalInt openMenu(net.minecraft.world.MenuProvider provider,java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> writer){
            // Exercise the actual block's extended opening-data writer, not an invented pair.
            var buf=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),serverLevel().registryAccess());
            try{
                writer.accept(buf);buf.markReaderIndex();
                receivedTower=buf.readBlockPos();receivedTowerId=buf.readUUID();receivedMonitorId=buf.readUUID();receivedMonitor=buf.readBlockPos();
                if(buf.isReadable())throw new IllegalStateException("Unexpected trailing workstation opening data");
                buf.resetReaderIndex();decodedOpening=ComputerMenu.readOpening(31,getInventory(),buf);
                if(buf.isReadable())throw new IllegalStateException("Opening decoder left data unread");
            }finally{buf.release();}
            containerMenu=provider.createMenu(31,getInventory(),this);
            return java.util.OptionalInt.of(31);
        }
    }
    private record Rig(ServerLevel l,BlockPos t,BlockPos m,Participant p,ComputerEntity c,ComputerMonitorEntity monitor){}
    private static Rig place(GameTestHelper h){
        var l=h.getLevel();var t=h.absolutePos(new BlockPos(1,1,1));var m=t.east();var p=new Participant(l);p.setPos(t.south().getCenter());
        var b=CustomMusic.COMPUTER_TOWER.get();l.setBlockAndUpdate(t,b.defaultBlockState());b.setPlacedBy(l,t,b.defaultBlockState(),p,ItemStack.EMPTY);
        var screen=CustomMusic.COMPUTER_MONITOR.get();l.setBlockAndUpdate(m,screen.defaultBlockState());screen.setPlacedBy(l,m,screen.defaultBlockState(),p,ItemStack.EMPTY);
        return new Rig(l,t,m,p,(ComputerEntity)l.getBlockEntity(t),(ComputerMonitorEntity)l.getBlockEntity(m));
    }
    @GameTest(template="test_empty")
    public static void normalMonitorClickAssemblesAnUnusedSidewaysTowerAndOpensDesktop(GameTestHelper h){
        var r=place(h);r.l.setBlockAndUpdate(r.t,r.c.getBlockState().setValue(ComputerBlock.FACING,Direction.EAST));
        var hit=new net.minecraft.world.phys.BlockHitResult(r.m.getCenter(),Direction.NORTH,r.m,false);
        var other=new Participant(r.l);other.setPos(r.p.position());
        r.l.getBlockState(r.m).useWithoutItem(r.l,other,hit);
        h.assertTrue(r.monitor.station()==null&&!(other.containerMenu instanceof ComputerMenu),"Ordinary use cannot claim someone else's components");
        r.l.getBlockState(r.m).useWithoutItem(r.l,r.p,hit);
        h.assertTrue(r.monitor.station()==r.c&&r.p.containerMenu instanceof ComputerMenu,"Single ordinary click assembles differently oriented peers and opens desktop");
        h.assertTrue(r.t.equals(r.p.receivedTower)&&r.m.equals(r.p.receivedMonitor)&&r.c.id.equals(r.p.receivedTowerId)&&r.monitor.id().equals(r.p.receivedMonitorId),"Actual opening writer serialized both exact placement IDs and positions");
        h.assertTrue(r.p.decodedOpening!=null&&r.p.decodedOpening.computer()==r.c&&r.p.decodedOpening.stillValid(r.p),"Extended packet roundtrips actual opening decoder on loaded world (client sync remains separate smoke)");
        var menu=(ComputerMenu)r.p.containerMenu;
        h.assertTrue(menu.clickMenuButton(r.p,0)&&r.c.powered&&r.monitor.getBlockState().getValue(ComputerMonitorBlock.ON),"Desktop powers tower and physical monitor");
        r.l.removeBlock(r.m,false);h.assertTrue(!r.c.powered&&!menu.stillValid(r.p),"Removing monitor still revokes station and desktop");h.succeed();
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
    @GameTest(template="test_empty",batch="station_chunk_lifecycle")
    public static void temporarilyUnavailableMonitorCannotReactivateAnOldTowerMenu(GameTestHelper h){
        var r=place(h);h.assertTrue(r.monitor.bind(r.p),"Exact station paired");
        var old=(ComputerMenu)r.c.createMenu(15,r.p.getInventory(),r.p);r.p.containerMenu=old;
        h.assertTrue(old.clickMenuButton(r.p,0)&&r.c.isPowered(),"Powered active menu before peer becomes unavailable");
        // Mark the real BlockEntity unavailable without permanently detaching placement IDs.
        // This is the ordinary removed flag checked by StationLinks.loaded, not a forced chunk load.
        r.monitor.setRemoved();
        h.assertTrue(!r.c.stationReady()&&!r.c.isPowered()&&!old.stillValid(r.p),"Unavailable peer cannot serve an active station");
        net.minecraft.world.level.block.entity.BlockEntityTicker<ComputerEntity> ticker=CustomMusic.COMPUTER_TOWER.get().getTicker(r.l,r.c.getBlockState(),CustomMusic.COMPUTER_ENTITY.get());
        ticker.tick(r.l,r.t,r.c.getBlockState(),r.c);
        h.assertTrue(!r.c.powered,"Actual tower ticker powers down while peer is unavailable");
        // A removed BE may have been evicted by the loaded-chunk lookup.
        // Re-register the SAME native object; clearing its flag alone does not restore chunk membership.
        r.monitor.clearRemoved();
        r.l.setBlockEntity(r.monitor);
        h.assertTrue(r.l.getBlockEntity(r.m)==r.monitor&&!r.monitor.isRemoved(),"Same monitor re-registered in loaded chunk");
        h.assertTrue(r.monitor.station()==r.c&&r.c.stationReady()&&!r.c.powered,"Reciprocal physical pair may become available again, without auto boot");
        h.assertTrue(!old.stillValid(r.p)&&!old.clickMenuButton(r.p,0),"Old tower menu must not revive after transient loss");
        var fresh=(ComputerMenu)r.c.createMenu(16,r.p.getInventory(),r.p);r.p.containerMenu=fresh;
        h.assertTrue(fresh.stillValid(r.p)&&fresh.clickMenuButton(r.p,0)&&r.c.powered,"Fresh explicitly opened session may boot restored station");h.succeed();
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
