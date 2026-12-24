package ru.custommusic.client;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class NamedOutputGroupViewStateTest {
    private final Object snapshot=new Object();
    private final UUID group=UUID.randomUUID();
    private NamedOutputGroupViewState bound(){
        var state=new NamedOutputGroupViewState();
        state.bind(snapshot,List.of(group));
        return state;
    }
    @Test void exactSnapshotAndExplicitGroupSelectionGuardEveryEdit(){
        var state=bound();
        assertFalse(state.start(snapshot,NamedOutputGroupViewState.Edit.DELETE,List.of(),0,""));
        assertFalse(state.pick(new Object(),group));
        assertTrue(state.pick(snapshot,group));
        assertFalse(state.start(new Object(),NamedOutputGroupViewState.Edit.DELETE,List.of(),0,""));
        assertTrue(state.start(snapshot,NamedOutputGroupViewState.Edit.DELETE,List.of(),0,""));
        assertTrue(state.ready(snapshot));
        assertFalse(state.ready(new Object()));
        assertFalse(state.pick(snapshot,group));
    }
    @Test void selectingHandlesCannotMutateOtherRowsOrExceedLimit(){
        var state=bound();
        assertTrue(state.pick(snapshot,group));
        assertTrue(state.start(snapshot,NamedOutputGroupViewState.Edit.ADD,List.of(3,7,10),2,""));
        assertFalse(state.toggle(snapshot,99));
        assertTrue(state.toggle(snapshot,3));
        assertTrue(state.toggle(snapshot,7));
        assertFalse(state.toggle(snapshot,10));
        assertEquals(List.of(3,7),state.handles(snapshot));
        assertTrue(state.ready(snapshot));
        assertTrue(state.toggle(snapshot,3));
        assertTrue(state.toggle(snapshot,10));
        assertEquals(List.of(7,10),state.handles(snapshot));
    }
    @Test void removingUnavailableIsExplicitAndNeverImplicit(){
        var state=bound();
        assertTrue(state.pick(snapshot,group));
        assertTrue(state.start(snapshot,NamedOutputGroupViewState.Edit.REMOVE,List.of(1,2,5),16,""));
        assertFalse(state.ready(snapshot));
        assertFalse(state.selectAll(snapshot,List.of(2,999)));
        assertEquals(List.of(),state.handles(snapshot));
        assertTrue(state.selectAll(snapshot,List.of(2,5)));
        assertEquals(List.of(2,5),state.handles(snapshot));
        assertTrue(state.ready(snapshot));
    }
    @Test void createAndRenameRequireBoundedNonblankLiteralName(){
        var state=bound();
        assertTrue(state.start(snapshot,NamedOutputGroupViewState.Edit.CREATE,List.of(1),16,""));
        assertFalse(state.ready(snapshot));
        assertFalse(state.name(snapshot,"x".repeat(33)));
        assertFalse(state.name(snapshot,"a\n"));
        assertFalse(state.name(snapshot,"a§b"));
        assertFalse(state.name(snapshot,"a\u202eb"));
        assertTrue(state.name(snapshot,"\u00a0"));
        assertFalse(state.ready(snapshot));
        assertTrue(state.name(snapshot,"  Сцена  "));
        assertTrue(state.ready(snapshot));
        assertEquals("Сцена",state.name(snapshot));
    }
    @Test void refreshOrContextLossForgetsNamesMembershipAndConfirmation(){
        var state=bound();
        state.pick(snapshot,group);
        state.start(snapshot,NamedOutputGroupViewState.Edit.RENAME,List.of(),0,"Екатеринбург");
        assertEquals("Екатеринбург",state.name(snapshot));
        var replacement=new Object();
        state.bind(replacement,List.of(group));
        assertFalse(state.ready(snapshot));
        assertEquals("",state.name(replacement));
        assertEquals(NamedOutputGroupViewState.Edit.NONE,state.edit());
        assertNull(state.selected());
        state.clear();
        assertFalse(state.pick(replacement,group));
    }
    @Test void powerLossTerminatesTheOldEditorEvenAfterPowerReturns(){
        var state=bound();
        state.pick(snapshot,group);
        state.start(snapshot,NamedOutputGroupViewState.Edit.DELETE,List.of(),0,"");
        assertTrue(state.contextCurrent(true));
        assertFalse(state.contextCurrent(false));
        state.loseContext();
        assertTrue(state.contextLost());
        assertFalse(state.contextCurrent(true));
        assertFalse(state.ready(snapshot));
        assertThrows(IllegalStateException.class,()->state.bind(new Object(),List.of(group)));
        assertTrue(new NamedOutputGroupViewState().contextCurrent(true));
    }
    @Test void pagesAndControlsStayInsideScaledLayout(){
        for(int[] wh:List.of(new int[]{320,180},new int[]{600,395},new int[]{1280,720},new int[]{800,230})){
            var l=NamedOutputGroupViewState.Layout.fit(wh[0],wh[1]);
            assertTrue(l.scale()>0&&l.scale()<=1);
            assertTrue(l.leftWidth()>=170);
            assertTrue(l.rightX()>l.x()+l.leftWidth());
            assertTrue(l.rowY(l.rows()-1)+18<=l.pagesY());
            assertTrue(l.pagesY()+20<=l.editorY());
            assertTrue(l.editorY()+20<=l.actionsY());
            assertTrue(l.actionsY()+20<=l.statusY());
            assertTrue(l.statusY()+10<=l.footerY());
            assertTrue(l.footerY()+20<l.height());
        }
    }
}
