package ru.custommusic;

import java.util.Objects;

/**
 * Data-minimizing adapter for an already authorized, current wired-media snapshot.
 * It carries only bounded relative topology and status enums into the pure wizard
 * model. The caller must enforce the existing menu/connection/nonce and freshness
 * gate; this adapter neither authenticates a reply nor sends any request.
 */
public final class MediaDiagnosticsSnapshotAdapter {
    private MediaDiagnosticsSnapshotAdapter(){}

    public static MediaNetworkDiagnostics.Input fromSnapshot(MediaNetworkMapNetwork.Snapshot source){
        Objects.requireNonNull(source,"Current authorized map snapshot required");
        // Do not retain the packet, absolute anchor, UUID, nonce, menu ID or world.
        // Enum names are deliberately aligned; unknown values fail closed.
        var nodes=source.nodes().stream().map(node->new MediaNetworkDiagnostics.Node(
                node.x(),node.y(),node.z(),
                MediaNetworkDiagnostics.Kind.valueOf(node.kind().name()),
                MediaNetworkDiagnostics.Status.valueOf(node.status().name()))).toList();
        var edges=source.edges().stream().map(edge->new MediaNetworkDiagnostics.Edge(edge.from(),edge.to())).toList();
        return new MediaNetworkDiagnostics.Input(source.truncated(),nodes,edges);
    }
}
