package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.PhysicalPanelLayout.*;
class PhysicalPanelLayoutTest {
 @Test void allFacingsUseTheSameTopKnobsAndCutouts(){
  for(var f:Facing.values()){
   for(var k:new double[][]{{3.5,5,0},{9.5,5,1}}){var p=top(f,k[0],k[1],9);assertEquals(k[2]==0?Action.SHOW:Action.IDLE,cinema(f,Face.UP,p.x(),p.y(),p.z(),false));}
   var p=top(f,11,11,8);assertEquals(Action.GUI,cinema(f,Face.UP,p.x(),p.y(),p.z(),false));assertEquals(Action.GUI,cinema(f,Face.UP,p.x(),p.y(),p.z(),true));
  }
 }
 @Test void tvFrontHasThreeControlsAndSupportsBothCabinetDepths(){
  for(boolean old:new boolean[]{false,true})for(var f:Facing.values()){
   for(int i=0;i<3;i++){double u=3.5+4.5*i;var p=front(f,u,2.4,displayDepth(old));assertEquals(new Action[]{Action.POWER,Action.BRIGHTNESS,Action.ASPECT}[i],display(f,Face.valueOf(f.name()),p.x(),p.y(),p.z(),old,false));}
   var p=front(f,4,8,displayDepth(old));assertEquals(Action.GUI,display(f,Face.valueOf(f.name()),p.x(),p.y(),p.z(),old,false));
   var q=front(f,3.5,2.4,displayDepth(old));assertEquals(Action.GUI,display(f,Face.valueOf(f.name()),q.x(),q.y(),q.z(),old,true));
   var b=front(f,8,2.4,displayDepth(old));assertEquals(Action.BRIGHTNESS,display(f,Face.valueOf(f.name()),b.x(),b.y(),b.z(),old,true));
  }
 }
 @Test void noWrongFaceOrPlaneCanHitARegulator(){
  for(var f:Facing.values()){
   var p=front(f,4,2.4,9);assertEquals(Action.GUI,display(f,Face.valueOf(f.name()),p.x(),p.y(),p.z(),false,false));var q=front(f,4,2.4,displayDepth(false));assertEquals(Action.GUI,display(f,Face.UP,q.x(),q.y(),q.z(),false,false));
   assertEquals(Action.INVALID,cinema(f,Face.UP,Double.NaN,.5,0,false));
  }
 }
 @Test void boundedTurnsAndAnimationAreStateDerived(){assertEquals(15,lightStep(15,false));assertEquals(0,lightStep(0,true));assertEquals(100,brightnessStep(98,false));assertEquals(0,brightnessStep(2,true));assertEquals(4,aspectStep(0,true));assertEquals(0,aspectStep(4,false));
  assertEquals(1,approach(0,1,100),.00001);assertEquals(.2,approach(.2,1,0));assertEquals(.4,approach(0,.4,-1));assertTrue(approach(0,1,2)>0&&approach(0,1,2)<1);}
 @Test void physicalPowerOnCannotResumeDistancePausedPlayback(){assertFalse(safePowerToggle(false,true));assertTrue(safePowerToggle(false,false));assertTrue(safePowerToggle(true,true));}
}
