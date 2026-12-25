package ru.custommusic.testing;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.custommusic.CustomMusic;
import ru.custommusic.MusicEntity;
import ru.custommusic.SpeakerEntity;
import ru.custommusic.network.AudioNetworks;

/** Live /data-style load is distinct from a fresh chunk's onLoad lifecycle. */
@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class LiveSpeakerRouteGameTests {
    private static CompoundTag withStaleSource(SpeakerEntity speaker,MusicEntity stale,BlockPos preferred){
        var lookup=speaker.getLevel().registryAccess();
        var tag=speaker.saveWithoutMetadata(lookup);
        tag.putLong("Source",stale.getBlockPos().asLong());
        tag.putLong("PreferredSource",preferred.asLong());
        tag.putString("NetworkState","connected");
        tag.put("SourceData",stale.getUpdateTag(lookup));
        tag.putBoolean("SourceRadio",true);
        return tag;
    }
    private static boolean hasNoActiveSource(SpeakerEntity speaker){
        var tracking=speaker.getUpdateTag(speaker.getLevel().registryAccess());
        return speaker.source==null&&speaker.sourceEntity()==null&&"pending".equals(speaker.networkState)
            &&!tracking.contains("Source")&&!tracking.contains("SourceData")&&!tracking.getBoolean("SourceRadio");
    }
    @GameTest(template="test_empty",batch="retired_wireless")
    public static void existingLoadedSpeakerNeverTrustsHistoricalSourceNbt(GameTestHelper h){
        var l=h.getLevel();var b=h.absolutePos(new BlockPos(1,1,1));var output=b.east(3);var otherPos=b.south(3);
        l.setBlockAndUpdate(b,CustomMusic.RADIO.get().defaultBlockState());
        l.setBlockAndUpdate(otherPos,CustomMusic.RADIO.get().defaultBlockState());
        l.setBlockAndUpdate(output,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var radio=(MusicEntity)l.getBlockEntity(b);var other=(MusicEntity)l.getBlockEntity(otherPos);
        var speaker=(SpeakerEntity)l.getBlockEntity(output);speaker.volumePercent=37;AudioNetworks.flush(l);
        h.assertTrue(speaker.sourceEntity()==null,"Initial disconnected output has no route");
        // Native loadWithComponents on the exact existing loaded entity; intentionally no onLoad call.
        speaker.loadWithComponents(withStaleSource(speaker,radio,b),l.registryAccess());
        h.assertTrue(hasNoActiveSource(speaker)&&b.equals(speaker.preferredSource)&&speaker.volumePercent==37,
            "The live server immediately drops the spoofed route and tracking snapshot, preserving settings/preferences");
        AudioNetworks.flush(l);
        h.assertTrue(speaker.sourceEntity()==null&&"no_source".equals(speaker.networkState),
            "Revalidation never restores a disconnected historical wireless source");
        l.setBlockAndUpdate(b.east(),CustomMusic.AUDIO_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(b.east(2),CustomMusic.AUDIO_CABLE.get().defaultBlockState());
        AudioNetworks.flush(l);h.assertTrue(speaker.sourceEntity()==radio,"A real wire has established the legitimate route");
        speaker.loadWithComponents(withStaleSource(speaker,other,b),l.registryAccess());
        h.assertTrue(hasNoActiveSource(speaker),"A second NBT write cannot substitute an unrelated active source");
        AudioNetworks.flush(l);
        h.assertTrue(speaker.sourceEntity()==radio&&b.equals(speaker.preferredSource)&&speaker.volumePercent==37,
            "Already-live wired source revalidates on the same entity without cable edits or onLoad");
        h.succeed();
    }
}
