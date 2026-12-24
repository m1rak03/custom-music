package ru.custommusic;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class LocalSubtitleTrackTest {
 @Test void srtTimingBoundaryAndOverlap(){
  var t=LocalSubtitleTrack.parse("1\n00:00:01,000 --> 00:00:04,000\nA copper switch clicks.\n\n2\n00:00:02,000 --> 00:00:03,000\nThe lamp glows.\n","srt");
  assertEquals(List.of(),t.linesAt(999));assertEquals(List.of("A copper switch clicks."),t.linesAt(1000));assertEquals(List.of("The lamp glows."),t.linesAt(2000));
  assertEquals(List.of("A copper switch clicks."),t.linesAt(3000));assertEquals(List.of(),t.linesAt(4000));
 }
 @Test void safeVttIgnoresStyleMetadataAndMarkup(){
  var t=LocalSubtitleTrack.parse("\uFEFFWEBVTT\n\nNOTE never rendered\nignored remark\n\nSTYLE\n::cue { color: red }\n\nmy-id\n00:01.500 --> 00:02.300 align:start\n<b>Blue panel</b> &amp; \u202Eplain §cwire\n<ruby>cable</ruby>\n","vtt");
  assertEquals(List.of("Blue panel & plain wire","cable"),t.linesAt(1750));assertEquals(List.of(),t.linesAt(2300));
 }
 @Test void invalidAndExcessiveInputsRejected(){
  assertThrows(IllegalArgumentException.class,()->LocalSubtitleTrack.parse("1\n00:00:02,000 --> 00:00:01,000\nBad\n","srt"));
  assertThrows(IllegalArgumentException.class,()->LocalSubtitleTrack.parse("WEBVTT\n\n00:61.000 --> 00:62.000\nBad","vtt"));
  assertThrows(IllegalArgumentException.class,()->LocalSubtitleTrack.parse("A".repeat(1024*1024+1),"srt"));
  assertThrows(IllegalArgumentException.class,()->LocalSubtitleTrack.parse("WEBVTT\n\n00:01.000 --> 00:02.000\n"+"a".repeat(513),"vtt"));
  assertThrows(IllegalArgumentException.class,()->LocalSubtitleTrack.parse("WEBVTT\n\n00:01.000 --> 00:02.000\na\nb\nc\nd\ne","vtt"));
  String many="WEBVTT\n\n"+("00:01.000 --> 00:02.000\nA\n\n").repeat(2049);assertThrows(IllegalArgumentException.class,()->LocalSubtitleTrack.parse(many,"vtt"));
 }
 @Test void boundedUserFileStrictUtf8AndExtension()throws Exception{
  Path p=Files.createTempFile("cm-caption-test-", ".srt");try{
   Files.writeString(p,"1\n00:00:01,000 --> 00:00:02,000\nA brass dial.");
   assertEquals(List.of("A brass dial."),LocalSubtitleTrack.read(p).linesAt(1500));
   Files.write(p,new byte[]{(byte)0xC3,0x28});assertThrows(java.io.IOException.class,()->LocalSubtitleTrack.read(p));
   Files.write(p,new byte[1024*1024+1]);assertThrows(java.io.IOException.class,()->LocalSubtitleTrack.read(p));
   assertThrows(java.io.IOException.class,()->LocalSubtitleTrack.read(p.resolveSibling("invalid.txt")));
  }finally{Files.deleteIfExists(p);}
 }
 @Test void bindingCannotReuseDifferentPlaybackOrSurface(){
  UUID screen=UUID.randomUUID(),session=UUID.randomUUID();var key=new LocalSubtitleTrack.Key("minecraft:overworld",screen,12,session,"local:synthetic");
  assertTrue(key.matches("minecraft:overworld",screen,12,session,"local:synthetic",true));
  assertFalse(key.matches("minecraft:overworld",screen,12,UUID.randomUUID(),"local:synthetic",true));
  assertFalse(key.matches("minecraft:overworld",UUID.randomUUID(),12,session,"local:synthetic",true));
  assertFalse(key.matches("minecraft:the_nether",screen,12,session,"local:synthetic",true));
  assertFalse(key.matches("minecraft:overworld",screen,13,session,"local:synthetic",true));
  assertFalse(key.matches("minecraft:overworld",screen,12,session,"local:another",true));
  assertFalse(key.matches("minecraft:overworld",screen,12,session,"local:synthetic",false));
 }
}
