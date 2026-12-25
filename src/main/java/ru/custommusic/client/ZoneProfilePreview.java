package ru.custommusic.client;

import java.util.function.BooleanSupplier;

/** One transient local EQ/gain overlay, available only while its captured menu selection remains fresh. */
final class ZoneProfilePreview {
 private ZoneProfiles.Tone tone;
 private BooleanSupplier valid;
 ZoneProfiles.Tone active(){return tone;}
 boolean start(ZoneProfiles.Tone next,BooleanSupplier valid,Runnable refresh){
   if(next==null||valid==null||!valid.getAsBoolean())return false;
   this.tone=next;this.valid=valid;refresh.run();return true;
 }
 void validate(Runnable refresh){if(valid!=null&&!valid.getAsBoolean())stop(refresh);}
 void stop(Runnable refresh){if(tone==null)return;forget();refresh.run();}
 void forget(){tone=null;valid=null;}
}
