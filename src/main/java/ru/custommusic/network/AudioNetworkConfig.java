package ru.custommusic.network;
import net.neoforged.neoforge.common.ModConfigSpec;
public final class AudioNetworkConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue CABLES,DEVICES;
    static{var b=new ModConfigSpec.Builder();b.comment("Loaded cable component limits. Oversized networks are disabled.").push("audio_network");CABLES=b.defineInRange("maxCableSegments",256,1,65536);DEVICES=b.defineInRange("maxDevices",64,1,4096);b.pop();SPEC=b.build();}
}
