package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CinemaFadeTest {
 @Test void steppedDimmingAndRestoreAfterReload(){var f=new CinemaFade();assertEquals(14,f.update(true,14,3,false));int v=f.update(true,14,3,true);assertEquals(12,v);v=f.update(true,v,3,true);assertEquals(10,v);v=f.update(false,v,3,false);assertEquals(10,v);var saved=f.snapshot();f=CinemaFade.from(saved);assertEquals(12,v=f.update(false,v,3,true));assertEquals(14,f.update(false,v,3,true));assertTrue(f.idle());}
 @Test void externalChangeWinsEvenWhenStopArrivesFirst(){var f=new CinemaFade();f.update(true,15,1,false);assertEquals(13,f.update(true,15,1,true));assertEquals(8,f.update(false,8,1,false));assertEquals(8,f.update(false,8,1,true));assertTrue(f.idle());}
 @Test void manualIdleEditAndSecondStartDuringReturn(){var f=new CinemaFade();f.update(true,15,2,false);int v=f.update(true,15,2,true);f.idleTarget(9);v=f.update(false,v,2,true);assertEquals(11,v);v=f.update(true,v,2,true);assertEquals(9,v);v=f.update(false,v,2,true);assertEquals(9,v);assertTrue(f.idle());}
 @Test void unexpectedChangeWhileRunningRelinquishesUntilStop(){var f=new CinemaFade();f.update(true,15,1,false);assertEquals(13,f.update(true,15,1,true));assertEquals(6,f.update(true,6,1,true));assertEquals(6,f.update(true,6,1,true));assertEquals(6,f.update(false,6,1,true));assertTrue(f.idle());}
}
