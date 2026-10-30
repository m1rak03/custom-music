package ru.custommusic.testing;
import ru.custommusic.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.gametest.*;
@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public class LiveRadioGameTests {
    @GameTest(template="test_empty")
    public static void liveTuningAndPersistence(GameTestHelper helper) {
        BlockPos pos=new BlockPos(1,1,1);helper.setBlock(pos,CustomMusic.RADIO.get());
        MusicEntity radio=(MusicEntity)helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        radio.tuneRadio("https://example.com/live.mp3","Тестовая станция",1017);
        helper.assertTrue(radio.liveRadio() && radio.playing && radio.radioFrequency==1017,"Tuning starts live mode without a disc");
        int revision=radio.revision;radio.action(5,42);radio.action(6,3);
        helper.assertTrue(radio.revision==revision,"Mixer does not reconnect the broadcast");
        radio.offsetMs=600000;MusicEntity.tick(helper.getLevel(),radio.getBlockPos(),radio.getBlockState(),radio);
        helper.assertTrue(radio.liveRadio() && radio.playing,"Live broadcast never advances to a nonexistent disc");
        radio.action(4,-10);radio.action(2,0);helper.assertTrue(radio.liveRadio(),"Live transport cannot seek or skip into disc mode");
        radio.action(0,0);helper.assertTrue(!radio.playing,"Live stream pauses");radio.action(0,0);helper.assertTrue(radio.playing,"Live stream resumes without a disc");
        var saved=radio.saveWithoutMetadata(helper.getLevel().registryAccess());MusicEntity copy=new MusicEntity(radio.getBlockPos(),radio.getBlockState());copy.loadWithComponents(saved,helper.getLevel().registryAccess());
        helper.assertTrue(copy.liveRadio() && copy.radioName.equals("Тестовая станция") && copy.radioFrequency==1017 && copy.volumePercent==42,"Station and mixer persist");
        radio.tuneRadio("","",875);helper.assertTrue(!radio.liveRadio() && !radio.playing,"Clearing live mode stops radio");helper.succeed();
    }
}
