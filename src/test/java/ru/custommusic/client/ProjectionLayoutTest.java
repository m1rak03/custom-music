package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ProjectionLayoutTest {
 private final VideoSessions.Frame frame=new VideoSessions.Frame(0,0,1,1,16d/9);
 @Test void centredImageKeepsAspectAndBounds(){for(int aspect=1;aspect<=4;aspect++){var r=ProjectionLayout.fit(8,5,aspect,100,0,0,frame);assertTrue(r.visible());assertEquals(16d/9,(r.x1()-r.x0())/(r.y1()-r.y0()),1e-8);assertTrue(r.x0()>=-7.5&&r.x1()<=.5&&r.y0()>=-.5&&r.y1()<=4.5);}}

 @Test void portraitMovieUsesPillarboxingOnWideProjectorAndFullHeightOnTallScreen(){
  var vertical=new VideoSessions.Frame(0.34375f,0,0.65625f,1,9d/16);
  var wide=ProjectionLayout.fit(8,5,0,100,0,0,vertical);
  assertTrue(wide.visible());
  assertEquals(9d/16,(wide.x1()-wide.x0())/(wide.y1()-wide.y0()),1e-9);
  assertEquals(5,wide.y1()-wide.y0(),1e-9);
  assertEquals(.34375,wide.uAtMax(),1e-8);
  assertEquals(.65625,wide.uAtMin(),1e-8);
  var tall=ProjectionLayout.fit(5,8,4,100,0,0,vertical);
  assertTrue(tall.visible());
  assertEquals(9d/16,(tall.x1()-tall.x0())/(tall.y1()-tall.y0()),1e-9);
  assertEquals(8,tall.y1()-tall.y0(),1e-9);
  var zoom=ProjectionLayout.fit(8,5,4,200,0,0,vertical);
  assertTrue(zoom.visible());
  assertTrue(zoom.x0()>=-7.5&&zoom.x1()<=.5);
  assertTrue(zoom.y0()>=-.5&&zoom.y1()<=4.5);
 }
 @Test void zoomClipsUvsRatherThanDrawingOutsideScreen(){var r=ProjectionLayout.fit(8,5,1,200,0,0,frame);assertEquals(-7.5,r.x0());assertEquals(.5,r.x1());assertTrue(r.uAtMin()<1&&r.uAtMax()>0);assertTrue(r.vTop()>0&&r.vBottom()<1);}
 @Test void offsetsMoveImageAndCanMoveItCompletelyOutside(){var centred=ProjectionLayout.fit(4,3,1,50,0,0,frame);var moved=ProjectionLayout.fit(4,3,1,50,2,2,frame);assertTrue(moved.x0()<centred.x0()&&moved.y0()>centred.y0());assertFalse(ProjectionLayout.fit(1,1,1,25,32,32,frame).visible());}
}
