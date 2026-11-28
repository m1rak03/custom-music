package ru.custommusic;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

/** Verifies the strict public-only window geometry protocol independently of Chromium. */
class DesktopLayoutTest {
 @Test void roundtripAndStableZOrder(){
  var windows=List.of(new DesktopLayout.Window(1,10,20,400,300,false),
    new DesktopLayout.Window(0,190,50,700,700,true),new DesktopLayout.Window(4,5,800,210,200,false));
  String value=DesktopLayout.encode(windows);
  assertEquals(windows,DesktopLayout.decode(value));
  assertEquals(value,DesktopLayout.validated(value));
 }
 @Test void rejectsMalformedAndOversizedInput(){
  for(String text:List.of("0,0,0,1000,1000,0;0,2,2,99,99,1", // duplicate app
    "0,0,0,1001,20,0","0,0,0,20,20,2","0,0,0,20,20,0;garbage", "0,-1,0,30,30,0",
    "0,0,0,20,20,0;0,0,0,20,20,0", "0,0,0,20,20,0;1,0,0,20,20,0;2,0,0,20,20,0;3,0,0,20,20,0;4,0,0,20,20,0;0,0,0,20,20,0",
    "0,0,0,20,20,0https://private.example", "0,0,0,999,999,0\nsecret", "0,900,900,200,200,0")){
   assertNull(DesktopLayout.validated(text),text);
   assertTrue(DesktopLayout.decode(text).isEmpty(),text);
  }
 }
 @Test void emptyStateAndPrivacy(){
  assertEquals("",DesktopLayout.encode(List.of()));
  assertEquals("",DesktopLayout.validated(""));
  String data=DesktopLayout.encode(List.of(new DesktopLayout.Window(0,12,13,680,500,false)));
  assertFalse(data.contains("https"));assertFalse(data.contains("cookie"));
  assertEquals(1,DesktopLayout.decode(data).size());
 }
}
