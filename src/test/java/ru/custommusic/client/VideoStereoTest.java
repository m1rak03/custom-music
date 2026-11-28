package ru.custommusic.client;
import ru.custommusic.AudioChannelRole;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.*;
class VideoStereoTest {
 @Test void pcmOnlyAllocatesForLiveAudioAndFreesOnReset()throws Exception{
  var pcm=new VideoPcm();
  assertEquals(0,pcm.allocatedPcmBytes(),"Silent browser/video should not retain PCM history");
  var reader=pcm.reader();
  assertEquals(0,reader.read(16).order(ByteOrder.LITTLE_ENDIAN).getShort());
  assertEquals(0,pcm.allocatedPcmBytes());
  pcm.appendStereo(48000,0,new byte[]{1,0,3,0});
  assertEquals(384_000,pcm.allocatedPcmBytes());
  assertEquals(2,reader.read(2).order(ByteOrder.LITTLE_ENDIAN).getShort());
  pcm.reset();
  assertEquals(0,pcm.allocatedPcmBytes());
  assertEquals(0,reader.read(16).order(ByteOrder.LITTLE_ENDIAN).getShort());
  pcm.appendStereo(48000,100,new byte[]{5,0,7,0});
  assertEquals(6,reader.read(2).order(ByteOrder.LITTLE_ENDIAN).getShort());
  reader.close();
 }
 @Test void idleSoundFeedReleasesOldPcmWithoutClosingVideoSession()throws Exception{
  var pcm=new VideoPcm();pcm.appendStereo(48000,0,new byte[]{2,0,4,0});
  assertEquals(384_000,pcm.allocatedPcmBytes());
  pcm.reclaimIdle();
  assertEquals(384_000,pcm.allocatedPcmBytes(),"Recent PCM should not be discarded");
  var stamp=VideoPcm.class.getDeclaredField("lastPacket");stamp.setAccessible(true);
  stamp.setLong(pcm,System.nanoTime()-6_000_000_000L);
  pcm.reclaimIdle();
  assertEquals(0,pcm.allocatedPcmBytes(),"Stopped audio should free its samples");
  assertFalse(pcm.active());
 }
 @Test void actualLeftRightAndMixRemainSeparateWithoutAnotherDecoder()throws Exception{var pcm=new VideoPcm();var left=pcm.reader(()->AudioChannelRole.LEFT);var right=pcm.reader(()->AudioChannelRole.RIGHT);var mix=pcm.reader();byte[] data=ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN).putShort((short)1000).putShort((short)-3000).putShort((short)2000).putShort((short)-4000).putShort((short)3000).putShort((short)-5000).putShort((short)4000).putShort((short)-6000).array();pcm.appendStereo(48000,0,data);var l=left.read(8).order(ByteOrder.LITTLE_ENDIAN);var r=right.read(8).order(ByteOrder.LITTLE_ENDIAN);var m=mix.read(8).order(ByteOrder.LITTLE_ENDIAN);for(int i=0;i<4;i++){assertEquals(1000+i*1000,l.getShort());assertEquals(-3000-i*1000,r.getShort());assertEquals(-1000,m.getShort());}assertEquals(1,pcm.packets);}
 @Test void seekAndResetNeverReplayPreviousMovieSamples()throws Exception{var pcm=new VideoPcm();var output=pcm.reader();byte[] sample=ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putShort((short)12000).putShort((short)12000).array();pcm.appendStereo(48000,0,sample);assertEquals(12000,output.read(2).order(ByteOrder.LITTLE_ENDIAN).getShort());pcm.reset();assertFalse(pcm.active());assertEquals(0,output.read(8).order(ByteOrder.LITTLE_ENDIAN).getShort());pcm.appendStereo(48000,3_600_000,new byte[16]);assertEquals(0,output.read(8).order(ByteOrder.LITTLE_ENDIAN).getShort());}
 @Test void lagIsBoundedAndMonoInputsRetainCompatibility()throws Exception{var pcm=new VideoPcm();var output=pcm.reader();byte[] old=new byte[16384];java.util.Arrays.fill(old,(byte)0x7f);pcm.appendStereo(48000,0,old);pcm.appendStereo(48000,85,new byte[16384]);assertEquals(0,output.read(8).order(ByteOrder.LITTLE_ENDIAN).getShort());pcm.reset();var left=pcm.reader(()->AudioChannelRole.LEFT);var right=pcm.reader(()->AudioChannelRole.RIGHT);pcm.append(48000,new byte[]{1,2,3,4});assertEquals(left.read(4),right.read(4));}
}
