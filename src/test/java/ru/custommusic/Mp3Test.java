package ru.custommusic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class Mp3Test {
    @TempDir Path directory;
    // Original synthetic silent MPEG1 Layer III frames, no third-party recording.
    private Path silence(boolean variable, boolean id3) throws IOException {
        Path file = directory.resolve("silence.mp3");
        try (OutputStream out = Files.newOutputStream(file)) {
            if (id3) {
                out.write(new byte[]{'I','D','3',3,0,0,0,0,8,0});
                out.write(new byte[1024]);
            }
            for (int i = 0; i < 100; i++) {
                boolean high = variable && i % 2 == 0;
                byte[] frame = new byte[high ? 626 : 417];
                frame[0] = (byte)0xff; frame[1] = (byte)0xfb; frame[2] = (byte)(high ? 0xb0 : 0x90);
                out.write(frame);
            }
        }
        return file;
    }
    @Test void scansConstantBitrate() throws Exception { assertEquals(2612, Mp3.duration(silence(false, false)), 2); }
    @Test void scansVariableBitrate() throws Exception { assertEquals(2612, Mp3.duration(silence(true, false)), 2); }
    @Test void skipsId3WithoutTreatingItAsAudio() throws Exception { assertEquals(2612, Mp3.duration(silence(false, true)), 2); }
    @Test void rejectsHtmlFromWebPages() throws IOException {
        Path file = directory.resolve("page.mp3"); Files.writeString(file, "<html>Music service</html>");
        assertThrows(Exception.class, () -> Mp3.duration(file));
    }
    @Test void rejectsEmptyFile() throws IOException {
        Path file = Files.createFile(directory.resolve("empty.mp3")); assertThrows(Exception.class, () -> Mp3.duration(file));
    }
    @Test void rejectsTruncatedId3() throws IOException {
        Path file = directory.resolve("truncated.mp3");
        Files.write(file, new byte[]{'I','D','3',3,0,0,0,0,8,0});
        assertThrows(IOException.class, () -> Mp3.duration(file));
    }
}
