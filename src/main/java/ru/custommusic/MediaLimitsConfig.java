package ru.custommusic;
import net.neoforged.neoforge.common.ModConfigSpec;
/** Client resource ceilings; server HTTP/cable limits are configured separately. */
public final class MediaLimitsConfig {
 public static final ModConfigSpec.BooleanValue FPS_SAVING,CONNECTION_ALERTS;
 public static final ModConfigSpec SPEC;public static final ModConfigSpec.IntValue VIDEO,AUDIO,OUTPUTS,BROWSERS,WIDTH,HEIGHT;
 static{var b=new ModConfigSpec.Builder();b.push("media_limits");FPS_SAVING=b.define("fpsSaving",false);CONNECTION_ALERTS=b.define("showConnectionAlerts",true);VIDEO=b.defineInRange("maxVideoDecoders",4,1,32);AUDIO=b.defineInRange("maxAudioDecoders",8,1,64);OUTPUTS=b.defineInRange("maxAudioOutputs",32,1,128);BROWSERS=b.defineInRange("maxBrowserSurfaces",8,1,32);WIDTH=b.defineInRange("maxVideoTextureWidth",1280,320,3840);HEIGHT=b.defineInRange("maxVideoTextureHeight",720,180,2160);b.pop();SPEC=b.build();}
 public static boolean fpsSaving(){return SPEC.isLoaded()?FPS_SAVING.get():FPS_SAVING.getDefault();}
 public static int value(ModConfigSpec.IntValue v){return SPEC.isLoaded()?v.get():v.getDefault();}
}
