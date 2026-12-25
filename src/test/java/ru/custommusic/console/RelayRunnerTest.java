package ru.custommusic.console;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.console.ConsoleGame.*;
class RelayRunnerTest {
 @Test void progressionStartsWithFirstWorldOnly(){var r=new RelayRunner(new ConsoleRecords());assertFalse(r.stageAvailable(2));r.restart(2);assertEquals(0,r.stage());assertEquals(3,r.stages());assertFalse(r.finished());assertEquals(0,r.elapsed());assertEquals(0,r.cells());}
 @Test void legalJumpHoldIsHigherAndNotRepeatedByHolding(){var a=new RelayRunner(new ConsoleRecords());var b=new RelayRunner(new ConsoleRecords());int minA=a.playerY(),minB=b.playerY();for(int i=0;i<34;i++){a.tick(i==0?A:0);b.tick(A);minA=Math.min(minA,a.playerY());minB=Math.min(minB,b.playerY());}assertTrue(minB<minA-2);assertTrue(a.grounded()&&b.grounded());assertEquals(a.playerY(),b.playerY());}
 @Test void basicRunningFallsAndRetainsPickedCells(){var r=new RelayRunner(new ConsoleRecords());for(int i=0;i<70;i++)r.tick(RIGHT);assertTrue(r.deaths()>0);assertTrue(r.cells()>=1);assertEquals(0,r.checkpoint());assertFalse(r.finished());}
 @Test void inputIsDeterministicAndFrameIsImmutable(){var a=new RelayRunner(new ConsoleRecords());var b=new RelayRunner(new ConsoleRecords());var rng=new Random(94011);for(int i=0;i<1200;i++){int v=rng.nextInt(64);a.tick(v);b.tick(v);if(i%91==0){assertArrayEquals(a.frame().bytes(),b.frame().bytes());assertNotNull(ConsoleFrame.decode(a.frame().bytes()));assertEquals(a.playerX(),b.playerX());}}var frame=a.frame().bytes();frame[1]=31;assertArrayEquals(a.frame().bytes(),b.frame().bytes());}
 @Test void deliveryNeedsTwoLegsAndAllCells(){
  var rec=new ConsoleRecords();var r=new RelayRunner(rec);int i=0,hold=0;int[] xs={27,76,111,145,182};
  for(int t=0;t<270&&!r.returning();t++){if(i<xs.length&&r.playerX()>=xs[i]&&r.grounded()){i++;hold=8;}r.tick(RIGHT|(hold-->0?A:0));}
  assertTrue(r.returning());assertEquals(3,r.cells());assertFalse(r.finished());assertEquals(0,rec.best(4));assertEquals(2,r.checkpoint());
 }
 private static final int[][] OUT={{27,76,111,145,182},{23,59,89,113,147,182},{26,65,103,139,177}};
 private static final int[][] BACK={{201,162,129,96,44},{201,161,134,106,76,40},{200,165,125,89,46}};
 private static void route(RelayRunner r,int stage){
  int i=0,j=0,hold=0;boolean liftContact=false;
  for(int t=0;t<650&&!r.finished();t++){
   boolean back=r.returning();
   if(!back&&i<OUT[stage].length&&r.playerX()>=OUT[stage][i]&&r.grounded()){hold=stage==1&&i==2?2:8;i++;}
   else if(back&&j<BACK[stage].length&&r.playerX()<=BACK[stage][j]&&r.grounded()){hold=stage==1&&j==2?4:stage==1&&j==3?2:8;j++;}
   if(stage==1&&r.grounded()&&r.playerX()>101&&r.playerX()<118)liftContact=true;
   r.tick((back?LEFT:RIGHT)|(hold-->0?A:0));assertTrue(r.playerY()>=5,"HUD never masks player");
  }
  assertTrue(r.finished(),"exact world "+stage);assertEquals(3,r.cells());assertEquals(0,r.deaths());assertEquals(100,r.progress());if(stage==1)assertTrue(liftContact);
 }
 @Test void allThreeCircuitsCanBeCompletedByControllerOnlyAndUnlocksPersist(){
  var rec=new ConsoleRecords();rec.record(1,1111);var r=new RelayRunner(rec);
  for(int stage=0;stage<3;stage++){r.restart(stage);assertEquals(stage,r.stage());route(r,stage);assertEquals(r.elapsed(),rec.best(4+stage));assertEquals(3-stage,rec.best(7));
   int once=r.elapsed();r.tick(A|LEFT);assertEquals(once,r.elapsed());assertEquals(1111,rec.best(1));}
  var again=new RelayRunner(ConsoleRecords.load(rec.save()));again.restart(2);assertEquals(2,again.stage());assertEquals(0,again.cells());assertEquals(0,again.elapsed());assertFalse(again.finished());
 }
 @Test void offEdgeGraceAndBufferedJumpHandleOneTickTimingErrors(){var r=new RelayRunner(new ConsoleRecords());int n=0;
  while(r.grounded()&&++n<100)r.tick(RIGHT);int before=r.playerY();r.tick(RIGHT|A);assertTrue(r.playerY()<before,"late one-tick jump");
  r.restart(0);int old=r.playerY();boolean buffered=false;for(int t=0;t<60;t++){int y=r.playerY();boolean press=!buffered&&t>8&&y>old&&y>=22&&!r.grounded();if(press)buffered=true;r.tick(t<7||press?A:0);
   if(buffered&&r.playerY()<y){assertTrue(t>10);return;}old=y;}fail("buffered airborne edge must fire on landing");
 }
 @Test void checkpointResetDoesNotDuplicateCellsOrTouchRecords(){var rec=new ConsoleRecords();var r=new RelayRunner(rec);int i=0,hold=0;
  for(int t=0;t<120&&r.checkpoint()==0;t++){if(i<2&&r.playerX()>=OUT[0][i]&&r.grounded()){hold=8;i++;}r.tick(RIGHT|(hold-->0?A:0));}
  assertEquals(1,r.checkpoint());int cells=r.cells(),at=r.elapsed();r.tick(B);assertEquals(100,r.playerX());assertEquals(cells,r.cells());assertEquals(at+1,r.elapsed());assertEquals(1,r.deaths());r.tick(B);assertEquals(1,r.deaths());assertEquals(0,rec.best(4));
 }
 @Test void selectingLockedWorldNeverDestroysCurrentRun(){var r=new RelayRunner(new ConsoleRecords());for(int i=0;i<12;i++)r.tick(RIGHT);int x=r.playerX();r.restart(2);assertEquals(12,r.elapsed());assertEquals(x,r.playerX());}
 @Test void gamepadSamplingAndDifferentTimeMedals(){var rec=new ConsoleRecords();var r=new RelayRunner(rec);
  for(int stage=0;stage<3;stage++){r.restart(stage);int i=0,j=0,hold=0,latched=0;int delay=stage==0?0:stage==1?70:170;
   for(int t=0;t<delay;t++)r.tick(0);
   for(int t=0;t<650&&!r.finished();t++){
    if(t%2==0){boolean back=r.returning();if(!back&&i<OUT[stage].length&&r.playerX()>=OUT[stage][i]&&r.grounded()){hold=stage==1&&i==2?2:8;i++;}
    else if(back&&j<BACK[stage].length&&r.playerX()<=BACK[stage][j]&&r.grounded()){hold=stage==1&&j==2?4:stage==1&&j==3?2:8;j++;}
    latched=(back?LEFT:RIGHT)|(hold>0?A:0);hold-=2;}r.tick(latched);
   }assertTrue(r.finished(),"pad-only stage "+stage);assertEquals(3-stage,r.medal());}
 }
}
