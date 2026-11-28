package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class BrowserProfileTest {
    @TempDir Path folder;
    @Test void persistsLocalBookmarksHistoryAndPreferences() throws Exception {
        Path file=folder.resolve("browser.json");BrowserProfile p=new BrowserProfile(file);
        p.visit("https://example.com/","Example");p.visit("https://example.com/","New title");
        p.toggleBookmark("https://example.com/","Example");p.volume(32);p.zoom(140);p.backgroundPlayback(true);p.save();
        BrowserProfile restored=new BrowserProfile(file);assertEquals(32,restored.volume());assertEquals(140,restored.zoom());assertTrue(restored.backgroundPlayback());
        assertEquals(1,restored.history().size());assertEquals("New title",restored.history().getFirst().title());assertTrue(restored.bookmarked("https://example.com/"));
        restored.toggleBookmark("https://example.com/","");restored.clearHistory();restored.save();
        restored=new BrowserProfile(file);assertTrue(restored.bookmarks().isEmpty());assertTrue(restored.history().isEmpty());
    }
    @Test void rejectsCredentialsAndPrivateSchemesInPersistentData() throws Exception {
        BrowserProfile p=new BrowserProfile(folder.resolve("browser.json"));
        for(String url:new String[]{"https://user:password@example.com/","file:///etc/passwd","javascript:alert(1)","data:text/plain,secret"}){p.visit(url,"x");p.toggleBookmark(url,"x");}
        assertTrue(p.history().isEmpty());assertTrue(p.bookmarks().isEmpty());
    }
    @Test void boundsSettingsAndHistoryAndRecoversFromCorruption() throws Exception {
        Path file=folder.resolve("browser.json");Files.writeString(file,"invalid JSON");BrowserProfile p=new BrowserProfile(file);
        assertEquals(80,p.volume());assertTrue(p.backgroundPlayback());p.volume(1000);p.zoom(-9);assertEquals(100,p.volume());assertEquals(25,p.zoom());
        for(int i=0;i<1100;i++)p.visit("https://example.com/"+i,"x");assertEquals(1000,p.history().size());
        p.save();assertEquals(1000,new BrowserProfile(file).history().size());
    }
    @Test void tabNavigationSurvivesDiscardAndBranchesCorrectly() {
        BrowserTab tab=new BrowserTab("https://a.example/");tab.navigate("https://b.example/");tab.navigate("https://c.example/");
        assertEquals("https://b.example/",tab.back());assertTrue(tab.canForward());assertEquals("https://c.example/",tab.forward());
        tab.back();tab.navigate("https://d.example/");assertFalse(tab.canForward());assertEquals("https://b.example/",tab.back());
    }
    @Test void omniboxSearchDoesNotPermitDangerousSchemes() {
        assertTrue(BrowserScreenBridge.omnibox("minecraft music").startsWith("https://www.google.com/search?q="));
        assertEquals("https://example.com",BrowserScreenBridge.omnibox("example.com"));
        assertThrows(IllegalArgumentException.class,()->BrowserScreenBridge.omnibox("javascript:alert(1)"));
    }
    @Test void cefLoadEndDoesNotHideFailedNavigationAndRetryClearsError() {
        BrowserTab tab=new BrowserTab("https://example.com/");
        tab.loadStarted();tab.loadFailed("ERR_CONNECTION_TIMED_OUT");tab.loadEnded("");
        assertEquals("ERR_CONNECTION_TIMED_OUT",tab.error);
        tab.redirected("https://www.example.com/");assertEquals("ERR_CONNECTION_TIMED_OUT",tab.error);
        tab.loadStarted();tab.loadEnded("");assertEquals("",tab.error);
        tab.loadStarted();tab.loadEnded("HTTP 403");assertEquals("HTTP 403",tab.error);
    }
}
