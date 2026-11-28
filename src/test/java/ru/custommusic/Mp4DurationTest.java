package ru.custommusic;
import ru.custommusic.media.Mp4Duration;
import org.junit.jupiter.api.Test;import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.*;import java.nio.file.*;
class Mp4DurationTest {
 @TempDir Path temp;
 @Test void moovAtEndAndVersionZeroProbeWithoutDecoder()throws Exception{var b=ByteBuffer.allocate(4096+36).order(ByteOrder.BIG_ENDIAN);b.putInt(4096).putInt(0x6d646174);b.position(4096);b.putInt(36).putInt(0x6d6f6f76).putInt(28).putInt(0x6d766864).putInt(0).putInt(0).putInt(0).putInt(1000).putInt(7_200_000);Path p=temp.resolve("movie.mp4");Files.write(p,b.array());assertEquals(7_200_000,Mp4Duration.read(p));}
 @Test void versionOneHandlesLongDurationsAndMalformedAtoms()throws Exception{var b=ByteBuffer.allocate(48).order(ByteOrder.BIG_ENDIAN);b.putInt(48).putInt(0x6d6f6f76).putInt(40).putInt(0x6d766864).putInt(0x01000000).putLong(0).putLong(0).putInt(1000).putLong(4_500_000_000L);Path p=temp.resolve("long.mp4");Files.write(p,b.array());assertEquals(4_500_000_000L,Mp4Duration.read(p));Files.write(p,new byte[]{0,0,0,1});assertEquals(0,Mp4Duration.read(p));}
}
