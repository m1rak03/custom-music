package ru.custommusic;

import java.nio.file.*;
import java.util.Arrays;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.client.Mp3AudioStream;

/** Actual MP3 frames generated for this test with FFmpeg lavfi sine (440 Hz, 0.3 s), not recorded music. */
class PortablePlayerRegressionTest {
    @TempDir Path dir;
    @Test void useOffTheShelfIsNotAnErrorWhenNoPublicationExists(){
        assertEquals(PortablePlayerPolicy.Action.PRIVATE_PANEL,PortablePlayerPolicy.action(false,false));
        assertEquals(PortablePlayerPolicy.Action.START_SHARED,PortablePlayerPolicy.action(false,true));
        assertEquals(PortablePlayerPolicy.Action.STOP_SHARED,PortablePlayerPolicy.action(true,false));
    }
    @Test void ownFileAndPositionedNetworkBytesBothYieldRealPcm()throws Exception{
        var file=dir.resolve("test.mp3");
        try(var src=getClass().getResourceAsStream("/ru/custommusic/portable-440hz.mp3")){assertNotNull(src);Files.copy(src,file);}
        int privateFrames;
        try(var local=new Mp3AudioStream(file,0,()->0,()->false,true)){privateFrames=decodedFrames(local,2);}
        var index=PortableTrackIndex.open(file,Files.size(file));int start=index.cue(0).offset();
        assertTrue(start>0,"ID3 tag is not sent to the decoder");
        var bytes=Files.readAllBytes(file);var pipe=new PortableAudioPipe(start,index.bytes());
        assertTrue(pipe.accept(start,Arrays.copyOfRange(bytes,start,index.bytes())));
        try(var shared=new Mp3AudioStream(pipe,()->0,()->false)){assertEquals(privateFrames,decodedFrames(shared,1));}
    }
    private int decodedFrames(Mp3AudioStream stream,int channels)throws Exception{
        assertEquals(channels,stream.getFormat().getChannels());int frames=0,peak=0,nonzero=0;
        for(var buf=stream.read(8192);buf!=null;buf=stream.read(8192)){
            frames+=buf.remaining()/(2*channels);while(buf.hasRemaining()){int sample=Math.abs((int)buf.getShort());peak=Math.max(peak,sample);if(sample>100)nonzero++;}
        }
        assertTrue(peak>1000&&nonzero>1000&&frames>13000&&frames<18000,"non-silent, complete diagnostic tone");
        return frames;
    }
    @Test void eachMuteSourceIndependentlyDisablesTheDecoder(){
        assertFalse(PortablePlayerPolicy.muted(1,1,1));
        assertTrue(PortablePlayerPolicy.muted(0,1,1));
        assertTrue(PortablePlayerPolicy.muted(1,0,1));
        assertTrue(PortablePlayerPolicy.muted(1,1,0));
        assertTrue(PortablePlayerPolicy.muted(1,1,Float.NaN));
    }
}
