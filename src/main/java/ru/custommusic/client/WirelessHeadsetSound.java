package ru.custommusic.client;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.client.sounds.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.valueproviders.ConstantFloat;
import ru.custommusic.*;

/** Local non-positional audio from a server-verified route; needs no client chunk. */
final class WirelessHeadsetSound extends AbstractTickableSoundInstance {
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(CustomMusic.ID, "disc_stream");
    private final String streamUrl;
    private final Path file;
    private final long startPosition;
    private volatile AudioStream stream;
    private volatile boolean cancelled;
    private volatile int serverVolume, serverBass;
    volatile String error = "";

    WirelessHeadsetSound(Path file, String streamUrl, long position, int volume, int bass) {
        super(SoundEvent.createVariableRangeEvent(ID), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.file = file;
        this.streamUrl = streamUrl;
        this.startPosition = position;
        this.serverVolume = volume;
        this.serverBass = bass;
        relative = true;
        attenuation = Attenuation.NONE;
        looping = false;
        tick();
    }

    void update(int volume, int bass) {
        serverVolume = volume;
        serverBass = bass;
        tick();
    }

    @Override public WeighedSoundEvents resolve(SoundManager manager) {
        sound = new Sound(ID, ConstantFloat.of(1), ConstantFloat.of(1), 1,
                Sound.Type.FILE, true, false, 256);
        WeighedSoundEvents events = new WeighedSoundEvents(ID, null);
        events.addSound(sound);
        return events;
    }
    @Override public boolean canStartSilent() { return true; }

    @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                AudioStream decoded = AudioDecoderBudget.open(() -> streamUrl.isEmpty()
                        ? new Mp3AudioStream(file, startPosition, () -> 0, () -> cancelled, true)
                        : LiveRadioStream.open(streamUrl, () -> 0, () -> cancelled));
                AudioStream equalized = new EqualizedStream(decoded,
                        () -> new EqualizedStream.Settings(Math.clamp(serverBass+HeadphonesClient.bass,-12,12), 0, 0, false, 120));
                stream = equalized;
                if (cancelled) equalized.close();
                return equalized;
            } catch (Exception | LinkageError ex) {
                com.mojang.logging.LogUtils.getLogger().warn("Wireless headphone stream failed: {}", ex.getClass().getSimpleName());
                if (!cancelled) error = ex.getClass().getSimpleName();
                return new AudioStream() {
                    public javax.sound.sampled.AudioFormat getFormat() {
                        return new javax.sound.sampled.AudioFormat(44100, 16, 2, true, false);
                    }
                    public java.nio.ByteBuffer read(int size) { return null; }
                    public void close() {}
                };
            }
        }, net.minecraft.Util.nonCriticalIoPool());
    }

    @Override public void tick() {
        if (cancelled || !HeadphonesClient.carried()) { stop(); return; }
        volume = (float)(Math.clamp(serverVolume, 0, 100) / 100.0
                * Math.clamp(HeadphonesClient.volume, 0, 100) / 100.0)*LocalPlaybackGain.roomGain(true);
    }
    void dispose() {
        if (cancelled) return;
        cancelled = true;
        stop();
        Minecraft.getInstance().getSoundManager().stop(this);
        AudioStream opened = stream;
        if (opened != null) try { opened.close(); } catch (IOException ignored) {}
    }
}
