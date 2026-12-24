package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;
import java.util.UUID;

/** Exercises the real, existing read-only menu projection and the exact model used by the client. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class SetupLessonGameTests {
    @GameTest(template="test_empty",batch="setup_lesson")
    public static void verifiesRealCableAndDisplayWithoutChangingTheirState(GameTestHelper h){
        var level=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"setupLesson"));
        player.setPos(p.getCenter());
        level.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
        level.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
        var computer=(ComputerEntity)level.getBlockEntity(p);computer.owner=player.getUUID();computer.powered=true;
        var display=(DisplayEntity)level.getBlockEntity(p.east(2));display.owner=player.getUUID();
        MediaNetworks.flush(level);
        player.containerMenu=new ComputerMenu(69,player.getInventory(),p);
        var req=new MediaNetworkMapNetwork.Request(p,computer.id,69,801);
        var original=display.saveWithoutMetadata(level.registryAccess()).copy();
        var input=MediaDiagnosticsSnapshotAdapter.fromSnapshot(MediaNetworkMapNetwork.snapshot(player,req));
        var lesson=new SetupLesson(0);lesson.bind(input);
        h.assertTrue(lesson.choose(input,0),"Current powered anchor exercises first step");
        int cable=lesson.target(input);h.assertTrue(cable>=0&&input.nodes().get(cable).kind()==MediaNetworkDiagnostics.Kind.CABLE&&lesson.choose(input,cable),"Only actual cable exposed by server advances wiring step");
        int screen=lesson.target(input);h.assertTrue(screen>=0&&input.nodes().get(screen).kind()==MediaNetworkDiagnostics.Kind.DISPLAY&&lesson.choose(input,screen),"Actual connected display identified");
        h.assertTrue(!lesson.answer(input,false)&&lesson.answer(input,true),"Route reported connected, not proof of playback");
        h.assertTrue(original.equals(display.saveWithoutMetadata(level.registryAccess())),"Lesson changed no display settings");
        level.removeBlock(p.east(),false);MediaNetworks.flush(level);
        var now=MediaDiagnosticsSnapshotAdapter.fromSnapshot(MediaNetworkMapNetwork.snapshot(player,req));
        lesson.back();lesson.bind(now);
        h.assertTrue(lesson.target(now)==-1&&!lesson.answer(input,true)&&!lesson.answer(now,true),"Removed cable does not leave a ghost solution");
        player.containerMenu=player.inventoryMenu;
        h.assertTrue(MediaNetworkMapNetwork.snapshot(player,req)==null,"Closed menu cannot refresh evidence");
        h.succeed();
    }
}
