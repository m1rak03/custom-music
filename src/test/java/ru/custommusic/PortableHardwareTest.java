package ru.custommusic;
import java.util.UUID;
import java.nio.file.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.client.*;
import static org.junit.jupiter.api.Assertions.*;

class PortableHardwareTest {
    @TempDir Path temp;
    @Test void exactReciprocalIdentityAndAdjacentPlacement(){
        UUID a=UUID.randomUUID(),b=UUID.randomUUID(),c=UUID.randomUUID();var ab=new StationBinding(b,8);var ba=new StationBinding(a,7);
        assertTrue(StationBinding.reciprocal(a,7,ab,b,8,ba));
        assertFalse(StationBinding.reciprocal(a,7,ab,c,8,ba));assertFalse(StationBinding.reciprocal(a,7,ab,b,8,null));assertFalse(StationBinding.reciprocal(a,7,ab,b,9,ba));
        assertTrue(StationBinding.adjacent(4,4,4,5,4,4));assertFalse(StationBinding.adjacent(4,4,4,5,5,4));
    }
    @Test void privateIdentityAndPowerPersistAcrossChanges(){
        UUID a=UUID.randomUUID(),b=UUID.randomUUID();var state=PortableLaptopState.create(a);var on=state.togglePower().cycleTheme();
        assertTrue(on.mayUse(a));assertFalse(on.mayUse(b));assertEquals(state.id(),on.id());assertEquals(state.owner(),on.owner());assertTrue(on.powered());assertEquals(1,on.theme());
        assertFalse(on.togglePower().powered());assertThrows(IllegalArgumentException.class,()->new PortableLaptopState(a,b,true,9));
    }
    @Test void localNoteAndTextDriveAreBoundedAndIsolated()throws Exception{
        var a=new PortableNoteStore(temp.resolve("a"));var b=new PortableNoteStore(temp.resolve("b"));
        a.save("private");assertEquals("private",a.read());assertEquals("",b.read());assertThrows(IllegalArgumentException.class,()->a.save("x".repeat(513)));assertEquals("private",a.read());
        var files=new VirtualDrive(temp.resolve("files"));files.mkdir("","notes");files.createText("notes","a.txt","private");
        assertEquals("private",files.readText("notes","a.txt"));assertThrows(java.io.IOException.class,()->files.createText("notes","a.txt","changed"));assertThrows(java.io.IOException.class,()->files.createText("","../bad.txt","wrong"));
        assertEquals("private",files.readText("notes","a.txt"));assertEquals("private",new PortableNoteStore(temp.resolve("a")).read());
    }
}
