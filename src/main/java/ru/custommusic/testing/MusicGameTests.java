package ru.custommusic.testing;

import ru.custommusic.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public class MusicGameTests {
    @GameTest(template = "test_empty")
    public static void playlistAndPersistence(GameTestHelper helper) {
        BlockPos relative = new BlockPos(1, 1, 1);
        helper.setBlock(relative, CustomMusic.PLAYER.get());
        MusicEntity e = (MusicEntity)helper.getLevel().getBlockEntity(helper.absolutePos(relative));
        helper.assertTrue(e != null && e.getContainerSize() == 20, "Player must have twenty slots");
        ItemStack first = new ItemStack(CustomMusic.DISC.get()), last = new ItemStack(CustomMusic.DISC.get());
        DiscData.write(first, UUID.randomUUID().toString(), "First", 30000);
        DiscData.write(last, UUID.randomUUID().toString(), "Last", 30000);
        e.setItem(0, first); e.setItem(19, last);
        e.action(0, 0); helper.assertTrue(e.playing, "Play");
        e.action(4, 10); helper.assertTrue(e.position() == 10000, "Seek forward");
        e.action(0, 0); helper.assertTrue(!e.playing && e.position() == 10000, "Pause preserves position");
        e.action(4, -10); helper.assertTrue(e.position() == 0, "Seek backwards clamps at zero");
        e.action(2, 0); helper.assertTrue(e.selected == 19 && e.playing, "Skip empty slots");
        e.action(2, 0); helper.assertTrue(e.selected == 0, "Wrap playlist");
        e.action(1, 0); helper.assertTrue(e.selected == 19, "Previous track");
        e.action(3, 5); helper.assertTrue(e.selected == 19, "Cannot select empty slot");
        e.action(3, 0); helper.assertTrue(e.selected == 0, "Select specific disc");
        e.offsetMs = 30000;
        MusicEntity.tick(helper.getLevel(), e.getBlockPos(), e.getBlockState(), e);
        helper.assertTrue(e.selected == 19 && e.position() == 0, "Advance at end of track");
        var tag = e.saveWithoutMetadata(helper.getLevel().registryAccess());
        MusicEntity restored = new MusicEntity(e.getBlockPos(), e.getBlockState());
        restored.loadWithComponents(tag, helper.getLevel().registryAccess());
        helper.assertTrue(restored.selected == 19 && restored.playing, "Persist playback");
        helper.assertTrue(DiscData.id(restored.getItem(0)).equals(DiscData.id(first)), "Persist disc metadata");
        e.removeItem(19, 1); helper.assertTrue(!e.playing, "Removing active disc stops playback");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void mixerAndLegacySave(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, CustomMusic.PLAYER.get());
        MusicEntity e = (MusicEntity)helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        ItemStack disc = new ItemStack(CustomMusic.DISC.get());
        DiscData.write(disc, UUID.randomUUID().toString(), "Legacy disc", 60000);
        e.setItem(9, disc); e.action(3, 9); e.action(4, 10);
        int revision = e.revision;
        e.action(5, 35); e.action(6, 9);
        helper.assertTrue(e.playing && e.position() == 10000 && e.revision == revision, "EQ must not restart playback");
        var saved = e.saveWithoutMetadata(helper.getLevel().registryAccess());
        MusicEntity copy = new MusicEntity(e.getBlockPos(), e.getBlockState());
        copy.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(copy.volumePercent == 35 && copy.bassDb == 9, "Persist per-block mix");
        e.action(5, 900); e.action(6, -900);
        helper.assertTrue(e.volumePercent == 100 && e.bassDb == -12, "Clamp network mixer input");
        saved.remove("volumePercent"); saved.remove("bassDb");
        copy.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(copy.volumePercent == 100 && copy.bassDb == 0, "Legacy saves retain default sound");
        helper.assertTrue(!copy.getItem(9).isEmpty() && copy.getItem(19).isEmpty(), "Legacy ten-slot inventory migrates safely");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void allTwentySlots(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, CustomMusic.PLAYER.get());
        MusicEntity e = (MusicEntity)helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        for (int i = 0; i < 20; i++) {
            ItemStack disc = new ItemStack(CustomMusic.DISC.get());
            DiscData.write(disc, UUID.randomUUID().toString(), "Track " + i, 30000);
            e.setItem(i, disc);
        }
        e.action(3, 0);
        for (int i = 1; i <= 20; i++) {
            e.action(2, 0);
            helper.assertTrue(e.selected == i % 20, "Every slot must play in sequence");
        }
        var tag = e.saveWithoutMetadata(helper.getLevel().registryAccess());
        MusicEntity restored = new MusicEntity(e.getBlockPos(), e.getBlockState());
        restored.loadWithComponents(tag, helper.getLevel().registryAccess());
        for (int i = 0; i < 20; i++) helper.assertTrue(!DiscData.id(restored.getItem(i)).isEmpty(), "Persist all twenty discs");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void writerInventory(GameTestHelper helper) {
        BlockPos pos = new BlockPos(1, 1, 1);
        helper.setBlock(pos, CustomMusic.WRITER.get());
        MusicEntity e = (MusicEntity)helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        helper.assertTrue(e.writer() && e.getContainerSize() == 1, "Writer must have one slot");
        helper.assertTrue(!e.canPlaceItem(0, new ItemStack(net.minecraft.world.item.Items.DIRT)), "Reject non-discs");
        helper.assertTrue(e.canPlaceItem(0, new ItemStack(CustomMusic.DISC.get())), "Accept disc");
        e.action(0, 0); helper.assertTrue(!e.playing, "Writer does not play music");
        helper.succeed();
    }
}

