package ru.custommusic.client;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/** Removes ICY metadata blocks without buffering an entire station stream. */
public final class IcyInputStream extends FilterInputStream {
    private final int interval;
    private final Consumer<String> metadata;
    private int remaining;
    public IcyInputStream(InputStream in, int interval, Consumer<String> metadata) {
        super(in);
        if (interval <= 0 || interval > 16 * 1024 * 1024) throw new IllegalArgumentException("Invalid ICY interval");
        this.interval = interval; this.remaining = interval;
        this.metadata = metadata == null ? value -> {} : metadata;
    }
    private boolean metadata() throws IOException {
        if (remaining != 0) return true;
        int length = in.read();
        if (length < 0) return false;
        int bytes = length * 16;
        if (bytes > 0) {
            byte[] block = in.readNBytes(bytes);
            if (block.length != bytes) throw new EOFException(ru.custommusic.Texts.tr("legacy.custommusic.m079"));
            String text = new String(block, StandardCharsets.UTF_8).replace("\0", "").trim();
            if (!text.isEmpty()) metadata.accept(text);
        }
        remaining = interval;
        return true;
    }
    @Override public int read() throws IOException {
        if (!metadata()) return -1;
        int next = in.read();
        if (next >= 0) remaining--;
        return next;
    }
    @Override public int read(byte[] b, int off, int len) throws IOException {
        java.util.Objects.checkFromIndexSize(off, len, b.length);
        if (len == 0) return 0;
        if (!metadata()) return -1;
        int read = in.read(b, off, Math.min(len, remaining));
        if (read > 0) remaining -= read;
        return read;
    }
    @Override public long skip(long n) throws IOException {
        long skipped = 0; byte[] buffer = new byte[(int)Math.min(8192, Math.max(n, 1))];
        while (skipped < n) {
            int read = read(buffer, 0, (int)Math.min(buffer.length, n - skipped));
            if (read < 0) break;
            skipped += read;
        }
        return skipped;
    }
    @Override public boolean markSupported() { return false; }
    @Override public synchronized void mark(int limit) {}
    @Override public synchronized void reset() throws IOException { throw new IOException("ICY stream does not support reset"); }
}
