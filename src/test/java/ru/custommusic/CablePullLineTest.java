package ru.custommusic;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class CablePullLineTest {
    private static CablePullLine.Cell pos(int x,int y,int z){return new CablePullLine.Cell(x,y,z);}
    @Test void directionAndInclusiveBounds(){
        for(int axis=0;axis<3;axis++)for(int sign:new int[]{-1,1}) {
            int x=axis==0?sign:0,y=axis==1?sign:0,z=axis==2?sign:0;
            var cells=CablePullLine.between(pos(4,5,6),pos(4+15*x,5+15*y,6+15*z));
            assertEquals(16,cells.size());
            for(int i=0;i<16;i++)assertEquals(pos(4+i*x,5+i*y,6+i*z),cells.get(i));
        }
    }
    @Test void invalidLinesNeverAllocateLargeBuffers(){
        for(var bad:new CablePullLine.Cell[]{pos(16,0,0),pos(0,2,1),pos(2,2,2),pos(Integer.MIN_VALUE,0,0)})
            assertTrue(CablePullLine.between(pos(0,0,0),bad).isEmpty());
        assertTrue(CablePullLine.between(pos(Integer.MIN_VALUE,0,0),pos(Integer.MAX_VALUE,0,0)).isEmpty());
        assertEquals(java.util.List.of(pos(0,0,0)),CablePullLine.between(pos(0,0,0),pos(0,0,0)));
    }
}
