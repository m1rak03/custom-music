package ru.custommusic;

import java.io.*;
import java.nio.*;
import java.nio.charset.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Local, explicitly selected text only. No network, media decoder, automatic paths or sharing. */
public final class LocalSubtitleTrack {
 static final int MAX_BYTES=1024*1024,MAX_CUES=2048,MAX_LINES=4,MAX_TEXT=512;
 private static final long MAX_TIME=31_536_000_000L;
 private static final Pattern TIME=Pattern.compile("(?:(\\d{1,6}):)?(\\d{2}):(\\d{2})([.,])(\\d{3})");
 private static final Pattern RANGE=Pattern.compile("^\\s*(\\S+)\\s+-->\\s+(\\S+)(?:\\s+.*)?$");
 public record Key(String dimension,UUID device,long pos,UUID session,String source){
  public Key{Objects.requireNonNull(dimension);Objects.requireNonNull(device);Objects.requireNonNull(session);Objects.requireNonNull(source);}
  public boolean matches(String dim,UUID d,long at,UUID s,String logical,boolean authorized){return authorized&&dimension.equals(dim)&&device.equals(d)&&pos==at&&session.equals(s)&&source.equals(logical);}
 }
 private record Cue(long start,long end,List<String> lines){}
 private record Span(long start,long end,List<String> lines){}
 private record Event(int cue,boolean begin){}
 private final List<Span> spans;private final int count;
 private LocalSubtitleTrack(List<Span> spans,int count){this.spans=List.copyOf(spans);this.count=count;}
 public int count(){return count;}
 public List<String> linesAt(long time){
  int lo=0,hi=spans.size()-1;
  while(lo<=hi){int n=(lo+hi)>>>1;var s=spans.get(n);if(time<s.start())hi=n-1;else if(time>=s.end())lo=n+1;else return s.lines();}
  return List.of();
 }
 public static LocalSubtitleTrack read(Path path)throws IOException{
  if(path==null||path.getFileName()==null||path.toString().startsWith("\\\\")||path.toString().startsWith("//")||!Files.isRegularFile(path))throw new IOException("Not a local subtitle file");
  String name=path.getFileName().toString().toLowerCase(Locale.ROOT);String ext=name.endsWith(".srt")?"srt":name.endsWith(".vtt")?"vtt":null;
  if(ext==null)throw new IOException("Unsupported subtitle extension");
  byte[] bytes;try(var in=Files.newInputStream(path)){bytes=in.readNBytes(MAX_BYTES+1);}
  if(bytes.length>MAX_BYTES)throw new IOException("Subtitle too large");
  String text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
  return parse(text,ext);
 }
 public static LocalSubtitleTrack parse(String raw,String ext){
  if(raw==null||raw.length()>MAX_BYTES||raw.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES||(!"srt".equals(ext)&&!"vtt".equals(ext)))throw bad();
  var text=raw.replace("\r\n","\n").replace('\r','\n');if(text.startsWith("\uFEFF"))text=text.substring(1);
  String[] rows=text.split("\n",-1);if(rows.length>MAX_CUES*8+64)throw bad();for(var row:rows)if(row.length()>4096)throw bad();
  boolean vtt=ext.equals("vtt");int i=0;
  if(vtt){if(rows.length==0||!(rows[0].equals("WEBVTT")||rows[0].startsWith("WEBVTT ")))throw bad();while(i<rows.length&&!rows[i].isBlank())i++;}
  var cues=new ArrayList<Cue>();
  while(i<rows.length){
   while(i<rows.length&&rows[i].isBlank())i++;if(i>=rows.length)break;
   int from=i;while(i<rows.length&&!rows[i].isBlank())i++;int end=i;
   String first=rows[from];if(vtt&&(first.equals("NOTE")||first.startsWith("NOTE ")||first.equals("STYLE")||first.equals("REGION")))continue;
   if(!first.contains("-->")){if(!vtt&&!first.strip().matches("[0-9]{1,10}"))throw bad();from++;}
   if(from>=end||end-from-1>MAX_LINES)throw bad();
   var match=RANGE.matcher(rows[from]);if(!match.matches())throw bad();
   long start=time(match.group(1),vtt),stop=time(match.group(2),vtt);if(stop<=start)throw bad();
   var lines=new ArrayList<String>();for(int j=from+1;j<end;j++){if(rows[j].codePointCount(0,rows[j].length())>MAX_TEXT)throw bad();var line=sanitize(rows[j]);if(!line.isBlank())lines.add(line);}
   if(!lines.isEmpty()){if(cues.size()>=MAX_CUES)throw bad();cues.add(new Cue(start,stop,List.copyOf(lines)));}
  }
  if(cues.isEmpty())throw bad();
  // Latest-starting overlapping cue wins until it ends; earlier still-active cues may resume.
  cues.sort(Comparator.comparingLong(Cue::start));
  var events=new TreeMap<Long,List<Event>>();for(int n=0;n<cues.size();n++){
   var c=cues.get(n);events.computeIfAbsent(c.start(),k->new ArrayList<>()).add(new Event(n,true));events.computeIfAbsent(c.end(),k->new ArrayList<>()).add(new Event(n,false));
  }
  var active=new TreeSet<Integer>();var spans=new ArrayList<Span>();long before=events.firstKey();
  for(var row:events.entrySet()){long at=row.getKey();if(at>before&&!active.isEmpty())spans.add(new Span(before,at,cues.get(active.last()).lines()));for(var event:row.getValue())if(event.begin())active.add(event.cue());else active.remove(event.cue());before=at;}
  return new LocalSubtitleTrack(spans,cues.size());
 }
 private static long time(String token,boolean vtt){
  var m=TIME.matcher(token);if(!m.matches()||(!vtt&&(m.group(1)==null||!m.group(4).equals(",")))||(vtt&&!m.group(4).equals(".")))throw bad();
  long h=m.group(1)==null?0:Integer.parseInt(m.group(1));int min=Integer.parseInt(m.group(2)),sec=Integer.parseInt(m.group(3)),ms=Integer.parseInt(m.group(5));
  long value=(h*3600+min*60L+sec)*1000+ms;if(min>59||sec>59||value>MAX_TIME)throw bad();return value;
 }
 private static String sanitize(String value){
  var out=new StringBuilder();for(int i=0;i<value.length();){
   int cp=value.codePointAt(i);i+=Character.charCount(cp);
   if(cp=='<'){int close=value.indexOf('>',i);if(close>=0){i=close+1;continue;}}
   if(cp=='§'){if(i<value.length())i+=Character.charCount(value.codePointAt(i));continue;}
   if(cp=='\t'){out.append(' ');continue;}
   if(Character.isISOControl(cp)||Character.getType(cp)==Character.FORMAT||Character.getType(cp)==Character.SURROGATE)continue;
   out.appendCodePoint(cp);
  }
  // Render as literal game text, never HTML. Only these harmless text entities are decoded.
  return out.toString().replace("&lt;","<").replace("&gt;",">").replace("&nbsp;"," ").replace("&amp;","&").strip();
 }
 private static IllegalArgumentException bad(){return new IllegalArgumentException("Invalid or oversized subtitle track");}
}
