package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;

/** No media or external transport. Uses the real vanilla-block edit / map snapshot entry point. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ConnectionLoadGameTests {
    @GameTest(template="test_empty",batch="custommusic_visible_load")
    public static void severedCableChangesOnlyTheVisibleCountsAndDebounces(GameTestHelper h){
        var l=h.getLevel();var pos=h.absolutePos(new BlockPos(2,1,2));
        var actor=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"loadReader"));actor.setPos(pos.getCenter());
        l.setBlockAndUpdate(pos,CustomMusic.COMPUTER.get().defaultBlockState());
        l.setBlockAndUpdate(pos.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(pos.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
        var c=(ComputerEntity)l.getBlockEntity(pos);c.owner=actor.getUUID();c.powered=true;
        var d=(DisplayEntity)l.getBlockEntity(pos.east(2));d.owner=actor.getUUID();d.enabled=true;
        MediaNetworks.flush(l);actor.containerMenu=new ComputerMenu(24,actor.getInventory(),pos);
        var req=new MediaNetworkMapNetwork.Request(pos,c.id,24,1);
        var before=VisibleConnectionAdapter.read(MediaNetworkMapNetwork.snapshot(actor,req),256,64);
        h.assertTrue(before.cables()==1&&before.devices()==2&&before.links()==2&&before.routes()==1,"Actual connected fixture appears in visible topology");
        var monitor=new VisibleConnectionMonitor();
        h.assertTrue(monitor.observe(before,0,true)==0,"Initial reading is not a disconnection");
        l.setBlockAndUpdate(pos.east(),Blocks.AIR.defaultBlockState());MediaNetworks.flush(l);
        var after=VisibleConnectionAdapter.read(MediaNetworkMapNetwork.snapshot(actor,req),256,64);
        h.assertTrue(after.cables()==0&&after.devices()==1&&after.links()==0&&after.routes()==0,"Removed route and disconnected screen are not enumerated");
        h.assertTrue(monitor.observe(after,1500,true)==0&&monitor.observe(after,3000,true)==VisibleConnectionMonitor.FEWER_ROUTES,"Stable reduction produces exactly one notice without naming missing devices");
        l.setBlockAndUpdate(pos.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());MediaNetworks.flush(l);
        var restored=VisibleConnectionAdapter.read(MediaNetworkMapNetwork.snapshot(actor,req),256,64);
        h.assertTrue(monitor.observe(restored,14000,true)==0&&monitor.observe(restored,15500,true)==VisibleConnectionMonitor.ROUTES_RECOVERED,"Reattached route is confirmed before recovery");
        h.succeed();
    }
}
