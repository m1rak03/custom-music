package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SpeakerMixTest {
    @Test void nearAndDistantListenersMixIndependently() {
        float near=SpeakerMix.gain(1,16,100);
        float far=SpeakerMix.gain(15,16,100);
        assertTrue(near>0.99 && far>0 && far<near);
        assertEquals(0,SpeakerMix.gain(16,16,100));
        assertEquals(near/2,SpeakerMix.gain(1,16,50),0.0001);
        assertEquals(1,SpeakerMix.scale(near+SpeakerMix.gain(24,16,100)));
        assertEquals(1,(near+far)*SpeakerMix.scale(near+far),0.0001);
        assertEquals(1,10*near*SpeakerMix.scale(10*near),0.0001);
        assertEquals(1,SpeakerMix.scale(far));
    }

    @Test void lateListenersStartFromTheSameRecentPcm() throws Exception {
        var pcm=new VideoPcm();
        byte[] chunk=new byte[8192];
        java.util.Arrays.fill(chunk,(byte)24);
        pcm.appendStereo(48000,0,chunk);
        try(var a=pcm.reader();var b=pcm.reader()){
            var first=a.read(4096);
            assertEquals(0x1818,first.getShort(0));
            assertEquals(first,b.read(4096));
        }
    }
}
