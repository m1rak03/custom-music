package ru.custommusic.client;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import ru.custommusic.MediaNetworkDiagnostics.Input;
import ru.custommusic.MediaNetworkDiagnostics.Node;
import ru.custommusic.MediaNetworkDiagnostics.Edge;
import ru.custommusic.MediaNetworkDiagnostics.Kind;
import ru.custommusic.MediaNetworkDiagnostics.Status;
import ru.custommusic.DiagnosticExport;

final class DiagnosticExportTest {
    private static Input fixture(int side,boolean partial){
        return new Input(partial,List.of(
            new Node(0,0,0,Kind.COMPUTER,Status.READY),
            new Node(side,0,0,Kind.CABLE,Status.READY),
            new Node(side*2,0,0,Kind.DISPLAY,Status.CONNECTED)),
            List.of(new Edge(0,1),new Edge(1,2)));
    }
    @Test void stableBoundedAggregateDoesNotContainTopology(){
        String report=DiagnosticExport.format(fixture(1,false));
        assertEquals(report,DiagnosticExport.format(fixture(-1,false)));
        assertTrue(report.startsWith("CustomMusic diagnostics v1\nscope=visible-only\n"));
        assertTrue(report.contains("\nvisible_devices=2\nvisible_cables=1\nvisible_links=2\nconfirmed_routes=1\n"));
        assertTrue(report.contains("\nstatus.CONNECTED=1\n"));
        assertTrue(report.contains("\nplayback_verified=unknown\n"));
        assertFalse(report.contains("http"));assertFalse(report.contains("x="));assertTrue(report.length()<1024);
    }
    @Test void limitedAndPendingAreNotHealthy(){
        var pending=new Input(true,List.of(new Node(0,0,0,Kind.COMPUTER,Status.PENDING)),List.of());
        String report=DiagnosticExport.format(pending);
        assertTrue(report.contains("\nprojection_limited=true\n"));
        assertTrue(report.contains("\nanchor_status=PENDING\n"));
        assertTrue(report.contains("\nplayback_verified=unknown\n"));
        assertTrue(report.contains("\nconfirmed_routes=0\n"));
    }
    @Test void copyRequiresExactBoundSnapshotAndClearsAfterInvalidation(){
        var state=new MediaDiagnosticsWizardState();var token=new Object();
        var out=new java.util.ArrayList<String>();
        assertFalse(state.copyReport(token,out::add));
        state.bind(token,fixture(1,false));
        assertFalse(state.copyReport(new Object(),out::add));
        assertTrue(out.isEmpty());
        assertTrue(state.copyReport(token,out::add));assertEquals(List.of(DiagnosticExport.format(fixture(1,false))),out);
        state.clear();assertFalse(state.copyReport(token,out::add));assertEquals(1,out.size());
        state.bind(new Object(),fixture(1,true));assertFalse(state.copyReport(token,out::add));assertEquals(1,out.size());
    }
}
