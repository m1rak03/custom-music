package ru.custommusic;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.EquipmentPanelLayout.*;

class EquipmentPhysicalPanelTest {
    private static Action hit(Kind k,Facing f,double u,double v,boolean shift){
        double x=u/16.,y=1-v/16.;
        return switch(f){
            case NORTH->EquipmentPanelLayout.hit(k,f,Face.NORTH,1-x,y,0,shift);
            case SOUTH->EquipmentPanelLayout.hit(k,f,Face.SOUTH,x,y,1,shift);
            case EAST->EquipmentPanelLayout.hit(k,f,Face.EAST,1,y,1-x,shift);
            case WEST->EquipmentPanelLayout.hit(k,f,Face.WEST,0,y,x,shift);
        };
    }
    @Test void allFacingsUseSameFrontViewAndExactShiftUnlink(){
        for(var f:Facing.values()){
            assertEquals(Action.RANGE_DOWN,hit(Kind.TRANSMITTER,f,3,12,false));
            assertEquals(Action.TOGGLE_PAIR,hit(Kind.TRANSMITTER,f,8,12,false));
            assertEquals(Action.RANGE_UP,hit(Kind.TRANSMITTER,f,13,12,false));
            assertEquals(Action.GUI,hit(Kind.TRANSMITTER,f,8,12,true));
            assertEquals(Action.STATUS,hit(Kind.RECEIVER,f,3,12,false));
            assertEquals(Action.GUI,hit(Kind.RECEIVER,f,8,12,false));
            assertEquals(Action.STATUS,hit(Kind.RECEIVER,f,13,12,false));
            assertEquals(Action.UNLINK,hit(Kind.RECEIVER,f,13,12,true));
            assertEquals(Action.STATUS,hit(Kind.STORAGE,f,3,12,false));
            assertEquals(Action.GUI,hit(Kind.STORAGE,f,8,12,false));
            assertEquals(Action.GUI,hit(Kind.RECEIVER,f,13,7,true));
        }
    }
    @Test void malformedCoordinatesAndWrongPlaneAreNeverActions(){
        assertEquals(Action.INVALID,EquipmentPanelLayout.hit(Kind.TRANSMITTER,Facing.NORTH,Face.NORTH,Double.NaN,.25,0,false));
        assertEquals(Action.INVALID,EquipmentPanelLayout.hit(Kind.TRANSMITTER,Facing.NORTH,Face.NORTH,.8,.25,.5,false));
        assertEquals(Action.INVALID,EquipmentPanelLayout.hit(Kind.TRANSMITTER,Facing.NORTH,Face.NORTH,1.1,.25,0,false));
        assertEquals(Action.GUI,EquipmentPanelLayout.hit(Kind.TRANSMITTER,Facing.NORTH,Face.SOUTH,.8,.25,1,false));
        assertEquals(Action.GUI,hit(Kind.TRANSMITTER,Facing.NORTH,5,12,false));
        assertEquals(Action.GUI,hit(Kind.TRANSMITTER,Facing.NORTH,6,9,false));
    }
    @Test void indicatorsDistinguishRememberedFromActualSignal(){
        assertEquals(0,linkState(false,false));assertEquals(1,linkState(true,false));assertEquals(2,linkState(true,true));
        assertEquals(1,rangeStep(1));assertEquals(1,rangeStep(16));assertEquals(2,rangeStep(17));assertEquals(8,rangeStep(128));
    }
    @Test void storageReadOnlyCommittedAggregationIsScopedAndOverflowSafe(){
        var a=UUID.randomUUID();var b=UUID.randomUUID();var absent=UUID.randomUUID();
        var counts=Map.of(a,new StoragePanelSummary(2,20),b,new StoragePanelSummary(3,30));
        assertEquals(new StoragePanelSummary(2,20),StoragePanelSummary.group(counts,Set.of(a,absent)));
        assertEquals(new StoragePanelSummary(5,50),StoragePanelSummary.group(counts,Set.of(a,b)));
        assertEquals(StoragePanelSummary.EMPTY,StoragePanelSummary.group(counts,Set.of(absent)));
        assertEquals(Long.MAX_VALUE,new StoragePanelSummary(Long.MAX_VALUE,Long.MAX_VALUE).plus(new StoragePanelSummary(1,1)).bytes());
        assertThrows(IllegalArgumentException.class,()->new StoragePanelSummary(1,-1));
    }
}
