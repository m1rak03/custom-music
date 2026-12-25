package ru.custommusic;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
class HandbookAssetsTest {
 @Test void bothLanguagesHaveDetailedMatchingChapterSets()throws Exception{int count=-1;for(String lang:new String[]{"ru_ru","en_us"})try(var in=getClass().getResourceAsStream("/assets/custommusic/guide/"+lang+".json")){assertNotNull(in);var chapters=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonArray();if(count<0)count=chapters.size();assertEquals(count,chapters.size());assertTrue(count>=27);
 assertEquals(1, chapters.asList().stream().map(JsonElement::getAsJsonObject)
     .filter(c -> c.has("id") && "computer".equals(c.get("id").getAsString())).count(),lang);
 for(var e:chapters){var c=e.getAsJsonObject();assertFalse(c.get("title").getAsString().isBlank());assertTrue(c.get("text").getAsString().length()>180,c.get("title").getAsString());}}}
 @Test void bookHasRealTextureAndAccessibleStarterRecipe()throws Exception{try(var in=getClass().getResourceAsStream("/assets/custommusic/textures/item/guide_book.png")){assertNotNull(in);var image=javax.imageio.ImageIO.read(in);assertNotNull(image);assertEquals(32,image.getWidth());assertEquals(32,image.getHeight());}try(var in=getClass().getResourceAsStream("/data/custommusic/recipe/guide_book.json")){assertNotNull(in);var j=JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();assertEquals("minecraft:crafting_shapeless",j.get("type").getAsString());assertEquals("custommusic:guide_book",j.getAsJsonObject("result").get("id").getAsString());}}
}
