package ru.custommusic.client;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import java.nio.file.*;
import java.io.IOException;
import static org.junit.jupiter.api.Assertions.*;
class LiveBroadcastProbeTest {
    @Test @EnabledIfSystemProperty(named="custommusic.radioProbeFile",matches=".+")
    void decodesRealStationWithoutDownloadingWholeBroadcast() throws Exception {
        JsonArray stations=JsonParser.parseString(Files.readString(Path.of(System.getProperty("custommusic.radioProbeFile")))).getAsJsonArray();
        Exception last=null;
        for(JsonElement station:stations) {
            String name=station.getAsJsonObject().get("name").getAsString();
            if(!(name.contains("Europa") || name.contains("ROCK") || name.contains("Relax")))continue;
            String url=station.getAsJsonObject().get("url_resolved").getAsString();
            try(LiveRadioStream stream=LiveRadioStream.open(url,()->0,()->false)) {
                assertEquals(1,stream.getFormat().getChannels());assertTrue(stream.getFormat().getSampleRate()>=8000);
                long end=System.currentTimeMillis()+8000;
                while(System.currentTimeMillis()<end) {
                    var pcm=stream.read(8192);
                    if(pcm==null)break;
                    while(pcm.remaining()>=2) if(pcm.getShort()!=0) {System.out.println("LIVE RADIO PASS: "+name+" at "+stream.getFormat());return;}
                    Thread.sleep(20);
                }
                throw new IOException("No audible PCM arrived from "+name);
            }catch(Exception ex){last=ex;}
        }
        throw new IOException("No reachable MP3 station in the test catalogue",last);
    }
}
