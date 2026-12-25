package ru.custommusic;
import java.io.*;import java.util.concurrent.*;import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class PortableAudioPipeTest {
 @Test void onlyOrderedBoundedSlicesAndNoDisk()throws Exception{
  var p=new PortableAudioPipe(5,12);
  assertEquals(5,p.wanted());assertFalse(p.accept(6,new byte[]{1}));assertFalse(p.accept(5,new byte[8]));
  assertTrue(p.accept(5,new byte[]{1,2,3}));assertFalse(p.accept(5,new byte[]{7}));
  assertTrue(p.accept(8,new byte[]{4,5,6,7}));assertEquals(-1,p.wanted());
  assertArrayEquals(new byte[]{1,2,3,4,5,6,7},p.readAllBytes());
 }
 @Test void shortPlaybackWindowsCannotAccumulateMoreThanThreeArrayObjects()throws Exception{
  var p=new PortableAudioPipe(0,1000);
  for(int i=0;i<3;i++)assertTrue(p.accept(i,new byte[]{1}));
  assertEquals(-1,p.wanted());assertFalse(p.accept(3,new byte[]{1}));
  assertEquals(1,p.read());assertEquals(3,p.wanted());p.close();
 }
 @Test void closeReleasesWaitingDecoderAndDiscardsBufferedBytes()throws Exception{
  var p=new PortableAudioPipe(0,10);
  var f=CompletableFuture.supplyAsync(()->{try{return p.read();}catch(IOException ex){return -2;}});
  p.close();assertEquals(-2,f.get(1,TimeUnit.SECONDS));assertFalse(p.accept(0,new byte[]{3}));assertEquals(-1,p.wanted());
 }
}
