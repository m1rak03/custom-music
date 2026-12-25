package ru.custommusic;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.state.BlockState;
public enum AudioEquipment {
 SMALL("small_speaker",16),HOME("home_speaker",32),WALL("wall_speaker",48),OUTDOOR("outdoor_speaker",96),CONCERT("concert_speaker",192),ARRAY("line_array_speaker",256),SUB("subwoofer",32),AMPLIFIER("audio_amplifier",0),CONTROLLER("audio_controller",0),DJ("dj_controller",0);
 public final String id;public final int defaultRange;
 AudioEquipment(String id,int range){this.id=id;defaultRange=range;}
 /** Retained registry variant, no functional equipment role. */
 public boolean retired(){return this==DJ;}
 public boolean transport(){return this==CONTROLLER;}
 public boolean emits(){return defaultRange>0;}
 public static AudioEquipment of(BlockState state){String id=BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();for(var e:values())if(e.id.equals(id))return e;return SMALL;}
}
