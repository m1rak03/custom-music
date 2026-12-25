package ru.custommusic;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import java.io.*;import java.nio.file.*;import java.util.*;
class PortablePlayerPolicyTest {
 @Test void consentRangeAndFadeAreExact(){
  assertFalse(PortablePlayerPolicy.canHear(false,false,true,1));
  assertFalse(PortablePlayerPolicy.canHear(false,true,false,0));
  assertTrue(PortablePlayerPolicy.canHear(true,false,true,0));
  assertTrue(PortablePlayerPolicy.canHear(false,true,true,99.99));
  assertFalse(PortablePlayerPolicy.canHear(false,true,true,100));
  assertEquals(1f,PortablePlayerPolicy.gain(0));
  assertEquals(.5f,PortablePlayerPolicy.gain(25));
  assertEquals(0f,PortablePlayerPolicy.gain(100));
  assertEquals(0f,PortablePlayerPolicy.gain(Double.NaN));
 }
 @Test void indexUsesActualVariableFrameLengthsAndSkipsTags() throws Exception {
  var out=new ByteArrayOutputStream();out.write(new byte[]{73,68,51,4,0,0,0,0,0,5});out.write(new byte[5]);
  // Header-only transport fixture: alternating 128/192 kbps MPEG1 Layer III frames, not music.
  for(int i=0;i<200;i++){
   int kb=i<100?128:192,code=i<100?9:11;
   out.write(new byte[]{(byte)255,(byte)251,(byte)(code<<4),0});
   out.write(new byte[144*kb*1000/44100-4]);
  }
  var p=Files.createTempFile("portable-index-", ".bin");
  try{
   Files.write(p,out.toByteArray());var index=PortableTrackIndex.open(p,out.size());
   assertEquals(out.size(),index.bytes());assertEquals(15,index.cue(0).offset());
   assertTrue(index.durationMs()>=5224&&index.durationMs()<=5225);
   var point=index.cue(3500);assertTrue(point.timeMs()<=3500&&point.timeMs()>=2800);
   int frame=(int)Math.round(point.timeMs()*44100d/(1152*1000));
   assertEquals(15+Math.min(frame,100)*417+Math.max(0,frame-100)*626,point.offset());
   assertTrue(index.readHorizon(0)>index.cue(2000).offset(),"must prebuffer actual MP3 frames");
   assertTrue(index.readHorizon(0)<=index.cue(3500).offset(),"low-rate media must not expose an entire short track through a fixed-size window");
   assertEquals(index.bytes(),index.readHorizon(index.durationMs()-1));
   assertThrows(IOException.class,()->PortableTrackIndex.open(p,1));
  }finally{Files.delete(p);}
 }
}
