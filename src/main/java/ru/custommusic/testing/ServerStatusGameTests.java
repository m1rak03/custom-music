package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ServerStatusGameTests {
    @GameTest(template="test_empty",batch="server_status")
    public static void realServerTimingAndCurrentMenuGate(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(2,1,2));
        level.setBlockAndUpdate(pos,CustomMusic.COMPUTER.get().defaultBlockState());
        var computer=(ComputerEntity)level.getBlockEntity(pos);
        var actor=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"statusReader"));actor.setPos(pos.getCenter());
        computer.owner=actor.getUUID();computer.powered=true;
        var menu=new ComputerMenu(71,actor.getInventory(),pos);
        var req=new ServerStatusNetwork.Request(pos,computer.id,71,901);
        h.assertTrue(ServerStatusNetwork.snapshot(actor,req)==null,"Cannot request without the current computer menu");
        actor.containerMenu=menu;
        var actual=ServerStatusNetwork.snapshot(actor,req);
        h.assertTrue(actual!=null&&actual.request().equals(req),"Authorized current computer menu receives a bound reply");
        var server=level.getServer();
        h.assertTrue(actual.reading().equals(ServerStatusNetwork.reading(server))&&actual.reading().processedTicks()==server.getTickCount(),
            "Report is obtained from the real logical server, not nominal 20 TPS");
        h.assertTrue(actual.reading().budgetMicros()==server.tickRateManager().nanosecondsPerTick()/1000,"Current tick configuration supplies the budget");
        var buffer=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),level.registryAccess());
        try{
            ServerStatusNetwork.Snapshot.CODEC.encode(buffer,actual);
            h.assertTrue(buffer.readableBytes()<80&&actual.equals(ServerStatusNetwork.Snapshot.CODEC.decode(buffer))&&!buffer.isReadable(),"Bounded scalar packet round-trips");
        }finally{buffer.release();}
        h.assertTrue(ServerStatusNetwork.snapshot(actor,new ServerStatusNetwork.Request(pos,computer.id,72,901))==null,"Wrong menu ID denied");
        h.assertTrue(ServerStatusNetwork.snapshot(actor,new ServerStatusNetwork.Request(pos,UUID.randomUUID(),71,901))==null,"Wrong device denied");
        h.assertTrue(ServerStatusNetwork.snapshot(actor,new ServerStatusNetwork.Request(pos.east(),computer.id,71,901))==null,"Wrong position denied");
        actor.setPos(pos.east(16).getCenter());h.assertTrue(ServerStatusNetwork.snapshot(actor,req)==null,"Out-of-range menu denied");
        actor.setPos(pos.getCenter());computer.powered=false;
        h.assertTrue(ServerStatusNetwork.snapshot(actor,req)==null,"Powered-off computer denied");
        h.succeed();
    }
}
