package ru.custommusic;
import java.util.*;
/** Snapshots count only committed available records, never temporary uploads or reserved data. */
public record StoragePanelSummary(long files,long bytes) {
    public static final StoragePanelSummary EMPTY=new StoragePanelSummary(0,0);
    public StoragePanelSummary{if(files<0||bytes<0)throw new IllegalArgumentException("negative storage");}
    public StoragePanelSummary plus(StoragePanelSummary other){return new StoragePanelSummary(add(files,other.files),add(bytes,other.bytes));}
    public static StoragePanelSummary group(Map<UUID,StoragePanelSummary> counts,Set<UUID> visible){
        StoragePanelSummary sum=EMPTY;
        for(var id:visible)sum=sum.plus(counts.getOrDefault(id,EMPTY));
        return sum;
    }
    private static long add(long a,long b){return Long.MAX_VALUE-a<b?Long.MAX_VALUE:a+b;}
}
