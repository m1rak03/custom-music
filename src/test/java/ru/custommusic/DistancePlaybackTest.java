package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DistancePlaybackTest {
 @Test void walkingAwayFreezesAndReturningResumesSameMovieAndSession() {
  var p=new SharedPlayback();assertTrue(p.source("https://example.org/film.mp4",1000));
  var id=p.session();assertTrue(p.command(SharedPlayback.PLAYING,0,1000));
  assertTrue(p.pauseForDistance(41000));assertTrue(p.autoPaused());
  assertEquals(40_000,p.position(120000));assertEquals(id,p.session());
  assertEquals("https://example.org/film.mp4",p.url());
  assertTrue(p.resumeForViewer(120000));assertFalse(p.autoPaused());
  assertEquals(45_000,p.position(125000));assertEquals(id,p.session());
 }
 @Test void manualPauseMustNotBeResumedByAnotherViewer() {
  var p=new SharedPlayback();p.source("https://example.org/a.mp4",0);
  p.command(SharedPlayback.PLAYING,0,0);p.command(SharedPlayback.PAUSED,p.position(1000),1000);
  assertFalse(p.pauseForDistance(2000));assertFalse(p.autoPaused());
  assertFalse(p.resumeForViewer(20000));assertEquals(1000,p.position(20000));
 }
 @Test void automaticPauseSurvivesWorldSaveAndReload() {
  var p=new SharedPlayback();p.source("https://example.org/film.mp4",1);
  p.command(SharedPlayback.PLAYING,0,1);p.pauseForDistance(5001);
  var tag=p.save(10000);var reloaded=new SharedPlayback();reloaded.load(tag,300000);
  assertTrue(reloaded.autoPaused());assertEquals(5000,reloaded.position(400000));
  assertTrue(reloaded.resumeForViewer(400000));assertEquals(7000,reloaded.position(402000));
 }
}
