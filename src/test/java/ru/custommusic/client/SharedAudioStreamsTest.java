package ru.custommusic.client;
import net.minecraft.client.sounds.AudioStream;
import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SharedAudioStreamsTest {
    private static final class Pcm implements AudioStream {
        int reads,closes;final int blocks;
        Pcm(int blocks){this.blocks=blocks;}
        public AudioFormat getFormat(){return new AudioFormat(44100,16,1,true,false);}
        public ByteBuffer read(int size){if(reads>=blocks)return null;ByteBuffer b=ByteBuffer.allocateDirect(8192).order(ByteOrder.LITTLE_ENDIAN);for(int i=0;i<4096;i++)b.putShort((short)reads);reads++;return b.flip();}
        public void close(){closes++;}
    }
    private short first(ByteBuffer bytes){return bytes.order(ByteOrder.LITTLE_ENDIAN).getShort();}
    @Test void multipleOutputsShareOneDecoderAndReceiveIdenticalPcm()throws Exception{
        var pool=new SharedAudioStreams<String>();var opens=new AtomicInteger();var pcm=new Pcm(10);
        AudioStream a=pool.acquire("source",0,(b,c)->{opens.incrementAndGet();return pcm;});AudioStream b=pool.acquire("source",0,(gain,cancel)->{fail("Second decoder created");return null;});
        for(int i=0;i<10;i++){assertEquals(i,first(a.read(8192)));assertEquals(i,first(b.read(8192)));}
        assertNull(a.read(8192));assertNull(b.read(8192));assertEquals(10,pcm.reads);assertEquals(1,opens.get());a.close();assertEquals(0,pcm.closes);b.close();b.close();assertEquals(1,pcm.closes);assertEquals(0,pool.size());
    }
    @Test void stalledOutputCatchesUpInsteadOfKeepingEntireTrack()throws Exception{
        var pool=new SharedAudioStreams<String>();var pcm=new Pcm(1000);var fast=pool.acquire("s",0,(b,c)->pcm);var slow=pool.acquire("s",0,(b,c)->{fail();return null;});
        for(int i=0;i<300;i++)fast.read(8192);
        assertTrue(first(slow.read(8192))>=278,"Slow output resumes from bounded recent PCM history");assertEquals(300,pcm.reads);pool.clear();assertEquals(1,pcm.closes);assertNull(fast.read(8192));fast.close();slow.close();assertEquals(1,pcm.closes);
    }
    @Test void sourceSessionsAreIndependentAndGainIsShared()throws Exception{
        var pool=new SharedAudioStreams<String>();AtomicReference<java.util.function.IntSupplier> bass=new AtomicReference<>();var a=pool.acquire("one",0,(gain,cancel)->{bass.set(gain);return new Pcm(2);});var b=pool.acquire("two",0,(gain,cancel)->new Pcm(2));assertEquals(2,pool.size());pool.bass("one",12);assertEquals(12,bass.get().getAsInt());a.close();assertNotNull(b.read(8192));b.close();
    }
    @Test void concurrentAcquireOpensExactlyOnce()throws Exception{
        var pool=new SharedAudioStreams<String>();var opens=new AtomicInteger();var pcm=new Pcm(2);ExecutorService workers=Executors.newFixedThreadPool(4);try{var jobs=new java.util.ArrayList<Future<AudioStream>>();for(int i=0;i<4;i++)jobs.add(workers.submit(()->pool.acquire("s",0,(b,c)->{opens.incrementAndGet();return pcm;})));for(var job:jobs)assertNotNull(job.get(5,TimeUnit.SECONDS));assertEquals(1,opens.get());for(var job:jobs)job.get().close();assertEquals(1,pcm.closes);}finally{workers.shutdownNow();pool.clear();}
    }
    @Test void failuresDoNotLeakSessions()throws Exception{
        var pool=new SharedAudioStreams<String>();assertThrows(IOException.class,()->pool.acquire("s",0,(b,c)->{throw new IOException("broken");}));assertEquals(0,pool.size());try(var stream=pool.acquire("s",0,(b,c)->new Pcm(1))){assertNotNull(stream.read(8192));}assertEquals(0,pool.size());
    }
    @Test void stereoDownmixAveragesChannelsWithoutOverflow(){
        assertEquals(32767,Mp3AudioStream.mono(new short[]{32767,32767},0,2));assertEquals(0,Mp3AudioStream.mono(new short[]{30000,-30000},0,2));assertEquals(6000,Mp3AudioStream.mono(new short[]{10000,2000},0,2));assertEquals(-12000,Mp3AudioStream.mono(new short[]{-12000},0,1));
    }
    @Test void tenSpeakersReadIdenticalTrackFramesFromOneDecoder()throws Exception{
        var pool=new SharedAudioStreams<String>();var pcm=new Pcm(100);var readers=new java.util.ArrayList<AudioStream>();
        for(int n=0;n<10;n++)readers.add(pool.acquire("network",0,(b,c)->{assertEquals(0,readers.size(),"Only the first speaker opens decoder");return pcm;}));
        for(int frame=0;frame<100;frame++)for(var reader:readers)assertEquals(frame,first(reader.read(8192)));
        assertEquals(100,pcm.reads);for(var reader:readers)reader.close();assertEquals(1,pcm.closes);assertEquals(0,pool.size());
    }}
