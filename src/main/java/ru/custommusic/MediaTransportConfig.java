package ru.custommusic;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Common, bounded transport settings; no client engine classes on a dedicated server. */
public final class MediaTransportConfig {
 public static final ModConfigSpec SPEC;
 public static final ModConfigSpec.IntValue WIDTH,HEIGHT,FPS,QUALITY,BANDWIDTH;
 public static final ModConfigSpec.BooleanValue AUTO_QUALITY;
 static {
  var b=new ModConfigSpec.Builder();b.push("screen_stream");
  WIDTH=b.defineInRange("width",1280,320,1920);HEIGHT=b.defineInRange("height",720,180,1080);
  FPS=b.defineInRange("framesPerSecond",30,5,60);QUALITY=b.defineInRange("jpegQualityPercent",82,40,95);
  AUTO_QUALITY=b.comment("Opt-in local adaptive output quality for hosted shared web walls only. Existing profile values are the manual setting and automatic ceiling.").define("autoWebWallQuality",false);
  BANDWIDTH=b.comment("Total media bandwidth per game connection, including all screens. Audio has priority.").defineInRange("bandwidthMiBPerSecond",8,1,32);
  b.pop();SPEC=b.build();
 }
 public static int value(ModConfigSpec.IntValue v){return SPEC.isLoaded()?v.get():v.getDefault();}
 public static boolean autoQuality(){return SPEC.isLoaded()?AUTO_QUALITY.get():AUTO_QUALITY.getDefault();}
 public static AdaptiveQualityPolicy.Profile profile(){return new AdaptiveQualityPolicy.Profile(value(WIDTH),value(HEIGHT),value(FPS),value(QUALITY));}
 public static long intervalNanos(){return 1_000_000_000L/value(FPS);}
 public static long bandwidth(){return value(BANDWIDTH)*1024L*1024L;}
}
