package ru.custommusic;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class SpeakerAssetsTest {
    private JsonObject json(String path)throws Exception{try(var in=getClass().getResourceAsStream(path)){assertNotNull(in,path);return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();}}
    @Test void modelUsesExistingPixelTexturesAndRotatesInFourDirections()throws Exception{
        var model=json("/assets/custommusic/models/block/small_speaker.json");assertEquals("minecraft:block/block",model.get("parent").getAsString());assertEquals(6,model.getAsJsonArray("elements").get(0).getAsJsonObject().getAsJsonObject("faces").size());
        for(var entry:model.getAsJsonObject("textures").entrySet()){String path="/assets/"+entry.getValue().getAsString().replace(":","/textures/")+".png";try(var in=getClass().getResourceAsStream(path)){assertNotNull(in,path);var image=javax.imageio.ImageIO.read(in);assertEquals(32,image.getWidth());assertEquals(32,image.getHeight());}}
        assertEquals(4,json("/assets/custommusic/blockstates/small_speaker.json").getAsJsonObject("variants").size());
    }
    @Test void speakerGuiIsLocalized()throws Exception{
        var ru=json("/assets/custommusic/lang/ru_ru.json");var en=json("/assets/custommusic/lang/en_us.json");for(var entry:ru.entrySet())if(entry.getKey().startsWith("speaker.custommusic.")||entry.getKey().equals("block.custommusic.small_speaker")){assertTrue(en.has(entry.getKey()),entry.getKey());assertFalse(en.get(entry.getKey()).getAsString().isBlank());}
    }
}
