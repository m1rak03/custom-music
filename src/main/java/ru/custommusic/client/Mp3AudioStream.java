package ru.custommusic.client;

import javazoom.jl.decoder.*;
import net.minecraft.client.sounds.AudioStream;
import ru.custommusic.Mp3;
import javax.sound.sampled.AudioFormat;
import java.io.*;
import java.nio.*;
import java.nio.file.Path;
import java.util.function.IntSupplier;
import java.util.function.BooleanSupplier;

/** MP3 -> filtered mono PCM for a real positional OpenAL source. */
public final class Mp3AudioStream implements AudioStream {
    private final InputStream input;
    private final Bitstream stream;
    private final Decoder decoder = new Decoder();
    private final IntSupplier bass;
    private final BooleanSupplier cancelled;
    private final AudioFormat format;
    private final BassFilter filter;private final BassFilter rightFilter;
    private short[] pending = new short[0];
    private int cursor;
    private boolean eof, closed;

    public Mp3AudioStream(Path path, long seekMs, IntSupplier bass, BooleanSupplier cancelled) throws IOException {
        this(Mp3.open(path),seekMs,bass,cancelled,false);
    }
    public Mp3AudioStream(InputStream input, IntSupplier bass, BooleanSupplier cancelled) throws IOException {
        this(Mp3.withoutId3(input),0,bass,cancelled,false);
    }
    public Mp3AudioStream(Path path,long seekMs,IntSupplier bass,BooleanSupplier cancelled,boolean stereo)throws IOException{this(Mp3.open(path),seekMs,bass,cancelled,stereo);}
    private Mp3AudioStream(InputStream input,long seekMs,IntSupplier bass,BooleanSupplier cancelled,boolean stereo) throws IOException {
        this.bass = bass; this.cancelled = cancelled;
        this.input = input; stream = new Bitstream(input);
        try {
            Header header = stream.readFrame();
            if (header == null) throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m113"));
            format = new AudioFormat(header.frequency(), 16, stereo&&header.mode()!=Header.SINGLE_CHANNEL?2:1, true, false);
            filter = new BassFilter(header.frequency());rightFilter = new BassFilter(header.frequency());
            double elapsed = 0;
            do {
                if (cancelled.getAsBoolean()) throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m114"));
                SampleBuffer samples = (SampleBuffer)decoder.decodeFrame(header, stream);
                elapsed += header.ms_per_frame();
                stream.closeFrame();
                if (elapsed >= seekMs) { convert(samples); break; }
            } while ((header = stream.readFrame()) != null);
            if (header == null) eof = true;
        } catch (Exception ex) {
            try { stream.close(); } catch (Exception ignored) {}
            input.close();
            throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m115"), ex);
        }
    }
    static double mono(short[] samples,int offset,int channels){
        double sum=0;for(int ch=0;ch<channels;ch++)sum+=samples[offset+ch];return sum/channels;
    }
    private void convert(SampleBuffer samples) {
        int channels = samples.getChannelCount(), count = samples.getBufferLength() / channels;
        int outputs=format.getChannels();pending = new short[count*outputs]; cursor = 0;
        short[] source = samples.getBuffer();
        int gain=bass.getAsInt();filter.setGain(gain);rightFilter.setGain(gain);
        for (int i = 0; i < count; i++) {
            if(outputs==1)pending[i] = BassFilter.pcm(filter.process(mono(source,i*channels,channels)));else{pending[2*i]=BassFilter.pcm(filter.process(source[i*channels]));pending[2*i+1]=BassFilter.pcm(rightFilter.process(source[i*channels+Math.min(1,channels-1)]));}
        }
    }
    @Override public AudioFormat getFormat() { return format; }
    @Override public synchronized ByteBuffer read(int requested) throws IOException {
        if (closed || cancelled.getAsBoolean()) return null;
        // Minecraft normally requests one second. Never allocate an entire track.
        // Four Minecraft buffers stay below ~0.4 s at 44.1 kHz, so EQ reacts promptly.
        int frameBytes=format.getFrameSize();int size = Math.min(Math.max(requested/frameBytes*frameBytes, frameBytes), 8192);
        ByteBuffer result = ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
        try {
            while (result.remaining() >= 2 && !cancelled.getAsBoolean()) {
                if (cursor < pending.length) { result.putShort(pending[cursor++]); continue; }
                if (eof) break;
                Header header = stream.readFrame();
                if (header == null) { eof = true; break; }
                convert((SampleBuffer)decoder.decodeFrame(header, stream));
                stream.closeFrame();
            }
        } catch (Exception ex) { throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m116"), ex); }
        return result.position() == 0 ? null : result.flip();
    }
    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        try { stream.close(); } catch (BitstreamException ex) { throw new IOException(ex); }
        finally { input.close(); }
    }
}
