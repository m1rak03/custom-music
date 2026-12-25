package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.WallPanelGeometry.*;
class WallPanelGeometryTest {
 private static double[] world(F f,double x,double z){return switch(f){case NORTH->new double[]{x,z};case EAST->new double[]{1-z,x};case SOUTH->new double[]{1-x,1-z};case WEST->new double[]{z,1-x};};}
 @Test void allTabsMatchMeshAndRejectRearFace(){for(F f:F.values())for(D d:new D[]{D.SCREEN,D.WALL}){
   double[] w=world(f,2.0/16,(d==D.SCREEN?7.5:7)/16d);assertEquals(d==D.SCREEN?K.GRID:K.INFO,key(d,f,f.name(),w[0],1.2/16,w[1]));
   assertNull(key(d,f,"DOWN",w[0],1.2/16,w[1]));assertNull(key(d,f,f.name(),w[0],.49,w[1]));}}
 @Test void keycapsRotateAndAllowRestOfKeyboard(){for(F f:F.values())for(K k:new K[]{K.LINK,K.CHECK}){
   double[] w=world(f,(k==K.LINK?3.5:7)/16,10.5/16);assertEquals(k,key(D.KEYBOARD,f,"UP",w[0],3.38/16,w[1]));
   assertNull(key(D.KEYBOARD,f,"DOWN",w[0],3.38/16,w[1]));
   assertNull(key(D.KEYBOARD,f,"UP",w[0],3./16,w[1]));w=world(f,12./16,10.5/16);assertNull(key(D.KEYBOARD,f,"UP",w[0],3.38/16,w[1]));}}
 @Test void rejectNaNBackPlanesAndSideApproaches(){assertNull(key(D.WALL,F.NORTH,"NORTH",2./16,1./16,9./16));assertNull(key(D.SCREEN,F.NORTH,"NORTH",2./16,1./16,Double.NaN));assertNull(key(D.KEYBOARD,F.NORTH,"UP",3./16,1.,10./16));}
 @Test void expiryIsBoundedAndReversible(){assertFalse(on(100,0));assertEquals(300,toggle(100,0));assertTrue(on(299,300));assertEquals(0,toggle(101,300));assertFalse(on(300,300));assertFalse(on(100,301));assertFalse(on(5,Long.MAX_VALUE));assertFalse(on(-1,199));assertEquals(0,toggle(Long.MAX_VALUE-12,0));}
 @Test void strokeGrowsOnlyFromLiveGrid(){assertEquals(0,span(100,0,0));assertEquals(0,span(100,300,0));assertTrue(span(103,300,.5)>0&&span(103,300,.5)<1);assertEquals(1,span(110,300,0));assertEquals(0,span(300,300,0));assertTrue(Double.isFinite(span(103,300,Double.NaN)));}
}
