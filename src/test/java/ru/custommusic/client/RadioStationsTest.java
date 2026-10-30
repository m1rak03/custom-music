package ru.custommusic.client;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.net.*;
import static org.junit.jupiter.api.Assertions.*;

class RadioStationsTest {
    @Test void parsesOnlyUsablePublicMp3StationRecords() {
        var result=RadioStations.parse(JsonParser.parseString("["
            +"{\"name\":\"FM One\",\"stationuuid\":\"a\",\"codec\":\"MP3\",\"url_resolved\":\"https://radio.example/live\",\"lastcheckok\":1,\"hls\":0},"
            +"{\"name\":\"Duplicate\",\"codec\":\"MP3\",\"url\":\"https://radio.example/live\"},"
            +"{\"name\":\"AAC\",\"codec\":\"AAC\",\"url\":\"https://radio.example/aac\"},"
            +"{\"name\":\"HLS\",\"codec\":\"MP3\",\"hls\":1,\"url\":\"https://radio.example/hls\"},"
            +"{\"name\":\"Broken\",\"codec\":\"MP3\",\"lastcheckok\":0,\"url\":\"https://radio.example/broken\"},"
            +"{\"name\":\"Local file\",\"codec\":\"MP3\",\"url\":\"file:///test.mp3\"}"
            +"]"));
        assertEquals(1,result.size());assertEquals("FM One",result.getFirst().name());assertEquals("https://radio.example/live",result.getFirst().url());
    }
    @Test void dialMapsAllStationsAndClampsValues() {
        assertEquals(875,RadioStations.frequency(0,24));assertEquals(1080,RadioStations.frequency(23,24));
        for(int i=0;i<24;i++)assertEquals(i,RadioStations.index(RadioStations.frequency(i,24),24));
        assertEquals(0,RadioStations.index(0,24));assertEquals(23,RadioStations.index(9999,24));assertEquals(0,RadioStations.index(950,0));
    }
    @Test void searchEncodesQueryAndSupportsGenre() {
        String query=RadioStations.uri("https://catalog.example","#rock & roll",true).toString();
        assertTrue(query.contains("tag=rock+%26+roll"));assertTrue(query.contains("countrycode=RU"));assertTrue(query.contains("codec=MP3"));
        assertFalse(RadioStations.uri("https://catalog.example","BBC",false).toString().contains("countrycode"));
    }
    @Test void basicStreamUrlRejectsCredentialsAndUnsupportedSchemes() {
        assertTrue(LiveRadioStream.basicUrl("https://radio.example/live"));
        assertFalse(LiveRadioStream.basicUrl("https://secret:password@radio.example/live"));assertFalse(LiveRadioStream.basicUrl("file:///song"));
    }
    @Test void sharedRadioRejectsPrivateAndLoopbackAddresses() throws Exception {
        for(String ip:new String[]{"127.0.0.1","0.0.0.0","10.2.3.4","192.168.1.1","172.16.0.1","169.254.169.254","100.64.0.1","224.0.0.1","::1","fc00::1","fe80::1"})
            assertFalse(LiveRadioStream.publicAddress(InetAddress.getByName(ip)),ip);
        assertTrue(LiveRadioStream.publicAddress(InetAddress.getByName("1.1.1.1")));
        assertTrue(LiveRadioStream.publicAddress(InetAddress.getByName("2606:4700:4700::1111")));
    }
}
