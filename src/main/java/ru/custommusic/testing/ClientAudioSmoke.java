package ru.custommusic.testing;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import ru.custommusic.*;
import ru.custommusic.client.MusicSound;
import java.nio.file.*;
import java.io.*;
import java.util.*;

/** Dev-only: real Minecraft/OpenAL smoke test using silent MP3, excluded from release JAR. */
@EventBusSubscriber(modid = CustomMusic.ID, value = Dist.CLIENT)
public class ClientAudioSmoke {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static int ticks, startedAt, waiting;
    private static final java.util.concurrent.atomic.AtomicInteger attached = new java.util.concurrent.atomic.AtomicInteger();
    private static MusicSound left, right;
    @SubscribeEvent public static void attached(PlayStreamingSourceEvent event) {
        if (Boolean.getBoolean("custommusic.smokeTest") && event.getSound() instanceof MusicSound) attached.incrementAndGet();
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("custommusic.smokeTest")) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (mc.getOverlay() != null) return;
            if (mc.screen != null && mc.screen.getClass().getSimpleName().contains("Accessibility")) mc.setScreen(new TitleScreen());
            if (!(mc.screen instanceof TitleScreen)) {
                if (++waiting > 600) throw new IllegalStateException("Unexpected screen: " + mc.screen);
                return;
            }
            ticks++;
            if (ticks == 30) {
                ClientModelChecks.verify(mc);
                if (mc.getBlockRenderer().getBlockModel(CustomMusic.PLAYER.get().defaultBlockState()) == mc.getModelManager().getMissingModel()
                    || mc.getBlockRenderer().getBlockModel(CustomMusic.WRITER.get().defaultBlockState()) == mc.getModelManager().getMissingModel()
                    || mc.getBlockRenderer().getBlockModel(CustomMusic.RADIO.get().defaultBlockState()) == mc.getModelManager().getMissingModel()
                    || mc.getBlockRenderer().getBlockModel(CustomMusic.ENGINEERING.get().defaultBlockState()) == mc.getModelManager().getMissingModel())
                    throw new IllegalStateException("Missing block models");
                Path path = mc.gameDirectory.toPath().resolve("smoke-silence.mp3");
                try (OutputStream out = Files.newOutputStream(path)) {
                    byte[] frame = new byte[417]; frame[0] = (byte)0xff; frame[1] = (byte)0xfb; frame[2] = (byte)0x90;
                    for (int i = 0; i < 800; i++) out.write(frame);
                }
                left = create(-4, path); right = create(4, path);
                mc.getSoundManager().play(left); mc.getSoundManager().play(right); startedAt = ticks;
                LOGGER.info("CUSTOMMUSIC_SMOKE: two voices requested; active={} / {}; channels={}", mc.getSoundManager().isActive(left),
                    mc.getSoundManager().isActive(right), mc.getSoundManager().getDebugString());
            }
            if (left != null && ticks - startedAt >= 80) {
                if (attached.get() < 2 || !mc.getSoundManager().isActive(left) || !mc.getSoundManager().isActive(right)
                        || !left.error.isEmpty() || !right.error.isEmpty())
                    throw new IllegalStateException("Two simultaneous OpenAL streams were not active. Attached=" + attached
                        + " leftError=" + left.error + " rightError=" + right.error + " channels=" + mc.getSoundManager().getDebugString());
                left.dispose();
                if (!mc.getSoundManager().isActive(right)) throw new IllegalStateException("Stopping left stopped right");
                right.dispose();
                LOGGER.info("CUSTOMMUSIC_SMOKE PASS: two real OpenAL streams attached; one stopped independently; models loaded");
                Files.writeString(mc.gameDirectory.toPath().resolve("audio-smoke-result.txt"),
                    "PASS: two independent real OpenAL streams attached and active; stopping one preserved the other; block models loaded.");
                mc.stop();
            }
        } catch (Exception ex) {
            LOGGER.error("CUSTOMMUSIC_SMOKE FAIL", ex);
            try { Files.writeString(mc.gameDirectory.toPath().resolve("audio-smoke-result.txt"), "FAIL: " + ex); }
            catch (IOException saveError) { LOGGER.error("Cannot write smoke result", saveError); }
            mc.stop();
        }
    }
    private static MusicSound create(int x, Path path) {
        MusicEntity e = new MusicEntity(new BlockPos(x, 0, -4), CustomMusic.PLAYER.get().defaultBlockState());
        ItemStack disc = new ItemStack(CustomMusic.DISC.get());
        DiscData.write(disc, UUID.randomUUID().toString(), "Silent smoke", 20000);
        e.setItem(0, disc); e.playing = true;
        return new MusicSound(e, path);
    }
}
