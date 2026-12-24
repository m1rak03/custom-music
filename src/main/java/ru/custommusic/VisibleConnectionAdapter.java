package ru.custommusic;

/** All observations come from one already-accepted S1 projection, never the world index.
 * Limits must be the server configuration applied to the same connection, or zero if unknown. */
public final class VisibleConnectionAdapter {
    private VisibleConnectionAdapter(){}
    public static VisibleConnectionMonitor.Reading read(MediaNetworkMapNetwork.Snapshot snapshot,int cableLimit,int deviceLimit){
        if(snapshot==null||snapshot.nodes().getFirst().status()==MediaNetworkMapNetwork.Status.PENDING)return null;
        int cables=0,routes=0;
        for(var n:snapshot.nodes()){
            if(n.kind()==MediaNetworkMapNetwork.Kind.CABLE)cables++;
            if(n.status()==MediaNetworkMapNetwork.Status.CONNECTED)routes++;
        }
        return new VisibleConnectionMonitor.Reading(cables,snapshot.nodes().size()-cables,snapshot.edges().size(),routes,cableLimit,deviceLimit,snapshot.truncated());
    }
}
