package ru.custommusic.client;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.nio.file.*;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.AcousticZoneProfile.Preset;

class ZoneProfilesTest {
 @TempDir Path dir;
 final ZoneProfiles.Tone tone=new ZoneProfiles.Tone(550,31,Preset.CUSTOM,-4,2,6);
 @Test void previewIsTransientAndRevertsToStoredSettingsOnLostAuthority(){
   var p=new ZoneProfilePreview();boolean[] fresh={false};int[] changes={0};
   assertFalse(p.start(tone,()->fresh[0],()->changes[0]++));
   assertNull(p.active());fresh[0]=true;
   assertTrue(p.start(tone,()->fresh[0],()->changes[0]++));assertEquals(tone,p.active());
   assertEquals(1,changes[0]);fresh[0]=false;p.validate(()->changes[0]++);assertNull(p.active());assertEquals(2,changes[0]);
   p.stop(()->changes[0]++);assertEquals(2,changes[0]);
 }
 @Test void appliedAndRevertedTonesDriveRealMixerWithoutStartingPlayback(){
   var p=new ZoneProfilePreview();var mixer=new ZoneGainMixer<Object>();var a=new Object();var b=new Object();
   long[] clock={0};Runnable refresh=()->{var t=p.active()!=null?p.active():ZoneProfiles.Tone.DEFAULT;mixer.retarget(t.outside()/100f,t.fade(),clock[0]);};
   assertTrue(mixer.select(List.of(a,b),List.of(a),.25f,600,0));clock[0]=600;
   assertEquals(.25f,mixer.gain(b,clock[0]),.001f);
   assertTrue(p.start(tone,()->true,refresh));assertEquals(.25f,mixer.gain(b,clock[0]),.001f);
   assertEquals(.31f,mixer.gain(b,clock[0]+550),.001f);assertEquals(1f,mixer.gain(a,10000));
   assertEquals(-4,p.active().offsets().bass());clock[0]+=550;p.stop(refresh);
   assertEquals(.31f,mixer.gain(b,clock[0]),.001f);assertEquals(.25f,mixer.gain(b,clock[0]+600),.001f);
 }
 @Test void boundedAndExplicitNames(){
   var empty=ZoneProfiles.Book.empty();var b=empty.add(" Cafe\u0301 ",tone);
   assertEquals("Café",b.rows().getFirst().name());assertTrue(empty.rows().isEmpty());
   for(String n:List.of("CAFÉ","../etc","abc\nxyz","a\u202eb","https://a.com","","x".repeat(33)))assertThrows(IllegalArgumentException.class,()->b.add(n,tone),n);
   assertEquals("Зал 2",b.rename(0,"Зал 2").rows().getFirst().name());
   assertEquals(empty,b.remove(0));
   var full=empty;for(int i=0;i<16;i++)full=full.add("p "+i,tone);var max=full;
   assertThrows(IllegalArgumentException.class,()->max.add("overflow",tone));
   assertThrows(IllegalArgumentException.class,()->new ZoneProfiles.Tone(99,25,Preset.LEGACY,0,0,0));
   assertThrows(IllegalArgumentException.class,()->new ZoneProfiles.Tone(2001,25,Preset.LEGACY,0,0,0));
   assertThrows(IllegalArgumentException.class,()->new ZoneProfiles.Tone(600,101,Preset.LEGACY,0,0,0));
   assertThrows(IllegalArgumentException.class,()->new ZoneProfiles.Tone(600,25,Preset.CUSTOM,0,-7,0));
 }
 @Test void roundTripStaleReadAndNoForeignKeys()throws Exception{
   var s=new ZoneProfiles.Store(dir);var b=s.read();var next=b.add("Test 1",tone);
   s.replace(b,next);assertEquals(next,s.read());
   assertThrows(IOException.class,()->s.replace(b,b));assertEquals(next,s.read());
   String json=Files.readString(s.path());assertTrue(json.contains("550"));assertFalse(json.contains("UUID"));
   for(String bad:List.of("{}",json+"{}",json.replace("550","550.0"),json.replace("550","99999"),json.replace("CUSTOM","UNKNOWN"),json.replace("550","null"),json.replace("550","\"550\""),json.replace("Test 1","../secret"),"x".repeat(8200))){
     Files.writeString(s.path(),bad);assertThrows(IOException.class,s::read);
     assertThrows(IOException.class,()->s.replace(next,b));assertEquals(bad,Files.readString(s.path()));
   }
 }
 @Test void symlinkNotReadOrReplaced()throws Exception{
   var s=new ZoneProfiles.Store(dir);var victim=Files.writeString(dir.resolve("other"),"private");
   Files.createSymbolicLink(s.path(),victim);assertThrows(IOException.class,s::read);
   assertThrows(IOException.class,()->s.replace(ZoneProfiles.Book.empty(),ZoneProfiles.Book.empty()));
   assertEquals("private",Files.readString(victim));assertTrue(Files.isSymbolicLink(s.path()));
 }
 @Test void confirmMustStillReferToSameEntryAndBook(){
   var b=ZoneProfiles.Book.empty().add("Test",tone);
   var gate=new ZoneProfiles.DeleteGate();assertFalse(gate.confirm(b,0));gate.arm(b,0);
   assertFalse(gate.confirm(b.rename(0,"other"),0));assertFalse(gate.confirm(b,0));
   gate.arm(b,0);assertTrue(gate.confirm(b,0));assertFalse(gate.confirm(b,0));
 }
}
