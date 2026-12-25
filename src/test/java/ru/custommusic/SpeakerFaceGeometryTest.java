package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class SpeakerFaceGeometryTest {
 @Test void tenCabinetsFourDirectionsThreeTargetsAndSurroundingGui(){
   for(var cabinet:SpeakerFaceGeometry.Cabinet.values())for(var facing:SpeakerFaceGeometry.Facing.values()){
     for(var key:SpeakerFaceGeometry.Control.values()){
       var point=SpeakerFaceGeometry.center(cabinet,facing,key);
       assertEquals(key,SpeakerFaceGeometry.hit(cabinet,facing,facing.name(),point.x(),point.y(),point.z()).control());
       assertEquals(SpeakerFaceGeometry.Kind.GUI,SpeakerFaceGeometry.hit(cabinet,facing,"UP",point.x(),point.y(),point.z()).kind());
     }
     var gap=SpeakerFaceGeometry.point(cabinet,facing,6.54,cabinet.y());
     assertEquals(SpeakerFaceGeometry.Kind.GUI,SpeakerFaceGeometry.hit(cabinet,facing,facing.name(),gap.x(),gap.y(),gap.z()).kind());
     assertEquals(SpeakerFaceGeometry.Kind.INVALID,SpeakerFaceGeometry.hit(cabinet,facing,facing.name(),Double.NaN,.5,.5).kind());
     assertEquals(SpeakerFaceGeometry.Kind.INVALID,SpeakerFaceGeometry.hit(cabinet,facing,facing.name(),1.1,.5,.5).kind());
   }
 }
 @Test void eastAndWestAreNotMirrorImagesOfUserControls(){
   var cabinet=SpeakerFaceGeometry.Cabinet.AMPLIFIER;var k=SpeakerFaceGeometry.Control.ENABLE;
   var e=SpeakerFaceGeometry.center(cabinet,SpeakerFaceGeometry.Facing.EAST,k);
   var w=SpeakerFaceGeometry.center(cabinet,SpeakerFaceGeometry.Facing.WEST,k);
   assertEquals(14/16.,e.x());assertEquals(2/16.,w.x());assertEquals(1-w.z(),e.z(),.00001);
   assertTrue(e.z()>.5);assertTrue(w.z()<.5);
 }
 @Test void sameMenuStepsReverseAndNeverAffectAnyOtherSetting(){
   var x=new SpeakerFaceGeometry.Values(true,95,-11);
   assertEquals(new SpeakerFaceGeometry.Values(true,100,-11),x.turn(SpeakerFaceGeometry.Control.VOLUME,false));
   assertEquals(new SpeakerFaceGeometry.Values(true,85,-11),x.turn(SpeakerFaceGeometry.Control.VOLUME,true));
   assertEquals(new SpeakerFaceGeometry.Values(true,95,-12),x.turn(SpeakerFaceGeometry.Control.BASS,true));
   assertEquals(new SpeakerFaceGeometry.Values(true,95,-9),x.turn(SpeakerFaceGeometry.Control.BASS,false));
   assertEquals(new SpeakerFaceGeometry.Values(false,95,-11),x.turn(SpeakerFaceGeometry.Control.ENABLE,true));
 }
 @Test void interpolationConvergesToSyncedPositionNeverFreeRuns(){
   var m=new SpeakerFaceGeometry.Motion();var off=new SpeakerFaceGeometry.Values(false,0,-12);
   var on=new SpeakerFaceGeometry.Values(true,100,12);
   var initial=m.update(100,off);assertEquals(0,initial.power());assertEquals(0,initial.volume());assertEquals(0,initial.bass());
   var same=m.update(100,on);assertEquals(initial,same);
   var moving=m.update(101,on);assertTrue(moving.volume()>0&&moving.volume()<1);
   assertEquals(moving,m.update(101,on));assertEquals(1,m.update(170,on).bass());
   assertEquals(0,m.update(30,off).power());assertEquals(1,m.update(Double.NaN,on).volume());
 }
}
