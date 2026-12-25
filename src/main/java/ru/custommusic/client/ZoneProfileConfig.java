package ru.custommusic.client;

import ru.custommusic.LocalZoneConfig;

/** Only client-local listening preferences. Never mutates a device or changes the playback session. */
final class ZoneProfileConfig {
 private ZoneProfileConfig(){}
 static ZoneProfiles.Tone read(){
   if(!LocalZoneConfig.SPEC.isLoaded())throw new IllegalStateException("Profile settings not loaded");
   return new ZoneProfiles.Tone(LocalZoneConfig.FADE_MS.get(),LocalZoneConfig.OUTSIDE_PERCENT.get(),LocalZoneConfig.PROFILE.get(),
       LocalZoneConfig.CUSTOM_BASS.get(),LocalZoneConfig.CUSTOM_MID.get(),LocalZoneConfig.CUSTOM_TREBLE.get());
 }
 private static void stage(ZoneProfiles.Tone t){
   LocalZoneConfig.FADE_MS.set(t.fade());LocalZoneConfig.OUTSIDE_PERCENT.set(t.outside());LocalZoneConfig.PROFILE.set(t.preset());
   LocalZoneConfig.CUSTOM_BASS.set(t.bass());LocalZoneConfig.CUSTOM_MID.set(t.mid());LocalZoneConfig.CUSTOM_TREBLE.set(t.treble());
 }
 static boolean apply(ZoneProfiles.Tone next){
   final ZoneProfiles.Tone before;try{before=read();}catch(RuntimeException unavailable){return false;}
   if(before.equals(next))return true;
   try{stage(next);LocalZoneConfig.SPEC.save();if(!read().equals(next))throw new IllegalStateException();return true;}
   catch(RuntimeException failure){
     try{stage(before);LocalZoneConfig.SPEC.save();}catch(RuntimeException recoveryFailed){/* report failure, never success */}
     return false;
   }finally{LocalZoneAudio.refreshFloor();}
 }
}
