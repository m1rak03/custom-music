package ru.custommusic.network;
import net.neoforged.neoforge.common.ModConfigSpec;
public final class AudioNetworkConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue CABLES,DEVICES,VIDEO_SESSIONS,VIDEO_WATCHES;
    static{var b=new ModConfigSpec.Builder();b.comment("Loaded cable component limits. Oversized networks are disabled.").push("audio_network");CABLES=b.defineInRange("maxCableSegments",256,1,65536);DEVICES=b.defineInRange("maxDevices",64,1,4096);b.pop();b.push("media_session_limits");VIDEO_SESSIONS=b.defineInRange("maxActiveVideoSessions",64,1,1024);VIDEO_WATCHES=b.defineInRange("maxVideoWatchesPerPlayer",8,1,32);b.pop();SPEC=b.build();}
}
