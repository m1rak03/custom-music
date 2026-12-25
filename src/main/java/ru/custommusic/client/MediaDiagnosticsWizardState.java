package ru.custommusic.client;

import java.util.EnumMap;
import java.util.Map;
import ru.custommusic.MediaNetworkDiagnostics;
import ru.custommusic.DiagnosticExport;
import java.util.function.Consumer;

/** UI-only step cursor, reports bound to the exact accepted snapshot object. */
final class MediaDiagnosticsWizardState {
    private Object source;
    private String export;
    private Map<MediaNetworkDiagnostics.Goal,MediaNetworkDiagnostics.Report> reports=Map.of();
    private MediaNetworkDiagnostics.Goal goal=MediaNetworkDiagnostics.Goal.NETWORK;
    private int step;
    void clear(){
        // Retain only the user's goal and ordinal navigation cursor, not any
        // old finding, node index, status, or snapshot. Fresh reports clamp it.
        source=null;reports=Map.of();export=null;
    }
    void bind(Object snapshot,MediaNetworkDiagnostics.Input input){
        clear();
        if(snapshot==null)throw new IllegalArgumentException("snapshot required");
        var next=new EnumMap<MediaNetworkDiagnostics.Goal,MediaNetworkDiagnostics.Report>(MediaNetworkDiagnostics.Goal.class);
        for(var g:MediaNetworkDiagnostics.Goal.values())next.put(g,MediaNetworkDiagnostics.analyze(g,input));
        export=DiagnosticExport.format(input);reports=Map.copyOf(next);source=snapshot;clamp();
    }
    /** Caller rechecks the live permission and age before invoking the clipboard. */
    boolean copyReport(Object snapshot,Consumer<String> clipboard){
        if(report(snapshot)==null||export==null)return false;
        clipboard.accept(export);return true;
    }
    MediaNetworkDiagnostics.Goal goal(){return goal;}
    MediaNetworkDiagnostics.Report report(Object snapshot){return snapshot!=null&&source==snapshot?reports.get(goal):null;}
    MediaNetworkDiagnostics.Finding current(Object snapshot){
        var report=report(snapshot);return report==null||report.findings().isEmpty()?null:report.findings().get(step);
    }
    int step(){return step;}
    void chooseGoal(MediaNetworkDiagnostics.Goal next,Object snapshot,int preferredNode){
        goal=next;step=0;prefer(snapshot,preferredNode);
    }
    void prefer(Object snapshot,int preferredNode){
        var r=report(snapshot);step=0;
        if(r!=null&&preferredNode>=0)for(int i=0;i<r.findings().size();i++)if(r.findings().get(i).nodeIndex()==preferredNode){step=i;break;}
        clamp();
    }
    boolean move(Object snapshot,int delta){
        if(report(snapshot)==null)return false;
        int previous=step;step=Math.clamp(step+delta,0,Math.max(0,report(snapshot).findings().size()-1));
        return previous!=step;
    }
    record Layout(int cardTop,int cardBottom,int navY,int footerY){
        static Layout fit(MediaNetworkMapViewState.Layout map){
            return new Layout(82,map.height()-90,map.height()-79,map.footerY());
        }
    }
    private void clamp(){
        var r=reports.get(goal);if(r!=null)step=Math.clamp(step,0,Math.max(0,r.findings().size()-1));
    }
}
