package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import ru.custommusic.MediaNetworkDiagnostics.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class MediaDiagnosticsWizardStateTest {
    private static Input input(Status speaker,Status display){
        return new Input(false,List.of(new Node(0,0,0,Kind.COMPUTER,Status.READY),
            new Node(1,0,0,Kind.CABLE,Status.READY),
            new Node(2,0,0,Kind.SPEAKER,speaker),
            new Node(1,0,1,Kind.DISPLAY,display)),List.of(new Edge(0,1),new Edge(1,2),new Edge(1,3)));
    }
    @Test void goalSelectionAndPreferredNodeUseActualModelFindings(){
        var view=new MediaDiagnosticsWizardState();Object source=new Object();
        view.bind(source,input(Status.OFF,Status.NO_SOURCE));
        view.chooseGoal(Goal.NETWORK,source,3);
        assertEquals(3,view.current(source).nodeIndex());
        view.chooseGoal(Goal.SOUND,source,2);
        assertEquals(2,view.current(source).nodeIndex());
        assertTrue(view.report(source).findings().stream().noneMatch(f->f.nodeIndex()==3));
        view.chooseGoal(Goal.IMAGE,source,3);
        assertEquals(3,view.current(source).nodeIndex());
        assertTrue(view.report(source).findings().stream().noneMatch(f->f.nodeIndex()==2));
    }
    @Test void expiredOrReplacedSnapshotCannotRecoverOldReportOrAction(){
        var view=new MediaDiagnosticsWizardState();Object first=new Object(),second=new Object();
        view.bind(first,input(Status.OFF,Status.NO_SOURCE));
        var old=view.current(first);
        assertNotNull(old);assertNull(view.report(second));assertFalse(view.move(second,1));
        view.clear();
        assertNull(view.report(first));assertNull(view.current(first));assertFalse(view.move(first,1));
        // Identical coordinates with changed statuses require a new report.
        view.bind(second,input(Status.CONNECTED,Status.CONNECTED));
        assertNull(view.report(first));assertNull(view.current(first));
        assertTrue(view.report(second).noVisibleIssues());
        assertNotEquals(old,view.current(second));
    }
    @Test void stepNavigationIsBoundedAndClampsAfterSmallerFreshReport(){
        var view=new MediaDiagnosticsWizardState();Object first=new Object(),fresh=new Object();
        view.bind(first,input(Status.OFF,Status.NO_SOURCE));
        view.prefer(first,-1);
        assertFalse(view.move(first,-1));
        while(view.move(first,1)){}
        assertEquals(view.report(first).findings().size()-1,view.step());
        view.clear();view.bind(fresh,input(Status.CONNECTED,Status.CONNECTED));
        assertEquals(0,view.step());assertFalse(view.move(fresh,1));
    }
    @Test void choosingGoalWhileLoadingKeepsNoStaleInput(){
        var view=new MediaDiagnosticsWizardState();Object fresh=new Object();
        view.chooseGoal(Goal.SOUND,null,-1);
        assertEquals(Goal.SOUND,view.goal());assertNull(view.current(fresh));
        view.bind(fresh,input(Status.OFF,Status.NO_SOURCE));
        assertEquals(Goal.SOUND,view.goal());assertEquals(2,view.current(fresh).nodeIndex());
    }
    @Test void compactWizardCardAndButtonsFitExistingScaledMapLayout(){
        for(int[] size:new int[][]{{280,180},{320,240},{640,360},{690,400},{1920,1080}}){
            var map=MediaNetworkMapViewState.Layout.fit(size[0],size[1]);
            var wizard=MediaDiagnosticsWizardState.Layout.fit(map);
            assertTrue(wizard.cardTop()+172+18<wizard.cardBottom()-27);
            assertTrue(wizard.cardBottom()<wizard.navY());
            assertTrue(wizard.navY()+20<wizard.footerY());
            assertTrue(wizard.footerY()+20<=map.height());
            assertTrue(map.content()>=576);
            assertTrue(132+168+132<map.content(),"Wizard controls remain separate at minimal width");
        }
    }
}
