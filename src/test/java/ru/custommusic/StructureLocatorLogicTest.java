package ru.custommusic;
import org.junit.jupiter.api.Test;
import java.util.*;import static org.junit.jupiter.api.Assertions.*;
final class StructureLocatorLogicTest {
 @Test void boundedScanVisitsEveryCellExactlyOnceAndPicksTheNearestRealPoint(){
  var scan=new LocatorScan(-1,-1,2,-1,-1);var cells=new HashSet<String>();
  int total=0;while(!scan.done()){
   int count=scan.advance(3,(x,z)->{assertTrue(cells.add(x+":"+z));return x==-1&&z==-1?new LocatorScan.Point(0,70,0):x==0&&z==0?new LocatorScan.Point(12,40,12):null;});
   assertTrue(count>=1&&count<=3);total+=count;
  }
  assertEquals(25,total);assertEquals(new LocatorScan.Point(0,70,0),scan.matches().getFirst().point());
  assertEquals(0,scan.advance(500,(x,z)->fail("completed scan must not read")));
 }
 @Test void aLostMutationReplyRecoversWithoutResendingTheMutation(){
  assertFalse(LocatorScan.replyExpired(true,30));assertTrue(LocatorScan.replyExpired(true,31));
  assertFalse(LocatorScan.replyExpired(false,100));assertTrue(LocatorScan.replyExpired(false,101));
 }
 @Test void noInventedCoordinateAndCompassRespectsMinecraftYaw(){
  var scan=new LocatorScan(0,0,1,0,0);scan.advance(100,(x,z)->null);
  assertFalse(scan.inRadius(1,1));assertTrue(scan.inRadius(1,0));assertEquals("◎",LocatorScan.arrow(1,1,145));assertTrue(scan.matches().isEmpty());assertEquals("↑",LocatorScan.arrow(0,10,0));assertEquals("↑",LocatorScan.arrow(-10,0,90));
  assertEquals("→",LocatorScan.arrow(-10,0,0));assertEquals("↓",LocatorScan.arrow(0,-10,0));
 }
}
