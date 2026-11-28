package ru.custommusic;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import java.util.Random;
import static org.junit.jupiter.api.Assertions.*;

class WirelessSignalCodecTest {
    @Test void roundTripAndRejectMalformedPackets() {
        var random=new Random(142);
        for(int i=0;i<10000;i++){
            long pos=random.nextLong();UUID tx=new UUID(random.nextLong(),random.nextLong());
            UUID headset=new UUID(random.nextLong(),random.nextLong());
            int vol=random.nextInt(101),bass=random.nextInt(25)-12;
            byte[] bytes=WirelessSignalCodec.encode(pos,tx,headset,vol,bass);
            assertEquals(WirelessSignalCodec.SIZE,bytes.length);
            var decoded=WirelessSignalCodec.decode(bytes);
            assertEquals(pos,decoded.transmitterPosition());assertEquals(tx,decoded.transmitterId());
            assertEquals(headset,decoded.headsetId());assertEquals(vol,decoded.volume());assertEquals(bass,decoded.bass());
        }
        assertThrows(IllegalArgumentException.class,()->WirelessSignalCodec.decode(new byte[10]));
        byte[] packet=WirelessSignalCodec.encode(42,UUID.randomUUID(),UUID.randomUUID(),100,0);
        packet[0]=99;
        assertThrows(IllegalArgumentException.class,()->WirelessSignalCodec.decode(packet));
        assertThrows(IllegalArgumentException.class,()->WirelessSignalCodec.encode(42,null,UUID.randomUUID(),100,0));
    }
    @Test void clippedMixSettings() {
        var route=WirelessSignalCodec.decode(WirelessSignalCodec.encode(7,UUID.randomUUID(),UUID.randomUUID(),900,-55));
        assertEquals(100,route.volume());assertEquals(-12,route.bass());
    }
}
