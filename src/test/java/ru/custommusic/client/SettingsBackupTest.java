package ru.custommusic.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

final class SettingsBackupTest {
    private static final ClientSettingsSnapshot FIRST=new ClientSettingsSnapshot(100,4,8,32,8,1280,720);
    private static final ClientSettingsSnapshot SECOND=new ClientSettingsSnapshot(175,6,12,48,10,1920,1080);

    @Test void strictSchemaRoundTripAndNoPrivateFields(@TempDir Path directory)throws Exception{
        var store=new SettingsBackupStore(directory.resolve("backup"));
        assertEquals(SettingsBackupStore.State.MISSING,store.read(SettingsBackupStore.Slot.BACKUP).state());
        store.write(SettingsBackupStore.Slot.BACKUP,FIRST);
        assertEquals(FIRST,store.read(SettingsBackupStore.Slot.BACKUP).settings());
        Path path=directory.resolve("backup/backup.json");
        String raw=Files.readString(path);
        assertTrue(raw.contains("\"schema\":1"));
        assertFalse(raw.contains("http"));assertFalse(raw.contains("token"));assertFalse(raw.contains("path"));
        for(String bad:new String[]{
                raw.replace("\"schema\":1","\"schema\":2"),
                raw.replace("\"menuScale\":100","\"menuScale\":201"),
                raw.replace("\"menuScale\":100","\"menuScale\":\"100\""),
                raw.replace("\"menuScale\":100","\"menuScale\":100.0"),
                raw.replace("\"menuScale\":100","\"menuScale\":100,\"menuScale\":100"),
                raw.replace("\"menuScale\":100,",""),
                raw.replace("\"menuScale\":100","\"menuScale\":100,\"privateUrl\":\"secret\""),
                raw.replace("\"videoDecoders\":4","\"videoDecoders\":0"),
                raw.replace("\"textureHeight\":720","\"textureHeight\":2161"),
                raw+"{}", " ".repeat(SettingsBackupStore.MAX_BYTES+1), "{bad"}){
            Files.writeString(path,bad);
            assertEquals(SettingsBackupStore.State.INVALID,store.read(SettingsBackupStore.Slot.BACKUP).state(),bad.substring(0,Math.min(bad.length(),100)));
            assertEquals(bad,Files.readString(path)); // reading never rewrites invalid data
        }
        assertThrows(IllegalArgumentException.class,()->new ClientSettingsSnapshot(100,33,8,32,8,1280,720));
        assertThrows(IllegalArgumentException.class,()->new ClientSettingsSnapshot(100,4,65,32,8,1280,720));
        assertThrows(IllegalArgumentException.class,()->new ClientSettingsSnapshot(100,4,8,129,8,1280,720));
        assertThrows(IllegalArgumentException.class,()->new ClientSettingsSnapshot(100,4,8,32,33,1280,720));
    }
    @Test void rejectsSymlinkAndNeverOverwritesLinkedTarget(@TempDir Path directory)throws Exception{
        var folder=Files.createDirectory(directory.resolve("safe"));
        var outside=Files.writeString(directory.resolve("external"),"keep");
        var target=folder.resolve("backup.json");
        try{Files.createSymbolicLink(target,outside);}catch(UnsupportedOperationException|IOException ex){org.junit.jupiter.api.Assumptions.abort("Symlinks unavailable");}
        var store=new SettingsBackupStore(folder);
        assertEquals(SettingsBackupStore.State.INVALID,store.read(SettingsBackupStore.Slot.BACKUP).state());
        assertThrows(IOException.class,()->store.write(SettingsBackupStore.Slot.BACKUP,FIRST));
        assertEquals("keep",Files.readString(outside));
        assertTrue(Files.isSymbolicLink(target));
    }
    private static final class Port implements SettingsBackupController.Port {
        ClientSettingsSnapshot current;
        final Path ui,limits;
        int failLimits,failUi;
        boolean unavailable;
        Port(Path directory,ClientSettingsSnapshot initial)throws IOException{
            current=initial;ui=directory.resolve("ui.txt");limits=directory.resolve("limits.txt");
            persistUi();persistLimits();
        }
        public ClientSettingsSnapshot current(){if(unavailable)throw new IllegalStateException();return current;}
        public void stage(ClientSettingsSnapshot next){current=next;}
        public void persistUi()throws IOException{if(failUi>0){failUi--;throw new IOException("test");}Files.writeString(ui,Integer.toString(current.menuScale()));}
        public void persistLimits()throws IOException{if(failLimits>0){failLimits--;throw new IOException("test");}Files.writeString(limits,current.videoDecoders()+":"+current.audioDecoders()+":"+current.outputs()+":"+current.browserSurfaces()+":"+current.textureWidth()+":"+current.textureHeight());}
    }
    @Test void backupRestoreUndoAndCancelRequireCurrentExplicitPreview(@TempDir Path directory)throws Exception{
        var store=new SettingsBackupStore(directory.resolve("safe"));var port=new Port(directory,FIRST);
        var controller=new SettingsBackupController(store,port);
        assertEquals(SettingsBackupController.Result.MISSING,controller.prepare(SettingsBackupController.Action.RESTORE));
        assertEquals(SettingsBackupController.Result.PREVIEW,controller.prepare(SettingsBackupController.Action.BACKUP));
        var ticket=controller.preview();assertFalse(ticket.overwrite());assertEquals(FIRST,ticket.current());assertEquals(FIRST,ticket.target());
        assertEquals(SettingsBackupStore.State.MISSING,store.read(SettingsBackupStore.Slot.BACKUP).state());
        controller.cancel();assertEquals(SettingsBackupController.Result.STALE,controller.confirm(ticket));
        assertEquals(SettingsBackupController.Result.PREVIEW,controller.prepare(SettingsBackupController.Action.BACKUP));
        assertEquals(SettingsBackupController.Result.BACKED_UP,controller.confirm(controller.preview()));
        port.stage(SECOND);port.persistUi();port.persistLimits();
        assertEquals(SettingsBackupController.Result.PREVIEW,controller.prepare(SettingsBackupController.Action.RESTORE));
        ticket=controller.preview();assertEquals(SECOND,ticket.current());assertEquals(FIRST,ticket.target());
        assertEquals(SECOND,port.current);assertEquals(SettingsBackupStore.State.MISSING,store.read(SettingsBackupStore.Slot.PREVIOUS).state());
        assertEquals(SettingsBackupController.Result.RESTORED,controller.confirm(ticket));
        assertEquals(FIRST,port.current);assertEquals(SECOND,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
        assertEquals(SettingsBackupController.Result.STALE,controller.confirm(ticket));
        assertEquals(SettingsBackupController.Result.PREVIEW,controller.prepare(SettingsBackupController.Action.UNDO));
        assertEquals(SettingsBackupController.Result.RESTORED,controller.confirm(controller.preview()));
        assertEquals(SECOND,port.current);assertEquals(FIRST,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
        assertEquals(FIRST,store.read(SettingsBackupStore.Slot.BACKUP).settings());
        assertEquals(SettingsBackupController.Result.PREVIEW,controller.prepare(SettingsBackupController.Action.BACKUP));
        assertTrue(controller.preview().overwrite());
        assertEquals(SettingsBackupController.Result.BACKED_UP,controller.confirm(controller.preview()));
        assertEquals(SECOND,store.read(SettingsBackupStore.Slot.BACKUP).settings());
    }
    @Test void invalidUnavailableAndStaleSourceOrConfigDoNotApply(@TempDir Path directory)throws Exception{
        var store=new SettingsBackupStore(directory.resolve("safe"));var port=new Port(directory,SECOND);
        var c=new SettingsBackupController(store,port);
        store.write(SettingsBackupStore.Slot.BACKUP,FIRST);
        assertEquals(SettingsBackupController.Result.PREVIEW,c.prepare(SettingsBackupController.Action.RESTORE));
        store.write(SettingsBackupStore.Slot.BACKUP,SECOND);
        assertEquals(SettingsBackupController.Result.STALE,c.confirm(c.preview()));assertEquals(SECOND,port.current);
        store.write(SettingsBackupStore.Slot.BACKUP,FIRST);
        c.prepare(SettingsBackupController.Action.RESTORE);port.stage(FIRST);
        assertEquals(SettingsBackupController.Result.STALE,c.confirm(c.preview()));
        var invalid=directory.resolve("safe/backup.json");Files.writeString(invalid,"invalid");
        assertEquals(SettingsBackupController.Result.INVALID,c.prepare(SettingsBackupController.Action.RESTORE));
        assertEquals(SettingsBackupController.Result.INVALID,c.prepare(SettingsBackupController.Action.BACKUP));
        assertEquals("invalid",Files.readString(invalid));
        port.unavailable=true;
        assertEquals(SettingsBackupController.Result.UNAVAILABLE,c.prepare(SettingsBackupController.Action.UNDO));
        assertEquals(SettingsBackupStore.State.MISSING,store.read(SettingsBackupStore.Slot.PREVIOUS).state());
    }
    @Test void rollbackRestoresBothFilesAndUndoRemainsAvailable(@TempDir Path directory)throws Exception{
        var store=new SettingsBackupStore(directory.resolve("safe"));var port=new Port(directory,SECOND);
        store.write(SettingsBackupStore.Slot.BACKUP,FIRST);
        var c=new SettingsBackupController(store,port);
        String ui=Files.readString(port.ui),limits=Files.readString(port.limits);
        port.failLimits=1;
        c.prepare(SettingsBackupController.Action.RESTORE);
        assertEquals(SettingsBackupController.Result.ROLLED_BACK,c.confirm(c.preview()));
        assertEquals(SECOND,port.current);assertEquals(ui,Files.readString(port.ui));assertEquals(limits,Files.readString(port.limits));
        assertEquals(SECOND,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
        port.failLimits=2;
        c.prepare(SettingsBackupController.Action.RESTORE);
        assertEquals(SettingsBackupController.Result.RECOVERY_REQUIRED,c.confirm(c.preview()));
        assertEquals(SECOND,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
    }
    @Test void failedUndoWithFullRollbackKeepsItsOriginalTarget(@TempDir Path directory)throws Exception{
        var store=new SettingsBackupStore(directory.resolve("safe"));var port=new Port(directory,SECOND);
        store.write(SettingsBackupStore.Slot.PREVIOUS,FIRST);
        var c=new SettingsBackupController(store,port);
        port.failLimits=1;
        c.prepare(SettingsBackupController.Action.UNDO);
        assertEquals(SettingsBackupController.Result.ROLLED_BACK,c.confirm(c.preview()));
        assertEquals(SECOND,port.current);
        assertEquals(FIRST,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
        c.prepare(SettingsBackupController.Action.UNDO);
        assertEquals(SettingsBackupController.Result.RESTORED,c.confirm(c.preview()));
        assertEquals(FIRST,port.current);
        assertEquals(SECOND,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
    }
    @Test void cannotApplyIfPreviousSnapshotCannotBeWrittenAndNoChangeDoesNotOverwriteUndo(@TempDir Path directory)throws Exception{
        var folder=directory.resolve("safe");var store=new SettingsBackupStore(folder);var port=new Port(directory,SECOND);
        store.write(SettingsBackupStore.Slot.BACKUP,FIRST);
        Files.createDirectory(folder.resolve("previous.json"));
        var c=new SettingsBackupController(store,port);
        c.prepare(SettingsBackupController.Action.RESTORE);
        assertEquals(SettingsBackupController.Result.IO_ERROR,c.confirm(c.preview()));assertEquals(SECOND,port.current);
        Files.delete(folder.resolve("previous.json"));store.write(SettingsBackupStore.Slot.PREVIOUS,FIRST);
        store.write(SettingsBackupStore.Slot.BACKUP,SECOND);c.prepare(SettingsBackupController.Action.RESTORE);
        assertEquals(SettingsBackupController.Result.NO_CHANGE,c.confirm(c.preview()));assertEquals(FIRST,store.read(SettingsBackupStore.Slot.PREVIOUS).settings());
    }
}
