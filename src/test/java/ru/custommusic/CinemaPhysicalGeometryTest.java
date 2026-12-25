package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class CinemaPhysicalGeometryTest {
 @Test void twelveMountFacingsHaveRealRingAnOpenCenterAndSurroundingGui(){
   for(var f:CinemaPhysicalGeometry.Facing.values())for(var ignored:new String[]{"floor","wall","ceiling"}){
     for(double angle=0;angle<360;angle+=15){
       var on=CinemaPhysicalGeometry.front(f,8+2.25*Math.cos(Math.toRadians(angle)),8+2.25*Math.sin(Math.toRadians(angle)),1);
       assertTrue(CinemaPhysicalGeometry.lens(f,f.name(),on.x(),on.y(),on.z()));
     }
     var center=CinemaPhysicalGeometry.front(f,8,8,1);
     assertFalse(CinemaPhysicalGeometry.lens(f,f.name(),center.x(),center.y(),center.z()));
     var wrong=CinemaPhysicalGeometry.front(f,8,10.25,2);
     assertFalse(CinemaPhysicalGeometry.lens(f,f.name(),wrong.x(),wrong.y(),wrong.z()));
     var oldCorner=CinemaPhysicalGeometry.front(f,11,9.5,1);
     assertFalse(CinemaPhysicalGeometry.lens(f,f.name(),oldCorner.x(),oldCorner.y(),oldCorner.z()));
     var outside=CinemaPhysicalGeometry.front(f,5,5,1);
     assertFalse(CinemaPhysicalGeometry.lens(f,f.name(),outside.x(),outside.y(),outside.z()));
     assertFalse(CinemaPhysicalGeometry.lens(f,"UP",.5,.5,.5));assertFalse(CinemaPhysicalGeometry.lens(f,f.name(),Double.NaN,.5,.5));
   }
 }
 @Test void lensPointerSettlesAndNeverMovesWithoutACommittedChange(){
   var m=new CinemaPhysicalGeometry.Motion();double a=CinemaPhysicalGeometry.angle(25),b=CinemaPhysicalGeometry.angle(200);
   assertEquals(a,m.update(10,25));assertEquals(a,m.update(10,200));
   double moving=m.update(11,200);assertTrue(moving>a&&moving<b);assertEquals(moving,m.update(11,200));
   assertEquals(b,m.update(100,200));assertEquals(a,m.update(0,25));
 }
 @Test void bothShutterLatchesAreSmallAndNotAWallWideSwitch(){
   assertTrue(CinemaPhysicalGeometry.latch("NORTH",12.5/16.,6.5/16.,0));
   assertTrue(CinemaPhysicalGeometry.latch("SOUTH",3.5/16.,6.5/16.,1));
   assertFalse(CinemaPhysicalGeometry.latch("NORTH",.5,.5,0));
   assertFalse(CinemaPhysicalGeometry.latch("SOUTH",3.5/16.,6.5/16.,0));
   assertFalse(CinemaPhysicalGeometry.latch("UP",12.5/16.,6.5/16.,0));
 }
 @Test void emissionTracksLatestInputAndZoomNeverExceedsMenuLimits(){
   for(int redstone=0;redstone<=15;redstone++){
     assertEquals(0,CinemaPhysicalGeometry.emission(redstone,true));
     assertEquals(redstone,CinemaPhysicalGeometry.emission(redstone,false));
   }
   assertEquals(25,CinemaPhysicalGeometry.zoom(25,true));assertEquals(200,CinemaPhysicalGeometry.zoom(200,false));
   assertEquals(105,CinemaPhysicalGeometry.zoom(100,false));assertEquals(95,CinemaPhysicalGeometry.zoom(100,true));
   assertNotEquals(CinemaPhysicalGeometry.angle(25),CinemaPhysicalGeometry.angle(200));
 }
}
