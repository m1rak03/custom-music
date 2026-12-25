package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class SpeakerEqGameTests {
    @GameTest(template="test_empty")
    public static void staleEqualizerCannotAdjustReplacement(GameTestHelper h){
        var level=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,1));var state=CustomMusic.SMALL_SPEAKER.get().defaultBlockState();
        level.setBlockAndUpdate(p,state);var actor=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"eqTest"));actor.setPos(p.south().getCenter());
        var m=new SpeakerMenu(17,actor.getInventory(),p);actor.containerMenu=m;
        h.assertTrue(m.clickMenuButton(actor,8)&&m.speaker().bassDb==2,"Current speaker has real bass controls");
        level.removeBlock(p,false);level.setBlockAndUpdate(p,state);
        h.assertTrue(!m.stillValid(actor)&&!m.clickMenuButton(actor,8)&&((SpeakerEntity)level.getBlockEntity(p)).bassDb==0,"Replacing an open speaker invalidates EQ buttons");
        h.succeed();
    }
}
