package ru.custommusic;
import org.junit.jupiter.api.Test;
import com.google.gson.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class LocalizationCoverageTest {
 private JsonObject lang(String id)throws Exception{try(var input=getClass().getResourceAsStream("/assets/custommusic/lang/"+id+".json")){assertNotNull(input);return JsonParser.parseReader(new java.io.InputStreamReader(input,StandardCharsets.UTF_8)).getAsJsonObject();}}
 @Test void allKeysExistInBothLanguages()throws Exception{var ru=lang("ru_ru");var en=lang("en_us");assertEquals(ru.keySet(),en.keySet());for(var entry:en.entrySet()){assertFalse(entry.getValue().getAsString().isBlank(),entry.getKey());assertFalse(entry.getValue().getAsString().matches("(?s).*[А-Яа-яЁё].*"),entry.getKey());}}
 @Test void noHardcodedRussianRemainsInProductionJava()throws Exception{try(var files=Files.walk(Path.of("src/main/java/ru/custommusic"))){for(var file:files.filter(p->p.toString().endsWith(".java")&&!p.toString().contains("testing")).toList()){String code=Files.readString(file);var literals=java.util.regex.Pattern.compile("\"(?:[^\"\\\\]|\\\\.)*+\"").matcher(code);while(literals.find())assertFalse(literals.group().matches("(?s).*[А-Яа-яЁё].*"),file+": "+literals.group());}}}
 @Test void serverStatusMarkersResolveAtClientBoundary(){String status=Texts.mark("legacy.custommusic.m011");assertTrue(status.startsWith("${"));assertEquals("Disc recorded",Texts.resolve(status));}
}
