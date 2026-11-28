package ru.custommusic;
import org.junit.jupiter.api.Test;
import java.net.URI;
import java.util.HashSet;
import static org.junit.jupiter.api.Assertions.*;
/** TV directory entries are official web pages, NOT guaranteed playable streams. */
class TvCountryGuideTest {
 @Test void countryCodesAreUniqueAndAtLeastTwenty(){
  var codes=new HashSet<String>();assertTrue(TvCountryGuide.COUNTRIES.size()>=20);
  for(var country:TvCountryGuide.COUNTRIES){assertTrue(codes.add(country.code()),country.code());assertFalse(country.channels().isEmpty());}
 }
 @Test void curatedStreamsAreBoundToExactCountryAndIndex(){
  int playable=0;
  for(var country:TvCountryGuide.COUNTRIES)for(int i=0;i<country.channels().size();i++){
   var channel=country.channels().get(i);
   if(channel.playable()){
    playable++;
    var stream=URI.create(channel.directStream());
    assertEquals("https",stream.getScheme());
    assertTrue(stream.getPath().endsWith(".m3u8"));
    assertNull(stream.getUserInfo());
    assertTrue(TvCountryGuide.matchesStream(country.code(),i,channel.directStream()));
    assertFalse(TvCountryGuide.matchesStream(country.code(),i,channel.directStream()+"?tampered=1"));
   }
  }
  assertTrue(playable>=5);
  assertNull(TvCountryGuide.find("UNKNOWN",0));
  assertNull(TvCountryGuide.find("FR",Integer.MAX_VALUE));
  assertNull(TvCountryGuide.find("FR",-1));
 }
 @Test void searchFindsChannelsAndCountriesAcrossLanguages(){
  assertEquals(34,TvCountryGuide.search("").size());
  assertEquals(4,TvCountryGuide.search("España").size());
  assertEquals(4,TvCountryGuide.search("espana").size());
  assertEquals(1,TvCountryGuide.search("NHK").size());
  assertTrue(TvCountryGuide.search("channel-name-that-does-not-exist").isEmpty());
  assertTrue(TvCountryGuide.search("FRANCE 24").stream().anyMatch(m->m.country().equals("FR")));
 }
 @Test void fallbacksAreBoundedAndOnlyForCuratedStreams(){
  assertTrue(TvCountryGuide.fallbackStreams("https://untrusted.example/live.m3u8").isEmpty());
  var nhk=TvCountryGuide.find("JP",0);
  assertNotNull(nhk);
  assertEquals(2,TvCountryGuide.fallbackStreams(nhk.directStream()).size());
  for(var fallback:TvCountryGuide.fallbackStreams(nhk.directStream())){
   var uri=URI.create(fallback);
   assertEquals("https",uri.getScheme());
   assertTrue(uri.getHost().equals("nhkworld.jp")||uri.getHost().endsWith(".nhkworld.jp"));
   assertTrue(uri.getPath().endsWith(".m3u8"));
   assertNull(uri.getUserInfo());
  }
 }
 @Test void entriesHaveSecureAbsoluteWebUrls(){
  for(var country:TvCountryGuide.COUNTRIES)for(var channel:country.channels()){
   assertFalse(channel.name().isBlank());var url=URI.create(channel.officialPage());
   assertEquals("https",url.getScheme(),country.code()+"/"+channel.name());
   assertNotNull(url.getHost());assertNull(url.getUserInfo());
  }
 }
}
