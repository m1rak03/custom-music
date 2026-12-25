package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;
import ru.custommusic.network.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class StandaloneComputerGameTests {
    private static final class Participant extends ServerPlayer {
        BlockPos openingPos; UUID openingId; boolean disconnected;
        Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"standaloneTester"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return disconnected;}
        @Override public void displayClientMessage(net.minecraft.network.chat.Component m,boolean overlay){}
        @Override public java.util.OptionalInt openMenu(net.minecraft.world.MenuProvider provider,java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> writer){
            var buf=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),serverLevel().registryAccess());
            try{
                writer.accept(buf);buf.markReaderIndex();openingPos=buf.readBlockPos();openingId=buf.readUUID();
                if(buf.isReadable())throw new IllegalStateException("Standalone opening has unexpected extra data");
                buf.resetReaderIndex();var decoded=ComputerMenu.readOpening(31,getInventory(),buf);
                if(buf.isReadable()||decoded.computer()==null)throw new IllegalStateException("Exact standalone opening failed");
            }finally{buf.release();}
            containerMenu=provider.createMenu(31,getInventory(),this);
            return java.util.OptionalInt.of(31);
        }
    }
    private record Rig(ServerLevel l,BlockPos t,Participant p,ComputerEntity c){}
    private static Rig place(GameTestHelper h){
        var l=h.getLevel();var t=h.absolutePos(new BlockPos(1,1,1));var p=new Participant(l);p.setPos(t.south().getCenter());
        var b=CustomMusic.COMPUTER.get();l.setBlockAndUpdate(t,b.defaultBlockState());b.setPlacedBy(l,t,b.defaultBlockState(),p,ItemStack.EMPTY);
        return new Rig(l,t,p,(ComputerEntity)l.getBlockEntity(t));
    }
    private static ComputerMenu open(Rig r){
        r.l.getBlockState(r.t).useWithoutItem(r.l,r.p,new BlockHitResult(r.t.getCenter(),Direction.NORTH,r.t,false));
        return (ComputerMenu)r.p.containerMenu;
    }
    @GameTest(template="test_empty")
    public static void oneBlockComputerOpensExactMenuAndBootsWithoutMonitor(GameTestHelper h){
        var r=place(h);var menu=open(r);
        h.assertTrue(r.t.equals(r.p.openingPos)&&r.c.id.equals(r.p.openingId)&&menu.computer()==r.c,"Actual click sends exact single-block identity");
        h.assertTrue(!r.c.powered&&menu.clickMenuButton(r.p,0)&&r.c.isPowered(),"Standalone computer boots without any monitor or tower");
        h.assertTrue(menu.clickMenuButton(r.p,2)&&r.c.theme==1,"Existing desktop command path remains active");
        r.l.removeBlock(r.t,false);var b=CustomMusic.COMPUTER.get();r.l.setBlockAndUpdate(r.t,b.defaultBlockState());b.setPlacedBy(r.l,r.t,b.defaultBlockState(),r.p,ItemStack.EMPTY);
        h.assertTrue(!menu.stillValid(r.p)&&!menu.clickMenuButton(r.p,0),"Old menu cannot mutate replacement PC");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void oldModularWorldBlocksRetainDataButCannotBootRouteOrAssemble(GameTestHelper h){
        var l=h.getLevel();var t=h.absolutePos(new BlockPos(1,1,1));var m=t.east();var p=new Participant(l);p.setPos(t.south().getCenter());
        var b=CustomMusic.COMPUTER_TOWER.get();var mb=CustomMusic.COMPUTER_MONITOR.get();
        l.setBlockAndUpdate(t,b.defaultBlockState());l.setBlockAndUpdate(m,mb.defaultBlockState().setValue(ComputerMonitorBlock.ON,true));
        var tower=(ComputerEntity)l.getBlockEntity(t);var monitor=(ComputerMonitorEntity)l.getBlockEntity(m);
        var ti=UUID.randomUUID();var mi=UUID.randomUUID();
        var tn=tower.saveWithoutMetadata(l.registryAccess());tn.putUUID("Device",ti);tn.putUUID("StationPeer",mi);tn.putLong("StationPosition",m.asLong());tn.putBoolean("Powered",true);tn.putBoolean("Presenting",true);
        var mn=monitor.saveWithoutMetadata(l.registryAccess());mn.putUUID("MonitorId",mi);mn.putUUID("StationPeer",ti);mn.putLong("StationPosition",t.asLong());
        tower.loadWithComponents(tn,l.registryAccess());monitor.loadWithComponents(mn,l.registryAccess());
        h.assertTrue(!tower.powered&&!tower.presenting&&!tower.isPowered()&&tower.capabilities().isEmpty(),"Old live modular NBT cannot turn retired device on");
        h.assertTrue(tower.saveWithoutMetadata(l.registryAccess()).getUUID("StationPeer").equals(mi)&&monitor.saveWithoutMetadata(l.registryAccess()).getUUID("StationPeer").equals(ti),"Previous peer IDs preserved as inert save data");
        h.assertTrue(AudioNetworks.kind(tower.getBlockState())==null&&MediaNetworks.kind(tower.getBlockState())==null,"Retired tower cannot serve as a wired node");
        h.assertTrue(!l.getBlockState(t).useWithoutItem(l,p,new BlockHitResult(t.getCenter(),Direction.NORTH,t,false)).consumesAction(),"Retired tower interaction is inert");
        h.assertTrue(!l.getBlockState(m).useWithoutItem(l,p,new BlockHitResult(m.getCenter(),Direction.NORTH,m,false)).consumesAction(),"Retired monitor interaction is inert");
        tower.command(0);h.assertTrue(tower.createMenu(30,p.getInventory(),p)==null&&!tower.powered,"No direct command/menu bypass");
        var ticker=mb.getTicker(l,monitor.getBlockState(),CustomMusic.COMPUTER_MONITOR_ENTITY.get());ticker.tick(l,m,monitor.getBlockState(),monitor);
        h.assertTrue(!monitor.getBlockState().getValue(ComputerMonitorBlock.ON),"Old powered monitor becomes safely dark");
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void audioTargetArrowsSelectOppositeDirectionsOnThreeRealSources(GameTestHelper h){
        var r=place(h);var cable=r.t.south();r.l.setBlockAndUpdate(cable,CustomMusic.AUDIO_CABLE.get().defaultBlockState());
        for(var at:java.util.List.of(cable.west(),cable.east(),cable.south()))r.l.setBlockAndUpdate(at,CustomMusic.PLAYER.get().defaultBlockState());
        var menu=open(r);h.assertTrue(menu.clickMenuButton(r.p,0),"Boot real computer");
        var sources=r.c.connected().stream().filter(at->r.l.getBlockEntity(at) instanceof MusicEntity).toList();
        h.assertTrue(sources.size()==3&&sources.getFirst().equals(r.c.selectedSource),"Three ordered actual sources connected");
        h.assertTrue(!menu.clickMenuButton(r.p,4)&&sources.getFirst().equals(r.c.selectedSource),"Unknown command ignored");
        h.assertTrue(menu.clickMenuButton(r.p,AudioSourceNavigation.PREVIOUS)&&sources.getLast().equals(r.c.selectedSource),"Previous wraps");
        h.assertTrue(menu.clickMenuButton(r.p,AudioSourceNavigation.NEXT)&&sources.getFirst().equals(r.c.selectedSource),"Next wraps");
        h.assertTrue(menu.clickMenuButton(r.p,AudioSourceNavigation.NEXT)&&sources.get(1).equals(r.c.selectedSource),"Next selects second");
        h.assertTrue(menu.clickMenuButton(r.p,AudioSourceNavigation.PREVIOUS)&&sources.getFirst().equals(r.c.selectedSource),"Previous selects first");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void disconnectedActorCannotUseQueuedComputerControls(GameTestHelper h){
        var r=place(h);var menu=open(r);
        h.assertTrue(menu.clickMenuButton(r.p,0)&&r.c.powered,"Live owner boots PC");
        r.p.disconnected=true;
        h.assertTrue(!menu.stillValid(r.p)&&!menu.canControl(r.p)&&!menu.canSettings(r.p),"Disconnected actor loses permission before logout");
        h.assertTrue(!menu.clickMenuButton(r.p,0)&&r.c.powered,"Queued command cannot mutate PC");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void existingStandaloneSaveWorksButCopiedItemStateCannotStartPresentation(GameTestHelper h){
        var r=place(h);
        var saved=r.c.saveWithoutMetadata(r.l.registryAccess());saved.putBoolean("Powered",true);saved.putBoolean("Presenting",true);
        saved.putString("StorageSource","storage:"+UUID.randomUUID());r.c.loadWithComponents(saved,r.l.registryAccess());
        h.assertTrue(r.c.powered&&r.c.presenting&&r.c.isPowered(),"Existing standalone world remains functional");
        var b=CustomMusic.COMPUTER.get();b.setPlacedBy(r.l,r.t,r.c.getBlockState(),r.p,ItemStack.EMPTY);
        h.assertTrue(!r.c.powered&&!r.c.presenting&&r.c.desktopLayout.isEmpty()&&r.c.storageSource.isEmpty(),"New placement discards copied live session pointers");
        var menu=open(r);h.assertTrue(menu.clickMenuButton(r.p,0)&&r.c.powered&&!r.c.presenting,"Normal first boot remains available");h.succeed();
    }
}
