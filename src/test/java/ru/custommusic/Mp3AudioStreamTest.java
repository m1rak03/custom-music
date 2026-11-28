package ru.custommusic;

import ru.custommusic.client.Mp3AudioStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.*;
import java.nio.file.*;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class Mp3AudioStreamTest {
    @TempDir Path directory;
    private Path silence() throws IOException {
        Path file = directory.resolve("stream.mp3");
        try (OutputStream out = Files.newOutputStream(file)) {
            byte[] frame = new byte[417];
            frame[0] = (byte)0xff; frame[1] = (byte)0xfb; frame[2] = (byte)0x90;
            for (int i = 0; i < 100; i++) out.write(frame);
        }
        return file;
    }
    @Test void personalStereoPreservesTwoChannelsAndBoundedBuffers() throws Exception {try(var stream=new Mp3AudioStream(silence(),0,()->0,()->false,true)){assertEquals(2,stream.getFormat().getChannels());int bytes=0;ByteBuffer pcm;while((pcm=stream.read(88200))!=null){assertTrue(pcm.remaining()<=8192);bytes+=pcm.remaining();}assertEquals(100*1152*4,bytes);}}
    @Test void producesBoundedMonoPcmUntilEnd() throws Exception {
        try (Mp3AudioStream stream = new Mp3AudioStream(silence(), 0, () -> 0, () -> false)) {
            assertEquals(1, stream.getFormat().getChannels());
            assertEquals(44100, stream.getFormat().getSampleRate());
            int bytes = 0; ByteBuffer pcm;
            while ((pcm = stream.read(88200)) != null) {
                assertTrue(pcm.isDirect()); assertTrue(pcm.remaining() <= 8192);
                bytes += pcm.remaining();
            }
            assertEquals(100 * 1152 * 2, bytes);
        }
    }
    @Test void twoIndependentDecodersAndSeekDoNotInterfere() throws Exception {
        Path path = silence();
        try (Mp3AudioStream first = new Mp3AudioStream(path, 0, () -> 0, () -> false);
             Mp3AudioStream second = new Mp3AudioStream(path, 1000, () -> 12, () -> false)) {
            int firstBytes = 0, secondBytes = 0;
            ByteBuffer a, b;
            while ((a = first.read(4096)) != null) firstBytes += a.remaining();
            while ((b = second.read(4096)) != null) secondBytes += b.remaining();
            assertTrue(secondBytes > 0 && secondBytes < firstBytes);
        }
    }
    @Test void closingIsIdempotentAndStopsReads() throws Exception {
        Mp3AudioStream stream = new Mp3AudioStream(silence(), 0, () -> 0, () -> false);
        stream.close(); stream.close(); assertNull(stream.read(1024));
    }
    @Test void cancelledSeekReleasesFile() throws Exception {
        Path file = silence();
        assertThrows(IOException.class, () -> new Mp3AudioStream(file, 500, () -> 0, () -> true));
        Files.delete(file);
    }
}
