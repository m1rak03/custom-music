package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProjectionPictureTest {
 @Test void exactOpticalLinkRejectsOldControllerReplacementAndWrongFacing(){
   assertTrue(ProjectionPicture.linked(42,42L,true,true,"ready"));
   assertFalse(ProjectionPicture.linked(42,43L,true,true,"ready"));
   assertFalse(ProjectionPicture.linked(42,null,true,true,"ready"));
   assertFalse(ProjectionPicture.linked(42,42L,false,true,"ready"));
   assertFalse(ProjectionPicture.linked(42,42L,true,false,"ready"));
   assertFalse(ProjectionPicture.linked(42,42L,true,true,"blocked"));
 }
 @Test void noPictureOrDecoderWhenLightIsOffOrViewIsDenied(){
   assertTrue(ProjectionPicture.content(true,true,80,true));
   assertFalse(ProjectionPicture.content(false,true,80,true));
   assertFalse(ProjectionPicture.content(true,false,80,true));
   assertFalse(ProjectionPicture.content(true,true,0,true));
   assertFalse(ProjectionPicture.content(true,true,100,false));
   assertTrue(ProjectionPicture.black(true,true,0));assertFalse(ProjectionPicture.black(true,false,0));
   assertEquals(0,ProjectionPicture.intensity(0));assertEquals(127,ProjectionPicture.intensity(50));assertEquals(255,ProjectionPicture.intensity(100));
 }
 @Test void relayRequiresConfirmedRouteAndMustNotReplaceSharedVideo(){
   assertTrue(ProjectionPicture.relay(true,false,"connected",true));
   assertFalse(ProjectionPicture.relay(true,true,"connected",true));
   assertFalse(ProjectionPicture.relay(true,false,"pending",true));
   assertFalse(ProjectionPicture.relay(true,false,"connected",false));
   assertFalse(ProjectionPicture.relay(false,false,"connected",true));
 }
 @Test void actualFourByThreeRelayFrameFillsFourByThreeCanvasRatherThanStretching(){
   var actual=new VideoSessions.Frame(0,0,1,1,ProjectionPicture.captureAspect(800,600));
   var correct=ProjectionLayout.fit(8,6,0,100,0,0,actual);
   // Former hardcoded 16:9 squashed the 4:3 image into a 16:9 letterbox.
   var old=ProjectionLayout.fit(8,6,0,100,0,0,new VideoSessions.Frame(0,0,1,1,16d/9));
   assertEquals(8,correct.x1()-correct.x0(),1e-8);assertEquals(6,correct.y1()-correct.y0(),1e-8);
   assertEquals(4.5,old.y1()-old.y0(),1e-8);
 }
 @Test void actualPortraitRelayPreservesAspectAndFullTextureCorners(){
   var actual=new VideoSessions.Frame(0,0,1,1,ProjectionPicture.captureAspect(540,960));
   var r=ProjectionLayout.fit(9,16,0,100,0,0,actual);
   assertEquals(9d/16,(r.x1()-r.x0())/(r.y1()-r.y0()),1e-8);assertEquals(16,r.y1()-r.y0(),1e-8);
   assertEquals(1,r.uAtMin(),1e-6);assertEquals(0,r.uAtMax(),1e-6);
   assertEquals(0,r.vTop(),1e-6);assertEquals(1,r.vBottom(),1e-6);
   assertEquals(16d/9,ProjectionPicture.captureAspect(0,0));
 }
}
