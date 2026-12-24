package ru.custommusic;

import java.util.EnumMap;
import ru.custommusic.MediaNetworkDiagnostics.*;

/** Explicitly allowlisted, versioned, locale-neutral report schema.
 * Never serialize the snapshot, diagnostic nodes, findings, NBT or arbitrary labels.
 * Identical counts and status enums always give identical text, regardless of layout. */
public final class DiagnosticExport {
    private DiagnosticExport(){}
    public static String format(Input input){
        var kinds=new EnumMap<Kind,Integer>(Kind.class);
        var statuses=new EnumMap<Status,Integer>(Status.class);
        int cables=0,routes=0;
        for(var node:input.nodes()){
            kinds.merge(node.kind(),1,Integer::sum);
            statuses.merge(node.status(),1,Integer::sum);
            if(node.kind()==Kind.CABLE)cables++;
            else if(node.status()==Status.CONNECTED)routes++;
        }
        var out=new StringBuilder("CustomMusic diagnostics v1\nscope=visible-only\n");
        out.append("projection_limited=").append(input.truncated()).append('\n')
            .append("anchor_status=").append(input.nodes().getFirst().status()).append('\n')
            .append("visible_devices=").append(input.nodes().size()-cables).append('\n')
            .append("visible_cables=").append(cables).append('\n')
            .append("visible_links=").append(input.edges().size()).append('\n')
            .append("confirmed_routes=").append(routes).append('\n')
            .append("playback_verified=unknown\n");
        for(var kind:Kind.values())out.append("kind.").append(kind).append('=').append(kinds.getOrDefault(kind,0)).append('\n');
        for(var status:Status.values())out.append("status.").append(status).append('=').append(statuses.getOrDefault(status,0)).append('\n');
        return out.toString();
    }
}
