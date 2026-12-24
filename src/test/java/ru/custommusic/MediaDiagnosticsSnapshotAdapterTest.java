package ru.custommusic;

import java.util.*;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;
import ru.custommusic.MediaNetworkMapNetwork.*;
import static org.junit.jupiter.api.Assertions.*;

class MediaDiagnosticsSnapshotAdapterTest {
    private static Snapshot packet(BlockPos anchor,UUID device,int menu,long nonce,boolean truncated){
        // Valid, connected visible projection. Never read world or media.
        var nodes=List.of(new Node(0,0,0,Kind.COMPUTER,Status.READY),
                new Node(-1,0,0,Kind.CABLE,Status.READY),
                new Node(-2,0,0,Kind.DISPLAY,Status.CONNECTED),
                new Node(-1,1,0,Kind.SPEAKER,Status.OFF));
        return new Snapshot(anchor,device,menu,nonce,truncated,nodes,List.of(new Edge(0,1),new Edge(1,2),new Edge(1,3)));
    }
    @Test void exactVisibleRelativeTopologyAndStatusesAreProjectedWithoutPacketIdentity(){
        var privateId=UUID.fromString("12345678-9123-4567-8123-456789abcdef");
        var first=MediaDiagnosticsSnapshotAdapter.fromSnapshot(packet(new BlockPos(135701,133,-219471),privateId,71,Long.MIN_VALUE+41,true));
        var second=MediaDiagnosticsSnapshotAdapter.fromSnapshot(packet(new BlockPos(-50731,64,412345),UUID.randomUUID(),9,Long.MAX_VALUE,false));
        assertEquals(first.nodes(),second.nodes());
        assertEquals(first.edges(),second.edges());
        assertTrue(first.truncated());assertFalse(second.truncated());
        assertEquals(List.of(
                new MediaNetworkDiagnostics.Node(0,0,0,MediaNetworkDiagnostics.Kind.COMPUTER,MediaNetworkDiagnostics.Status.READY),
                new MediaNetworkDiagnostics.Node(-1,0,0,MediaNetworkDiagnostics.Kind.CABLE,MediaNetworkDiagnostics.Status.READY),
                new MediaNetworkDiagnostics.Node(-2,0,0,MediaNetworkDiagnostics.Kind.DISPLAY,MediaNetworkDiagnostics.Status.CONNECTED),
                new MediaNetworkDiagnostics.Node(-1,1,0,MediaNetworkDiagnostics.Kind.SPEAKER,MediaNetworkDiagnostics.Status.OFF)),first.nodes());
        assertEquals(List.of(new MediaNetworkDiagnostics.Edge(0,1),new MediaNetworkDiagnostics.Edge(1,2),new MediaNetworkDiagnostics.Edge(1,3)),first.edges());
        var sameProjection=MediaDiagnosticsSnapshotAdapter.fromSnapshot(packet(BlockPos.ZERO,UUID.randomUUID(),0,0,true));
        assertEquals(first,sameProjection,"Same permitted topology, irrespective of private header and origin, yields identical input");
        for(var goal:MediaNetworkDiagnostics.Goal.values())
            assertEquals(MediaNetworkDiagnostics.analyze(goal,first),MediaNetworkDiagnostics.analyze(goal,sameProjection),
                "A diagnostic goal cannot distinguish private snapshot headers");
        String serialized=first.toString();
        assertFalse(serialized.contains(privateId.toString()));
        assertFalse(serialized.contains("135701"));assertFalse(serialized.contains("-219471"));
        assertFalse(serialized.contains(Long.toString(Long.MIN_VALUE+41)));
        assertThrows(UnsupportedOperationException.class,()->first.nodes().clear());
        assertThrows(UnsupportedOperationException.class,()->first.edges().clear());
    }
    @Test void mirrorEveryProtocolEnumAndRejectMissingSnapshot(){
        assertEquals(new HashSet<>(Arrays.stream(Kind.values()).map(Enum::name).toList()),new HashSet<>(Arrays.stream(MediaNetworkDiagnostics.Kind.values()).map(Enum::name).toList()));
        assertEquals(new HashSet<>(Arrays.stream(Status.values()).map(Enum::name).toList()),new HashSet<>(Arrays.stream(MediaNetworkDiagnostics.Status.values()).map(Enum::name).toList()));
        assertThrows(NullPointerException.class,()->MediaDiagnosticsSnapshotAdapter.fromSnapshot(null));
    }
}
