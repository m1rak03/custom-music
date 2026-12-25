package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.client.StationPicturePolicy.Source.*;
class StationPicturePolicyTest {
 @Test void hiddenUnpairedAndNotPresentingNeverExposeAnyPixels(){
  for(boolean video: new boolean[]{false,true})for(boolean ready: new boolean[]{false,true})for(boolean capture: new boolean[]{false,true}){
   assertEquals(IDLE,StationPicturePolicy.choose(false,true,video,ready,capture));
   assertEquals(IDLE,StationPicturePolicy.choose(true,false,video,ready,capture));
  }
 }
 @Test void alreadyLocalVideoTakesPriorityAndCaptureIsFallback(){
  assertEquals(VIDEO,StationPicturePolicy.choose(true,true,true,true,true));
  assertEquals(PREVIEW,StationPicturePolicy.choose(true,true,true,false,true));
  assertEquals(IDLE,StationPicturePolicy.choose(true,true,false,true,false));
  assertEquals(PREVIEW,StationPicturePolicy.choose(true,true,false,true,true));
  assertEquals(IDLE,StationPicturePolicy.choose(true,true,false,false,false));
 }
 @Test void rejectsInvalidOrOutOfBoundsCrop(){
  assertTrue(StationPicturePolicy.crop(0,.25f,1,.75f,16d/9));
  assertFalse(StationPicturePolicy.crop(-.1f,0,1,1,1));
  assertFalse(StationPicturePolicy.crop(0,0,1,1.1f,1));
  assertFalse(StationPicturePolicy.crop(Float.NaN,0,1,1,1));
  assertFalse(StationPicturePolicy.crop(0,0,1,1,Double.NaN));
  assertFalse(StationPicturePolicy.crop(0,0,1,1,Double.POSITIVE_INFINITY));
 }
}
