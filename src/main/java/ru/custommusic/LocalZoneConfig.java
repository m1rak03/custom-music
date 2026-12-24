package ru.custommusic;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Local listening preferences, never server data. The actual zone is never persisted. */
public final class LocalZoneConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue FADE_MS,OUTSIDE_PERCENT,CUSTOM_BASS,CUSTOM_MID,CUSTOM_TREBLE;
    public static final ModConfigSpec.EnumValue<AcousticZoneProfile.Preset> PROFILE;
    static{
        var b=new ModConfigSpec.Builder();
        b.push("listening_zone");
        FADE_MS=b.defineInRange("fadeMillis",600,100,2000);
        OUTSIDE_PERCENT=b.defineInRange("otherVisibleGroupsVolumePercent",25,0,100);
        PROFILE=b.defineEnum("acousticProfile",AcousticZoneProfile.Preset.LEGACY);
        CUSTOM_BASS=b.defineInRange("customBassOffsetDb",0,-6,6);
        CUSTOM_MID=b.defineInRange("customMidOffsetDb",0,-6,6);
        CUSTOM_TREBLE=b.defineInRange("customTrebleOffsetDb",0,-6,6);
        b.pop();SPEC=b.build();
    }
    private LocalZoneConfig(){}
    public static int value(ModConfigSpec.IntValue v){return SPEC.isLoaded()?v.get():v.getDefault();}
    public static AcousticZoneProfile.Preset profile(){return SPEC.isLoaded()?PROFILE.get():PROFILE.getDefault();}
    public static AcousticZoneProfile.Offsets offsets(){
        var profile=profile();
        return profile.offsets(profile==AcousticZoneProfile.Preset.CUSTOM?
            new AcousticZoneProfile.Offsets(value(CUSTOM_BASS),value(CUSTOM_MID),value(CUSTOM_TREBLE)):null);
    }
}
