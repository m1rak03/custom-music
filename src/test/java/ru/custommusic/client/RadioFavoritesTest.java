package ru.custommusic.client;
import org.junit.jupiter.api.Test;import org.junit.jupiter.api.io.TempDir;import java.nio.file.*;import static org.junit.jupiter.api.Assertions.*;
class RadioFavoritesTest {
 @TempDir Path dir;
 @Test void stationsPersistFilterToggleAndRejectUnsafeSources()throws Exception{var path=dir.resolve("favorites.json");var list=new RadioFavorites(path);var station=new RadioStations.Station("id","My Jazz","https://example.org/radio.mp3","","jazz","");assertTrue(list.toggle(station));assertTrue(list.contains(station.url()));var reload=new RadioFavorites(path);assertEquals(1,reload.list("JAZZ").size());assertFalse(reload.toggle(station));assertTrue(new RadioFavorites(path).list("").isEmpty());assertThrows(java.io.IOException.class,()->list.toggle(new RadioStations.Station("","Bad","file:///secret","","","")));Files.writeString(path,"broken");assertTrue(new RadioFavorites(path).list("").isEmpty());}
}
