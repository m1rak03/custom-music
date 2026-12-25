package ru.custommusic.client;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class ControlPanelGeometryTest {
 @Test void centeredPanelRemainsVisiblePointerMatchesAtEveryScale(){
  for(int[] size:new int[][]{{1600,900},{854,480},{320,180},{176,112}})
   for(int[] panel:new int[][]{{290,238},{290,176},{250,240},{294,244},{288,210},{304,232},{302,232}})
    for(int pct=100;pct<=200;pct+=25){
      var v=ControlPanelGeometry.fit(size[0],size[1],panel[0],panel[1],pct,false);
      assertTrue(v.left()>=0&&v.top()>=0);
      assertTrue((v.left()+panel[0])*v.scale()<=size[0]+.01);
      assertTrue((v.top()+panel[1])*v.scale()<=size[1]+.01);
      assertEquals(v.left()+17,v.logical((v.left()+17.0)*v.scale()),.0001);
      assertEquals(-3.25,v.logical(-3.25*v.scale()),.0001);
    }
  assertEquals(2f,ControlPanelGeometry.fit(1600,900,302,232,200,false).scale());
  assertEquals(1f,ControlPanelGeometry.fit(320,180,302,232,200,true).scale());
 }
 @Test void storageKeyboardSelectionIsBoundedAndDoesNotWrapIntoAnotherPage(){
  assertEquals(-1,ControlPanelGeometry.keyboardRow(-1,0,1));
  assertEquals(0,ControlPanelGeometry.keyboardRow(-1,4,1));
  assertEquals(3,ControlPanelGeometry.keyboardRow(-1,4,-1));
  assertEquals(0,ControlPanelGeometry.keyboardRow(0,4,-1));
  assertEquals(3,ControlPanelGeometry.keyboardRow(2,4,1));
  assertEquals(3,ControlPanelGeometry.keyboardRow(3,4,1));
 }
 @Test void mapAndDiagnosticUseRequestedScaleWithoutPushingFooterOffscreen(){
  for(int pct=100;pct<=200;pct+=25){
   var map=MediaNetworkMapViewState.Layout.fit(1600,1000,pct);
   assertEquals(pct/100f,map.scale());
   assertTrue((map.footerY()+20)*map.scale()<1000);
   var small=MediaNetworkMapViewState.Layout.fit(300,175,pct);
   assertTrue(small.scale()<1);assertTrue(small.rowY(6)+18<small.panelsBottom());
   assertTrue(small.footerY()+20<=small.height());
  }
 }
 @Test void listSelectionExcludesGapAndNeverTargetsAnInvisibleItem(){
  var v=UiViewport.fit(1600,900,400,320,175); double scale=v.scale();
  assertEquals(0,ControlPanelGeometry.row(v,20*scale,76*scale,4));
  assertEquals(-1,ControlPanelGeometry.row(v,20*scale,96*scale,4));
  assertEquals(3,ControlPanelGeometry.row(v,20*scale,145*scale,4));
  assertEquals(-1,ControlPanelGeometry.row(v,20*scale,164*scale,4));
  assertEquals(-1,ControlPanelGeometry.row(v,7*scale,76*scale,4));
 }
}
