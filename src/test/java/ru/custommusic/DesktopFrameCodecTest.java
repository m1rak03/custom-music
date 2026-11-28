package ru.custommusic;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.util.Random;

/** Header constraints also protect consumers from accidentally decoding oversized images. */
class DesktopFrameCodecTest {
    @Test void simultaneousStreamsKeepFullResolutionAndIdenticalQuality() throws Exception {
        int w=1920,h=1080;int[] pixels=new int[w*h];
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)pixels[y*w+x]=((x*255/w)<<16)|((y*255/h)<<8)|((x+y)&255);
        try(var a=new DesktopFrameCodec.Encoder(w,h);var b=new DesktopFrameCodec.Encoder(w,h);var c=new DesktopFrameCodec.Encoder(w,h)){
            byte[] reference=a.encode(pixels,.82f);
            assertArrayEquals(reference,b.encode(pixels,.82f));assertArrayEquals(reference,c.encode(pixels,.82f));
            var frame=DesktopFrameCodec.decodeFrame(reference);assertEquals(w,frame.width());assertEquals(h,frame.height());
            assertEquals(0xff&pixels[w*h/2],frame.rgb()[w*h/2]&255,18);
        }
    }
    @Test void capturesRealPixelsWithinBudget() throws Exception {
        int[] pixels = new int[DesktopFrameCodec.WIDTH * DesktopFrameCodec.HEIGHT];
        for (int y=0; y<DesktopFrameCodec.HEIGHT; y++)
            for (int x=0; x<DesktopFrameCodec.WIDTH; x++)
                pixels[y*DesktopFrameCodec.WIDTH+x] = (x*255/DesktopFrameCodec.WIDTH)<<16 | (y*255/DesktopFrameCodec.HEIGHT)<<8 | 42;
        byte[] jpeg=DesktopFrameCodec.encode(pixels,DesktopFrameCodec.WIDTH,DesktopFrameCodec.HEIGHT);
        assertTrue(jpeg.length>0 && jpeg.length<=DesktopFrameCodec.MAX_FRAME_BYTES);
        int[] reconstructed=DesktopFrameCodec.decode(jpeg);
        assertEquals(pixels.length,reconstructed.length);
        assertEquals(42,reconstructed[0]&0xff,14);
    }
    @Test void rejectsBadDimensionsTruncatedFramesAndUntrustedFormats() throws Exception {
        assertThrows(IllegalArgumentException.class,()->DesktopFrameCodec.encode(new int[4],2,2));
        assertThrows(IllegalArgumentException.class,()->DesktopFrameCodec.encode(new int[3],DesktopFrameCodec.WIDTH,DesktopFrameCodec.HEIGHT));
        assertThrows(IOException.class,()->DesktopFrameCodec.decode(new byte[DesktopFrameCodec.MAX_FRAME_BYTES+1]));
        assertThrows(IOException.class,()->DesktopFrameCodec.decode(new byte[]{0,1,2,3}));
        var bigImage=new java.awt.image.BufferedImage(2048,2048,java.awt.image.BufferedImage.TYPE_INT_RGB);
        var stream=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(bigImage,"jpeg",stream);
        assertThrows(IllegalArgumentException.class,()->DesktopFrameCodec.decode(stream.toByteArray()));
        stream.reset();
        javax.imageio.ImageIO.write(bigImage,"png",stream);
        assertThrows(IOException.class,()->DesktopFrameCodec.decode(stream.toByteArray()));
    }
    @Test void stressCreatesBoundedFrames() throws Exception {
        var random=new Random(42);
        int[] pixels=new int[DesktopFrameCodec.WIDTH*DesktopFrameCodec.HEIGHT];
        for(int iteration=0;iteration<60;iteration++){
            for(int i=0;i<pixels.length;i++)pixels[i]=random.nextInt();
            var encoded=DesktopFrameCodec.encode(pixels,DesktopFrameCodec.WIDTH,DesktopFrameCodec.HEIGHT);
            assertTrue(encoded.length<=DesktopFrameCodec.MAX_FRAME_BYTES);
            assertEquals(pixels.length,DesktopFrameCodec.decode(encoded).length);
        }
    }
}
