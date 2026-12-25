package ru.custommusic;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
/** Timeline metadata only, never decodes or opens a source. */
class CinemaScheduledPlaybackTest {
 String local="library:"+UUID.randomUUID();
 @Test void scheduledPlayIsSingleAndDoesNotRestartAfterLoad(){var s=new SharedPlayback();s.source(local,100);assertTrue(s.scheduledPlay(100));assertFalse(s.scheduledPlay(101));var save=s.save(450);var restored=new SharedPlayback();restored.load(save,5000);assertEquals(SharedPlayback.STOPPED,restored.mode());assertEquals(350,restored.position(6000));assertFalse(restored.autoPaused());assertFalse(restored.resumeForViewer(9000));}
 @Test void noRemoteQueueLoopOrResume(){var s=new SharedPlayback();s.source("https://example.invalid/fixture",0);assertFalse(s.scheduledPlay(1));s.source(local,2);s.enqueue(local);assertFalse(s.scheduledPlay(3));s.clearQueue();s.setLoop(true);assertFalse(s.scheduledPlay(4));s.setLoop(false);s.command(SharedPlayback.PAUSED,25,5);assertFalse(s.scheduledPlay(6));s.command(SharedPlayback.STOPPED,0,6);assertTrue(s.scheduledPlay(7));assertTrue(s.pauseForDistance(107));assertEquals(SharedPlayback.STOPPED,s.mode());assertFalse(s.resumeForViewer(200));}
 @Test void laterQueueEditsNeverChainAnAutomaticStart(){var s=new SharedPlayback();s.source(local,0);s.duration(10);s.scheduledPlay(1);s.enqueue(local);s.setLoop(true);assertTrue(s.finish(11));assertEquals(SharedPlayback.STOPPED,s.mode());assertEquals(1,s.queue().size());}
 @Test void ordinaryManualPlayStillReloadsAsPlaying(){var s=new SharedPlayback();s.source(local,0);s.scheduledPlay(1);s.command(SharedPlayback.STOPPED,0,2);s.command(SharedPlayback.PLAYING,0,3);var next=new SharedPlayback();next.load(s.save(10),100);assertEquals(SharedPlayback.PLAYING,next.mode());}
 @Test void scheduledSeekRetainsOneShotAndCannotRestartAfterSave(){var s=new SharedPlayback();s.source(local,0);s.scheduledPlay(10);s.seek(300,20);var restored=new SharedPlayback();restored.load(s.save(40),100);assertEquals(320,restored.position(200));assertEquals(SharedPlayback.STOPPED,restored.mode());assertFalse(restored.autoPaused());}
 @Test void seekCannotTurnScheduledOneShotIntoLoopAndManualPlayStillCan(){var s=new SharedPlayback();s.source(local,0);s.duration(500);s.scheduledPlay(2);s.seek(490,3);s.setLoop(true);assertTrue(s.finish(13));assertEquals(SharedPlayback.STOPPED,s.mode());s.command(SharedPlayback.PLAYING,0,20);s.seek(50,21);var loaded=new SharedPlayback();loaded.load(s.save(23),100);assertEquals(SharedPlayback.PLAYING,loaded.mode());}
}
