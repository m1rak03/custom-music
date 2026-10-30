package ru.custommusic;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import java.io.*;
import static org.junit.jupiter.api.Assertions.*;

class BlockModelAssetsTest {
    @Test void blocksUseRealMinecraftTemplateAndExistingTextures() throws Exception {
        for(String block:new String[]{"writer","player","radio","engineering_table"}) {
            try(InputStream in=getClass().getResourceAsStream("/assets/custommusic/models/block/"+block+".json")) {
                assertNotNull(in); JsonObject model=JsonParser.parseReader(new InputStreamReader(in)).getAsJsonObject();
                assertEquals("minecraft:block/orientable",model.get("parent").getAsString());
                var textures=model.getAsJsonObject("textures");
                for(String side:new String[]{"front","side","top","particle"}) {
                    String path=textures.get(side).getAsString().replace(":","/textures/")+".png";
                    try(InputStream png=getClass().getResourceAsStream("/assets/"+path)) {assertNotNull(png,path);assertNotNull(javax.imageio.ImageIO.read(png),path);}
                }
            }
        }
    }
}
