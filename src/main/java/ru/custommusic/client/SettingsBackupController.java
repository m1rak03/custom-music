package ru.custommusic.client;

import java.io.IOException;
import java.util.Objects;

/** Preview tickets authorize exactly their displayed values, not subsequent file/config changes. */
final class SettingsBackupController {
    enum Action {BACKUP,RESTORE,UNDO}
    enum Result {PREVIEW, MISSING, INVALID, UNAVAILABLE, STALE, BACKED_UP, RESTORED, NO_CHANGE,
                 IO_ERROR, ROLLED_BACK, RECOVERY_REQUIRED}
    interface Port {
        ClientSettingsSnapshot current();
        void stage(ClientSettingsSnapshot next);
        void persistUi()throws IOException;
        void persistLimits()throws IOException;
    }
    record Preview(Action action,ClientSettingsSnapshot current,ClientSettingsSnapshot target,
                   SettingsBackupStore.ReadResult source,boolean overwrite){}
    private final SettingsBackupStore store;
    private final Port port;
    private Preview pending;
    SettingsBackupController(SettingsBackupStore store,Port port){this.store=Objects.requireNonNull(store);this.port=Objects.requireNonNull(port);}
    Preview preview(){return pending;}
    void cancel(){pending=null;}
    ClientSettingsSnapshot current(){
        try{return port.current();}
        catch(RuntimeException unavailable){return null;}
    }
    SettingsBackupStore.ReadResult read(SettingsBackupStore.Slot slot){return store.read(slot);}
    private static SettingsBackupStore.Slot source(Action action){return action==Action.UNDO?SettingsBackupStore.Slot.PREVIOUS:SettingsBackupStore.Slot.BACKUP;}
    Result prepare(Action action){
        pending=null;
        var before=current();if(before==null)return Result.UNAVAILABLE;
        var file=store.read(source(action));
        if(file.state()==SettingsBackupStore.State.INVALID)return Result.INVALID;
        if(file.state()==SettingsBackupStore.State.UNAVAILABLE)return Result.IO_ERROR;
        if(action!=Action.BACKUP&&file.state()==SettingsBackupStore.State.MISSING)return Result.MISSING;
        pending=new Preview(action,before,action==Action.BACKUP?before:file.settings(),file,
            action==Action.BACKUP&&file.state()==SettingsBackupStore.State.VALID);
        return Result.PREVIEW;
    }
    Result confirm(Preview ticket){
        if(ticket==null||pending!=ticket)return Result.STALE;
        pending=null;
        var now=current();
        if(now==null)return Result.UNAVAILABLE;
        if(!now.equals(ticket.current())||!store.read(source(ticket.action())).equals(ticket.source()))return Result.STALE;
        if(ticket.action()==Action.BACKUP){
            try{store.write(SettingsBackupStore.Slot.BACKUP,now);return Result.BACKED_UP;}
            catch(IOException|RuntimeException failure){return Result.IO_ERROR;}
        }
        var next=ticket.target();
        if(now.equals(next))return Result.NO_CHANGE;
        // Durable recovery snapshot MUST exist before any config change, including Undo.
        // Preserve a previously valid undo across a fully rolled-back attempt.
        var prior=store.read(SettingsBackupStore.Slot.PREVIOUS);
        if(prior.state()==SettingsBackupStore.State.INVALID||prior.state()==SettingsBackupStore.State.UNAVAILABLE)return Result.IO_ERROR;
        if(ticket.action()==Action.UNDO&&!prior.equals(ticket.source()))return Result.STALE;
        try{store.write(SettingsBackupStore.Slot.PREVIOUS,now);}
        catch(IOException|RuntimeException failure){return Result.IO_ERROR;}
        // A local config watcher may reload while the snapshot is written. Decline stale writes.
        if(!now.equals(current()))return preservePrior(prior,now)?Result.STALE:Result.IO_ERROR;
        boolean ui=now.menuScale()!=next.menuScale(),limits=!now.sameLimits(next);
        try{
            port.stage(next);
            if(!next.equals(port.current()))throw new IllegalStateException("Config changed while staging");
            if(ui)port.persistUi();
            if(limits)port.persistLimits();
            if(!next.equals(port.current()))throw new IllegalStateException("Config changed while saving");
            return Result.RESTORED;
        }catch(IOException|RuntimeException failure){
            // Restore both in-memory values and every changed config file independently;
            // on a second failure report recovery needed (never falsely claim full rollback).
            try{port.stage(now);if(!now.equals(port.current()))return Result.RECOVERY_REQUIRED;}
            catch(RuntimeException rollbackFailed){return Result.RECOVERY_REQUIRED;}
            boolean restored=true;
            if(ui)try{port.persistUi();}catch(IOException|RuntimeException failed){restored=false;}
            if(limits)try{port.persistLimits();}catch(IOException|RuntimeException failed){restored=false;}
            if(!restored||!now.equals(current()))return Result.RECOVERY_REQUIRED;
            return preservePrior(prior,now)?Result.ROLLED_BACK:Result.RECOVERY_REQUIRED;
        }
    }
    private boolean preservePrior(SettingsBackupStore.ReadResult prior,ClientSettingsSnapshot written){
        if(prior.state()!=SettingsBackupStore.State.VALID||prior.settings().equals(written))return true;
        // A complete rollback means the earlier undo remains useful. Never overwrite an
        // externally replaced snapshot, even on the error recovery path.
        if(!store.read(SettingsBackupStore.Slot.PREVIOUS).equals(new SettingsBackupStore.ReadResult(SettingsBackupStore.State.VALID,written)))return false;
        try{store.write(SettingsBackupStore.Slot.PREVIOUS,prior.settings());return true;}
        catch(IOException|RuntimeException failure){return false;}
    }
}
