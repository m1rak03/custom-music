package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class ScheduleControllerGameTests {
    private static final class Participant extends ServerPlayer {
        Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"clockTester"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
    }
    private record Rig(ServerLevel l,BlockPos c,BlockPos t,Participant actor,ScheduleControllerEntity clock,ScheduleControllerMenu menu,SpeakerEntity speaker){}
    private static Rig setup(GameTestHelper h){
        var l=h.getLevel();var c=h.absolutePos(new BlockPos(1,1,1));var t=c.east();var p=new Participant(l);p.setPos(c.south().getCenter());
        var b=CustomMusic.SCHEDULE_CONTROLLER.get();var state=b.defaultBlockState();l.setBlockAndUpdate(c,state);b.setPlacedBy(l,c,state,p,ItemStack.EMPTY);
        l.setBlockAndUpdate(t,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());var speaker=(SpeakerEntity)l.getBlockEntity(t);
        var remote=new ItemStack(CustomMusic.POCKET_REMOTE.get());PocketRemoteItem.writeLink(remote,new PocketRemoteLink(p.getUUID(),l.dimension().location(),t,speaker.placedOutputId(),PocketRemoteLink.Kind.SPEAKER));
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,remote);
        var clock=(ScheduleControllerEntity)l.getBlockEntity(c);var menu=(ScheduleControllerMenu)clock.createMenu(42,p.getInventory(),p);p.containerMenu=menu;
        return new Rig(l,c,t,p,clock,menu,speaker);
    }
    /** Register only a connection-free UUID lookup fixture. No sockets or media. Restore in finally. */
    @SuppressWarnings("unchecked")
    private static void withLookup(Rig r,Runnable test){
        try {
            var list=r.l.getServer().getPlayerList();
            var field=net.minecraft.server.players.PlayerList.class.getDeclaredField("playersByUUID");field.setAccessible(true);
            var map=(Map<UUID,ServerPlayer>)field.get(list);
            if(map.putIfAbsent(r.actor.getUUID(),r.actor)!=null)throw new AssertionError("UUID collision");
            try{if(list.getPlayer(r.actor.getUUID())!=r.actor)throw new AssertionError("No online actor");test.run();}
            finally{map.remove(r.actor.getUUID(),r.actor);}
        }catch(ReflectiveOperationException e){throw new AssertionError("Player registry fixture unavailable",e);}
    }
    @GameTest(template="test_empty")
    public static void executesExactTickAndDoesNotReplayOnReload(GameTestHelper h){
        var r=setup(h);withLookup(r,()->{
            h.assertTrue(r.menu.clickMenuButton(r.actor,0)&&r.menu.clickMenuButton(r.actor,2),"Held target binds and explicitly arms");
            h.assertTrue(r.l.getBlockState(r.c).getValue(ScheduleControllerBlock.ARMED),"Physical armed lamp");
            r.clock.tick(17999);h.assertTrue(r.speaker.enabled,"No early execution");
            r.clock.tick(18000);h.assertTrue(!r.speaker.enabled,"Due-time action shuts down only selected speaker");
            var tag=r.clock.saveWithoutMetadata(r.l.registryAccess());r.speaker.enabled=true;
            r.clock.loadWithComponents(tag,r.l.registryAccess());r.clock.tick(18000);h.assertTrue(r.speaker.enabled,"Save/reload cannot repeat same day");
            r.clock.tick(42001);h.assertTrue(r.speaker.enabled,"No catch-up after sleep/unload");
            r.clock.tick(66000);h.assertTrue(!r.speaker.enabled,"Next exact eligible day executes");
            var update=r.clock.getUpdateTag(r.l.registryAccess());
            h.assertTrue(!update.contains("Link")&&!update.contains("Owner"),"Public tracking data never contains private target or owner");
        });h.succeed();
    }
    @GameTest(template="test_empty")
    public static void volumeCeilingIsNeverABoostAndEditsDisarm(GameTestHelper h){
        var r=setup(h);withLookup(r,()->{
            h.assertTrue(r.menu.clickMenuButton(r.actor,0)&&r.menu.clickMenuButton(r.actor,10)&&r.menu.clickMenuButton(r.actor,2),"Cap mode armed");
            r.clock.tick(18000);h.assertTrue(r.speaker.volumePercent==40&&r.speaker.enabled,"Only cap volume, do not toggle power");
            r.speaker.volumePercent=12;r.clock.tick(42000);h.assertTrue(r.speaker.volumePercent==12,"Never raise quieter equipment");
            h.assertTrue(r.menu.clickMenuButton(r.actor,5)&&!r.l.getBlockState(r.c).getValue(ScheduleControllerBlock.ARMED),"Set new tick disarms physically");
            r.speaker.volumePercent=90;r.clock.tick(67000);h.assertTrue(r.speaker.volumePercent==90,"Edits do not accidentally arm");
        });h.succeed();
    }
    @GameTest(template="test_empty")
    public static void offlineAndReplacementAndStaleControllerRejected(GameTestHelper h){
        var r=setup(h);h.assertTrue(r.menu.clickMenuButton(r.actor,0)&&r.menu.clickMenuButton(r.actor,2),"Armed for real device");
        r.clock.tick(18000);h.assertTrue(r.speaker.enabled,"Offline actor cannot mutate target");
        withLookup(r,()->{
            r.clock.tick(18000);h.assertTrue(r.speaker.enabled,"No same-day retry on login");
            r.l.removeBlock(r.t,false);r.l.setBlockAndUpdate(r.t,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
            var replacement=(SpeakerEntity)r.l.getBlockEntity(r.t);r.clock.tick(42000);h.assertTrue(replacement.enabled,"Replacement UUID never operated");
            r.l.removeBlock(r.c,false);r.l.setBlockAndUpdate(r.c,CustomMusic.SCHEDULE_CONTROLLER.get().defaultBlockState());
            h.assertTrue(!r.menu.stillValid(r.actor)&&!r.menu.clickMenuButton(r.actor,2),"Replacement controller cannot inherit menu");
        });h.succeed();
    }
    @GameTest(template="test_empty")
    public static void privateControllerRejectsOtherActorAndRemoteFromWrongDimension(GameTestHelper h){
        var r=setup(h);var other=new Participant(r.l);other.setPos(r.c.south().getCenter());
        h.assertTrue(r.clock.createMenu(43,other.getInventory(),other)==null,"Bystander cannot open a private controller");
        var remote=r.actor.getMainHandItem();var link=PocketRemoteItem.link(remote);
        PocketRemoteItem.writeLink(remote,new PocketRemoteLink(link.holder(),ResourceLocation.parse("minecraft:the_nether"),link.pos(),link.device(),link.kind()));
        h.assertTrue(!r.menu.clickMenuButton(r.actor,0)&&!r.menu.clickMenuButton(r.actor,2),"Other dimension cannot bind or arm");
        h.succeed();
    }
}
