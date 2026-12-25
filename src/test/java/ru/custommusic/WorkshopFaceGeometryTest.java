package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class WorkshopFaceGeometryTest {
 @Test void fourFrontsRespectEachControlAndNeverTurnElsewhereIntoACommand(){
   for(var f:WorkshopGeometry.Facing.values())for(var device:WorkshopGeometry.Device.values()){
     for(var key:WorkshopGeometry.Key.values()){
       if(!key.on(device))continue;var q=WorkshopGeometry.front(f,key.u(),key.y());
       assertEquals(key,WorkshopGeometry.key(device,f,f.name(),q.x(),q.y(),q.z()));
       assertNull(WorkshopGeometry.key(device,f,"UP",q.x(),q.y(),q.z()));
     }
     var gap=WorkshopGeometry.front(f,1,1);assertNull(WorkshopGeometry.key(device,f,f.name(),gap.x(),gap.y(),gap.z()));
     assertNull(WorkshopGeometry.key(device,f,f.name(),Double.NaN,.5,.5));
   }
 }
 @Test void notebookClaspChangesCoverAndPagesOnlyOpenResearchWhenExposed(){
   for(boolean open:new boolean[]{false,true}){
     assertEquals(WorkshopGeometry.Table.COVER,WorkshopGeometry.table(open,"UP",12.5/16.,1,5.75/16.));
     assertEquals(open?WorkshopGeometry.Table.NOTEBOOK:WorkshopGeometry.Table.COVER,WorkshopGeometry.table(open,"UP",10.5/16.,1,4.0/16.));
     assertEquals(WorkshopGeometry.Table.CRAFT,WorkshopGeometry.table(open,"NORTH",.5,.5,0));
     assertEquals(WorkshopGeometry.Table.CRAFT,WorkshopGeometry.table(open,"UP",.2,1,.8));
   }
 }
 @Test void slotWheelCannotStartPlaybackOrEscapeTwentySlots(){
   for(int i=0;i<20;i++){assertEquals(i,WorkshopGeometry.slot(i,true,false));assertEquals((i+1)%20,WorkshopGeometry.slot(i,false,false));
      assertEquals((i+19)%20,WorkshopGeometry.slot(i,false,true));}
   assertEquals(100,WorkshopGeometry.volume(100,false));assertEquals(0,WorkshopGeometry.volume(0,true));
 }
 @Test void realStateAloneDrivesTrayAndMeter(){
   var m=new WorkshopGeometry.Motion();
   var cold=m.update(10,false,false,30,7);assertEquals(0,cold.tray());assertEquals(.3,cold.volume(),.00001);
   assertEquals(cold,m.update(10,true,true,80,7));var next=m.update(11,true,true,80,7);assertTrue(next.tray()>0&&next.tray()<1);
   assertEquals(1,m.update(100,true,true,80,7).tray());assertEquals(0,m.update(5,false,false,0,0).activity());
 }
}
