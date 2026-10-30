package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;
class LiveInputDecoderTest {
    private static class GeneratedStream extends InputStream {
        long read;boolean closed;
        public int read(){int i=(int)(read++%417);return i==0?255:i==1?251:i==2?144:0;}
        public int read(byte[] b,int off,int len){for(int i=0;i<len;i++)b[off+i]=(byte)read();return len;}
        public void close(){closed=true;}
    }
    @Test void infiniteInputProducesBoundedPcmWithoutReadingWholeBroadcast()throws Exception{
        GeneratedStream input=new GeneratedStream();try(Mp3AudioStream stream=new Mp3AudioStream(input,()->0,()->false)){
            var pcm=stream.read(8192);assertNotNull(pcm);assertEquals(8192,pcm.remaining());assertTrue(input.read<65536,"An infinite stream must not be consumed up front");assertEquals(1,stream.getFormat().getChannels());
        }assertTrue(input.closed);
    }
}
