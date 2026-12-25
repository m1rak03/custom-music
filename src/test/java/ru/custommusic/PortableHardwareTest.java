package ru.custommusic;
import java.util.UUID;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.client.*;
import static org.junit.jupiter.api.Assertions.*;

class PortableHardwareTest {
    @TempDir Path temp;
    @Test void retiredStationPeerDataIsAnOpaqueIdentity(){
        UUID id=UUID.randomUUID();var old=new StationBinding(id,8);
        assertEquals(id,old.id());assertEquals(8,old.position());assertThrows(NullPointerException.class,()->new StationBinding(null,8));
    }
    @Test void localNoteAndTextDriveAreBoundedAndIsolated()throws Exception{
        var a=new PortableNoteStore(temp.resolve("a"));var b=new PortableNoteStore(temp.resolve("b"));
        a.save("private");assertEquals("private",a.read());assertEquals("",b.read());assertThrows(IllegalArgumentException.class,()->a.save("x".repeat(513)));assertEquals("private",a.read());
        var files=new VirtualDrive(temp.resolve("files"));files.mkdir("","notes");files.createText("notes","a.txt","private");
        assertEquals("private",files.readText("notes","a.txt"));assertThrows(java.io.IOException.class,()->files.createText("notes","a.txt","changed"));assertThrows(java.io.IOException.class,()->files.createText("","../bad.txt","wrong"));
        assertEquals("private",files.readText("notes","a.txt"));assertEquals("private",new PortableNoteStore(temp.resolve("a")).read());
    }
}
