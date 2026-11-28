package ru.custommusic;
import com.google.gson.*;
import org.junit.jupiter.api.Test;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class EngineeringResourcesTest {
    private JsonObject read(String path)throws Exception{try(var in=getClass().getResourceAsStream(path)){assertNotNull(in,path);return JsonParser.parseReader(new InputStreamReader(in,StandardCharsets.UTF_8)).getAsJsonObject();}}
    @Test void bothLanguagesContainEngineeringLabels()throws Exception{
        var ru=read("/assets/custommusic/lang/ru_ru.json");var en=read("/assets/custommusic/lang/en_us.json");
        for(var entry:ru.entrySet())if(entry.getKey().startsWith("engineering.custommusic.")){assertTrue(en.has(entry.getKey()),entry.getKey());assertFalse(entry.getValue().getAsString().isBlank());assertFalse(en.get(entry.getKey()).getAsString().isBlank());}
    }
    @Test void engineeringTableAcceptsAllVanillaPlanks() throws Exception {
        var recipe = read("/data/custommusic/recipe/engineering_table.json");
        var plankIngredient = recipe.getAsJsonObject("key").getAsJsonObject("S");
        assertEquals("minecraft:planks", plankIngredient.get("tag").getAsString());
        assertFalse(plankIngredient.has("item"), "The recipe must not require a specific wood type");
    }
    @Test void technicalRecipesUseTableAndBootstrapRecipesStay()throws Exception{
        for(String name:new String[]{"radio","writer","player","coil","circuit","membrane","antenna","chassis","receiver","create_coil","create_membrane"})assertEquals("custommusic:engineering",read("/data/custommusic/recipe/"+name+".json").get("type").getAsString());
        for(String name:new String[]{"disc","engineering_table"})assertEquals("minecraft:crafting_shaped",read("/data/custommusic/recipe/"+name+".json").get("type").getAsString());
    }
}
