package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.*;
import ru.custommusic.RadioPanelLayout;
import static org.junit.jupiter.api.Assertions.*;

class RadioFaceStyleTest {
 @Test void newLabelsAreActualReadableGlyphsAndFollowFrequency(){
  assertEquals("87.5",RadioFaceStyle.frequency(875));assertEquals("102.3",RadioFaceStyle.frequency(1023));
  assertEquals("108.0",RadioFaceStyle.frequency(1080));assertEquals("87.5",RadioFaceStyle.frequency(-9));
  assertFalse(RadioFaceStyle.glyphs("VOL",4,19.1,.30,.012f,RadioFaceStyle.IVORY).isEmpty());
  assertFalse(RadioFaceStyle.glyphs("TUNE",21,19.1,.30,.012f,RadioFaceStyle.IVORY).isEmpty());
  assertNotEquals(RadioFaceStyle.header(875),RadioFaceStyle.header(1080));
  assertThrows(IllegalArgumentException.class,()->RadioFaceStyle.glyphs("?",2,2,.4,.01f,0));
 }
 @Test void allLabelsAndPresetsAreBoundedAndMeaningful(){
  var active=RadioFaceStyle.preset(2,1,true,true);var saved=RadioFaceStyle.preset(2,0,true,false);var empty=RadioFaceStyle.preset(2,0,false,false);
  assertNotEquals(active,saved);assertNotEquals(saved,empty);
  assertTrue(RadioFaceStyle.presetDepth(1)<RadioFaceStyle.presetDepth(0));
  for(int n=0;n<4;n++){
   var zone=RadioPanelLayout.PRESETS.get(n);
   for(var piece:RadioFaceStyle.preset(n,n%2,false,false)){
    assertTrue(piece.x0()>=zone.x0()&&piece.x1()<=zone.x1());
    assertTrue(piece.y0()>=zone.y0()&&piece.y1()<=zone.y1());
    assertTrue(piece.front()<=.055f);
   }
   for(var f:RadioPanelLayout.Facing.values()){
    var p=RadioPanelLayout.front(f,zone.centerX(),zone.centerY(),0);
    var face=RadioPanelLayout.Face.valueOf(f.name());
    var hit=RadioPanelLayout.hit(f,face,p.x(),p.y(),p.z(),false);
    assertEquals(RadioPanelLayout.Action.PRESET_RECALL,hit.action());assertEquals(n,hit.slot());
   }
  }
 }
 @Test void dialNeedleMovesAndAllPiecesStayInsideCabinet(){
  for(int i=0;i<=205;i++){
   double x=RadioFaceStyle.needleX(i/205d);
   assertTrue(x>=RadioPanelLayout.DIAL.x0()&&x<=RadioPanelLayout.DIAL.x1());
   if(i>0)assertTrue(x>RadioFaceStyle.needleX((i-1)/205d));
  }
  var artwork=new ArrayList<RadioFaceStyle.Piece>();
  artwork.addAll(RadioFaceStyle.fixed());artwork.addAll(RadioFaceStyle.header(1023));artwork.addAll(RadioFaceStyle.dial(.7));
  for(var p:artwork){assertTrue(p.x0()>=0&&p.x1()<=32&&p.y0()>=0&&p.y1()<=32);assertTrue(p.back()>=0&&p.front()<=.055&&p.front()>=p.back());}
 }
}
