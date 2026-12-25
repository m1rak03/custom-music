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

    @Test void malformedProfileRowsDoNotClearValidHistoryBookmarksAndPreferences()throws Exception{
        Path file=folder.resolve("recovery.json");
        String original="""
          {"version":1,"volume":37,"zoom":125,"backgroundPlayback":false,
           "history":[
             {"url":"https://a.example.test/","title":"A","time":10},
             null,
             {"url":"https://broken.example.test/","title":{},"time":3},
             {"url":"https://no-time.example.test/","title":"Missing"},
             {"url":"https://user:pass@unsafe.example.test/","title":"Unsafe","time":8},
             {"url":"https://b.example.test/","title":"B","time":5}],
           "bookmarks":[
             {"url":"https://one.example.test/","title":"One"},17,
             {"url":"file:///private","title":"Unsafe"},
             {"url":"https://two.example.test/","title":"Two"},
             {"url":"https://one.example.test/","title":"Duplicate"}]}
          """;
        Files.writeString(file,original);
        var profile=new BrowserProfile(file);
        assertEquals(37,profile.volume());assertEquals(125,profile.zoom());assertFalse(profile.backgroundPlayback());
        assertEquals(java.util.List.of(new BrowserProfile.Visit("https://a.example.test/","A",10),new BrowserProfile.Visit("https://b.example.test/","B",5)),profile.history());
        assertEquals(java.util.List.of(new BrowserProfile.Bookmark("https://one.example.test/","One"),new BrowserProfile.Bookmark("https://two.example.test/","Two")),profile.bookmarks());
        profile.save();assertEquals(original,Files.readString(file),"Opening a damaged profile must not silently overwrite it");
        profile.zoom(150);profile.save();
        var stored=new BrowserProfile(file);assertEquals(150,stored.zoom());assertEquals(profile.history(),stored.history());assertEquals(profile.bookmarks(),stored.bookmarks());assertFalse(stored.backgroundPlayback());
    }
    @Test void malformedCollectionOrPreferenceDoesNotDiscardIndependentFields()throws Exception{
        Path file=folder.resolve("partial.json");
        Files.writeString(file,"""
          {"volume":"not-a-number","zoom":140,"backgroundPlayback":"not-a-boolean",
           "history":{},"bookmarks":[{"url":"https://saved.example.test/","title":"Saved"}]}
          """);
        var profile=new BrowserProfile(file);
        assertEquals(80,profile.volume());assertEquals(140,profile.zoom());assertTrue(profile.backgroundPlayback());
        assertTrue(profile.history().isEmpty());assertEquals(1,profile.bookmarks().size());
    }
}
