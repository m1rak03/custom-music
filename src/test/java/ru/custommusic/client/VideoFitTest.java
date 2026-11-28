package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class VideoFitTest {
 @Test void fitsAllAspectsWithoutStretch(){for(int mode=0;mode<5;mode++)for(double aspect:new double[]{16d/9,21d/9,4d/3,9d/16,1d}){var s=VideoFit.fit(2.75,1.6,mode,aspect);assertTrue(s.width()<=2.75&&s.height()<=1.6);assertEquals(aspect,s.width()/s.height(),1e-9);}}

 @Test void portraitVideoFitsLandscapeAndPortraitScreensWithoutCropping(){
  for(var viewport:new double[][]{{16,9},{9,16},{4,3},{32,18}}){
   for(int mode=0;mode<5;mode++){
    var result=VideoFit.fit(viewport[0],viewport[1],mode,9d/16);
    assertTrue(result.width()>0&&result.width()<=viewport[0]+1e-9);
    assertTrue(result.height()>0&&result.height()<=viewport[1]+1e-9);
    assertEquals(9d/16,result.width()/result.height(),1e-9);
   }
  }
  var landscapeDisplay=VideoFit.fit(16,9,0,9d/16);
  assertEquals(9d*9/16,landscapeDisplay.width(),1e-9);
  assertEquals(9,landscapeDisplay.height(),1e-9);
  var portraitDisplay=VideoFit.fit(9,16,4,9d/16);
  assertEquals(9,portraitDisplay.width(),1e-9);
  assertEquals(16,portraitDisplay.height(),1e-9);
 }
 @Test void boundedPcmFanoutHasIndependentReaders()throws Exception{var pcm=new VideoPcm();var a=pcm.reader();var b=pcm.reader();byte[] data=new byte[]{1,2,3,4};pcm.append(48000,data);assertEquals(1,a.read(4).get());assertEquals(1,b.read(4).get());for(int i=0;i<100;i++)pcm.append(48000,new byte[8192]);assertEquals(4096,a.read(1000000).remaining());pcm.reset();assertEquals(0,b.read(4).get());a.close();assertNull(a.read(4));}
}
