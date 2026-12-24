package ru.custommusic;

import java.util.Objects;
import java.util.UUID;

/** Ephemeral, tick-based hysteresis for an explicitly configured pair. */
public final class MediaFallbackState {
    public static final int BACKUP_DELAY=10,PRIMARY_RETURN_DELAY=40;
    public record Decision(UUID selected,long recheckAt){}
    private UUID candidate;
    private long since;
    public Decision evaluate(long now,UUID active,UUID primary,UUID backup,boolean primaryReady,boolean backupReady){
        if(primary==null||backup==null||primary.equals(backup)){clear();return new Decision(primaryReady?primary:null,-1);}
        boolean onBackup=backupReady&&backup.equals(active);
        if(primaryReady){
            if(!onBackup){clear();return new Decision(primary,-1);}
            return waitFor(now,primary,backup,PRIMARY_RETURN_DELAY);
        }
        if(!backupReady){clear();return new Decision(null,-1);}
        if(onBackup){clear();return new Decision(backup,-1);}
        return waitFor(now,backup,null,BACKUP_DELAY);
    }
    private Decision waitFor(long now,UUID desired,UUID temporary,int delay){
        if(!Objects.equals(candidate,desired)||now<since){candidate=desired;since=now;}
        if(now-since>=delay){clear();return new Decision(desired,-1);}
        return new Decision(temporary,since+delay);
    }
    public void clear(){candidate=null;since=0;}
}
