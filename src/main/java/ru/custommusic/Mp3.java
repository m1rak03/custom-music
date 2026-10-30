package ru.custommusic;

import javazoom.jl.decoder.*;
import java.io.*;
import java.nio.file.*;

/** Frame-by-frame scan: constant memory, including variable bitrate files. */
public final class Mp3 {
    public static InputStream open(Path path) throws IOException {
        return withoutId3(Files.newInputStream(path));
    }
    public static InputStream withoutId3(InputStream source) throws IOException {
        PushbackInputStream in = new PushbackInputStream(new BufferedInputStream(source), 10);
        try {
            byte[] header = in.readNBytes(10);
            if (header.length == 10 && header[0] == 'I' && header[1] == 'D' && header[2] == '3') {
                long length = 0;
                for (int i = 6; i < 10; i++) {
                    if ((header[i] & 128) != 0) throw new IOException(ru.custommusic.Texts.mark("legacy.custommusic.m000"));
                    length = (length << 7) | header[i];
                }
                in.skipNBytes(length);
                if (header[3] == 4 && (header[5] & 16) != 0) in.skipNBytes(10);
            } else in.unread(header);
            return in;
        } catch (IOException ex) { in.close(); throw ex; }
    }
    public static long duration(Path path) throws Exception {
        double ms = 0;
        long frames = 0;
        try (InputStream in = open(path)) {
            Bitstream stream = new Bitstream(in);
            Header header;
            Decoder decoder = new Decoder();
            while ((header = stream.readFrame()) != null) {
                if (header.layer() != 3) throw new IOException(ru.custommusic.Texts.mark("legacy.custommusic.m001"));
                // Decode the first frames too, to reject files that merely resemble an MP3 header.
                if (frames < 4) decoder.decodeFrame(header, stream);
                ms += header.ms_per_frame(); frames++; stream.closeFrame();
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
            }
            stream.close();
        }
        if (frames < 2 || ms < 1) throw new IOException(ru.custommusic.Texts.mark("legacy.custommusic.m002"));
        return (long) ms;
    }
}
