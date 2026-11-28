package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SharedPlaybackTest {
 @Test void timelinePauseSeekStopAndNewViewer(){var s=new SharedPlayback();assertTrue(s.source("https://example.org/movie.mp4",1000));assertEquals(0,s.position(4000));assertTrue(s.command(SharedPlayback.PLAYING,0,4000));assertEquals(120_000,s.position(124_000));assertTrue(s.command(SharedPlayback.PAUSED,s.position(124_000),124_000));assertEquals(120_000,s.position(999_999));assertTrue(s.command(SharedPlayback.PAUSED,7_200_000,999_999));assertEquals(7_200_000,s.position(1_000_999));assertTrue(s.command(SharedPlayback.PLAYING,s.position(1_000_999),1_000_999));assertEquals(7_205_000,s.position(1_005_999));assertTrue(s.command(SharedPlayback.STOPPED,0,1_005_999));assertEquals(0,s.position(1_008_999));}
 @Test void stateDoesNotLeakBetweenScreensAndGenerations(){var a=new SharedPlayback();var b=new SharedPlayback();a.source("https://example.org/a.mp4",0);b.source("https://example.org/b.mp4",0);assertNotEquals(a.session(),b.session());a.command(SharedPlayback.PLAYING,5000,100);assertEquals(0,b.position(1000));var old=a.session();a.source("https://example.org/c.mp4",1000);assertNotEquals(old,a.session());assertEquals(0,a.position(2000));assertEquals("https://example.org/b.mp4",b.url());}
 @Test void strictUrlAndTimeBounds(){for(String u:new String[]{"file:///secret","javascript:alert(1)","https://user:pw@example.org/a","https://example.org/a#x","http://example.org:99999/a","no-url","//example.org/a"," https://example.org/a"})assertFalse(SharedPlayback.validUrl(u),u);assertTrue(SharedPlayback.validUrl("http://127.0.0.1:8765/a.mp4"));assertTrue(SharedPlayback.validUrl("https://example.org/movie.mp4?token=abc"));var s=new SharedPlayback();assertFalse(s.command(1,0,0));s.source("https://example.org/a.mp4",0);assertFalse(s.command(1,-1,0));assertFalse(s.command(1,SharedPlayback.MAX_POSITION+1,0));s.command(1,SharedPlayback.MAX_POSITION-1,0);assertEquals(SharedPlayback.MAX_POSITION,s.position(Long.MAX_VALUE));}
 @Test void reloadRestoresAnchorWithoutAddingOfflineTime(){var s=new SharedPlayback();s.source("https://example.org/a.mp4",100);s.command(SharedPlayback.PLAYING,3_600_000,100);var data=s.save(5100);var restored=new SharedPlayback();restored.load(data,100_000);assertEquals(s.session(),restored.session());assertEquals(3_605_000,restored.position(100_000));assertEquals(3_610_000,restored.position(105_000));assertEquals(s.revision(),restored.revision());}
 @Test void sharedLoopAndMutePersistIndependentlyAcrossReload(){
  var s=new SharedPlayback();s.source("https://example.org/a.mp4",100);
  assertTrue(s.enqueue("https://example.org/b.mp4"));
  assertTrue(s.setLoop(true));assertTrue(s.setMuted(true));assertFalse(s.setLoop(true));
  var t=s.save(1000);var restored=new SharedPlayback();restored.load(t,5000);
  assertTrue(restored.loop());assertTrue(restored.muted());
  assertEquals(s.revision(),restored.revision());
  assertEquals(1,restored.queue().size());
  assertTrue(restored.command(SharedPlayback.PLAYING,0,5000));
  assertTrue(restored.duration(10_000));
  assertFalse(restored.finish(14_999));
  assertTrue(restored.finish(15_001));
  assertEquals("https://example.org/a.mp4",restored.url());
  assertEquals(0,restored.position(15_001));
  assertEquals(1,restored.queue().size());
  assertTrue(restored.setLoop(false));
  assertTrue(restored.finish(25_001));
  assertEquals("https://example.org/b.mp4",restored.url());
  assertEquals(0,restored.position(25_001));
  assertTrue(restored.muted());
 }
}
