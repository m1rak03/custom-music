package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BrowserSessionCacheTest {
    @TempDir Path folder;
    @Test void restoresValidTabsAroundMalformedRowsWithoutOpeningOthers()throws Exception{
        var file=folder.resolve("tabs.json");
        String serialized="""
          ["https://first.example.test/", null, {"url":"https://not-a-string.example.test/"},
            "javascript:alert(1)", "https://user:password@unsafe.example.test/",
            7, "http://[::1]:8080/", "https://last.example.test/"]
          """;
        Files.writeString(file,serialized);
        assertEquals(List.of("https://first.example.test/","http://[::1]:8080/","https://last.example.test/"),
            BrowserSessionCache.readSavedTabs(file));
        assertEquals(serialized,Files.readString(file),"Read does not silently rewrite the user's file");
    }
    @Test void nullRowAloneDoesNotDiscardOtherTabs()throws Exception{
        var file=folder.resolve("null-row.json");
        Files.writeString(file,"[\"https://a.example.test/\",null,\"https://b.example.test/\"]");
        assertEquals(List.of("https://a.example.test/","https://b.example.test/"),BrowserSessionCache.readSavedTabs(file));
    }
    @Test void capsRestoredValidRowsAndIgnoresOversizedOrNonArrayFiles()throws Exception{
        var file=folder.resolve("tabs.json");
        var urls=new ArrayList<String>();urls.add("file:///private");
        for(int i=0;i<20;i++)urls.add("https://example.test/"+i);
        Files.writeString(file,new com.google.gson.Gson().toJson(urls));
        assertEquals(urls.subList(1,17),BrowserSessionCache.readSavedTabs(file));
        Files.writeString(file,"{\"url\":\"https://invalid-shape.example.test/\"}");
        assertEquals(List.of(),BrowserSessionCache.readSavedTabs(file));
        Files.writeString(file," ".repeat(65536));
        assertEquals(List.of(),BrowserSessionCache.readSavedTabs(file));
    }
}
