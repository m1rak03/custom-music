package ru.custommusic.client;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.IOException;
import java.nio.file.*;

class HeadphoneProfilesTest {
    @TempDir Path dir;
    Path file(){return dir.resolve("player.json");}
    HeadphoneProfiles create(){return new HeadphoneProfiles(file());}
    @Test void saveAndReloadLastAppliedSettings() throws Exception {
        var b=create(); b.save("Тихий",22,-7,false); b.save("Кино",71,10,false);
        assertNull(b.active()); assertEquals(22,b.select("Тихий").volume());
        var after=create(); assertEquals(2,after.rows().size());
        assertEquals("Тихий",after.active().name()); assertEquals(-7,after.active().bass());
    }
    @Test void boundsAndUniqueNamesAreValidatedBeforeAnyWrite() throws Exception {
        var b=create();
        b.save("Soft",0,-12,false); b.save("Loud",100,12,false); var bytes=Files.readAllBytes(file());
        for(String bad:new String[]{"","a\nb","name\u202eXX","a".repeat(33),"A§B","  "}) assertThrows(IOException.class,()->b.save(bad,20,3,false));
        assertThrows(IOException.class,()->b.save(" soft ",1,0,false));
        for(int v:new int[]{-1,101}) assertThrows(IOException.class,()->b.save("new",v,0,false));
        for(int v:new int[]{-13,13}) assertThrows(IOException.class,()->b.save("new",0,v,false));
        assertArrayEquals(bytes,Files.readAllBytes(file()));
    }
    @Test void explicitUpdateAndDelete() throws Exception {
        var b=create(); b.save("Комната",11,2,false); b.select("Комната");
        b.save("Комната",28,-3,true); assertEquals(28,create().active().volume());
        assertThrows(IOException.class,()->b.save("not here",1,1,true));
        b.delete("Комната"); assertTrue(create().rows().isEmpty()); assertNull(create().active());
    }
    @Test void onePlayerCannotSelectOthersProfile() throws Exception {
        var a=create(); a.save("solo",74,4,false); a.select("solo");
        var b=new HeadphoneProfiles(dir.resolve("other.json")); assertNull(b.active());
        assertThrows(IOException.class,()->b.select("solo")); assertNull(b.active()); assertEquals(74,create().active().volume());
    }
    @Test void limitedCountAndSize() throws Exception {
        var b=create(); for(int n=0;n<16;n++)b.save("p"+n,n,0,false);
        assertThrows(IOException.class,()->b.save("excess",100,2,false)); assertEquals(16,create().rows().size());
        Files.writeString(file(),"x".repeat(32769)); var broken=create();
        assertFalse(broken.writable()); assertThrows(IOException.class,()->broken.save("new",1,1,false));
        assertEquals(32769,Files.size(file()));
    }
    @Test void malformedOrFutureFormatIsNotOverwritten() throws Exception {
        for(String s:new String[]{"{}","{bad","{\"schema\":2,\"active\":\"\",\"profiles\":[]}",
          "{\"schema\":1,\"active\":\"x\",\"profiles\":[]}",
          "{\"schema\":1,\"active\":\"\",\"profiles\":[{\"name\":\"X\",\"volume\":1.5,\"bass\":0}]}"}) {
            Files.writeString(file(),s); var b=create(); assertFalse(b.writable(),s);
            assertThrows(IOException.class,()->b.save("Nope",20,1,false)); assertEquals(s,Files.readString(file()));
        }
    }
    @Test void failedWriteLeavesMemoryAndPreviousSelectionUnchanged() throws Exception {
        var b=create(); b.save("One",40,1,false); Files.delete(file()); Files.createDirectory(file());
        Files.writeString(file().resolve("guard"),"preserve");
        assertThrows(IOException.class,()->b.select("One")); assertNull(b.active()); assertTrue(Files.isRegularFile(file().resolve("guard")));
    }
}
