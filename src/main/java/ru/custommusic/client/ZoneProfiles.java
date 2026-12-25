package ru.custommusic.client;

import com.google.gson.stream.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.text.Normalizer;
import java.util.*;
import ru.custommusic.AcousticZoneProfile;

/** Local listening presets, never an identity, world, route, source or output list. */
final class ZoneProfiles {
 static final int MAX=16, NAME=32;
 record Tone(int fade,int outside,AcousticZoneProfile.Preset preset,int bass,int mid,int treble) {
   static final Tone DEFAULT=new Tone(600,25,AcousticZoneProfile.Preset.LEGACY,0,0,0);
   Tone {
     if(fade<100||fade>2000||outside<0||outside>100||preset==null||
       bass< -6||bass>6||mid< -6||mid>6||treble< -6||treble>6)throw new IllegalArgumentException("Invalid tone");
   }
   AcousticZoneProfile.Offsets offsets(){return preset.offsets(new AcousticZoneProfile.Offsets(bass,mid,treble));}
 }
 record Row(String name,Tone tone) {
   Row { name=clean(name);Objects.requireNonNull(tone); }
 }
 private static String clean(String s){
   if(s==null||s.length()>128||s.codePoints().anyMatch(Character::isISOControl))throw new IllegalArgumentException("Invalid name");
   s=Normalizer.normalize(s.strip(),Normalizer.Form.NFC);
   if(s.isEmpty()||s.codePointCount(0,s.length())>NAME||s.codePoints().anyMatch(c->!(Character.isLetterOrDigit(c)||c==' '||c=='-'||c=='_'||
      Character.getType(c)==Character.NON_SPACING_MARK||Character.getType(c)==Character.COMBINING_SPACING_MARK)))throw new IllegalArgumentException("Invalid name");
   if(s.codePoints().noneMatch(Character::isLetterOrDigit))throw new IllegalArgumentException("Invalid name");
   return s;
 }
 record Book(List<Row> rows){
   Book {
     rows=List.copyOf(rows);if(rows.size()>MAX)throw new IllegalArgumentException("Too many profiles");
     Set<String> seen=new HashSet<>();for(var r:rows)if(!seen.add(r.name().toLowerCase(Locale.ROOT)))throw new IllegalArgumentException("Duplicate name");
   }
   static Book empty(){return new Book(List.of());}
   Book add(String name,Tone tone){var list=new ArrayList<>(rows);list.add(new Row(name,tone));return new Book(list);}
   Book rename(int index,String name){var list=new ArrayList<>(rows);list.set(index,new Row(name,list.get(index).tone()));return new Book(list);}
   Book remove(int index){var list=new ArrayList<>(rows);list.remove(index);return new Book(list);}
 }
 static final class DeleteGate{
   private Book snapshot;private int row=-1;
   void arm(Book b,int i){cancel();if(i>=0&&i<b.rows.size()){snapshot=b;row=i;}}
   void cancel(){snapshot=null;row=-1;}
   boolean armed(Book b,int i){return snapshot!=null&&snapshot.equals(b)&&row==i;}
   boolean confirm(Book b,int i){boolean ok=armed(b,i);cancel();return ok;}
 }
 /** v1 is a fixed ordered tuple, not extensible; reject trailing fields, unknown enum values,
  * duplicate names, malformed UTF-8 and numeric coercion instead of erasing the original. */
 static final class Store{
   private static final int LIMIT=8192;
   final Path dir;Store(Path dir){this.dir=dir;}
   Path path(){return dir.resolve("custommusic-zone-profiles.json");}
   private void directory()throws IOException{
     if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))throw new IOException("Missing config directory");
   }
   Book read()throws IOException{
     directory();BasicFileAttributes a;
     try{a=Files.readAttributes(path(),BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);}
     catch(NoSuchFileException absent){return Book.empty();}
     if(!a.isRegularFile()||a.size()<1||a.size()>LIMIT)throw new IOException("Invalid profile file");
     try(var in=Files.newInputStream(path(),LinkOption.NOFOLLOW_LINKS)){
       byte[] bytes=in.readNBytes(LIMIT+1);if(bytes.length>LIMIT)throw new IOException("Oversized profile file");
       var text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes));
       try(var r=new JsonReader(new StringReader(text.toString()))){
         r.setLenient(false);r.beginArray();if(number(r)!=1)throw new IOException("Unsupported schema");
         var rows=new ArrayList<Row>();r.beginArray();
         while(r.hasNext()){
           if(rows.size()>=MAX)throw new IOException("Too many rows");
           r.beginArray();String name=string(r);int fade=number(r),outside=number(r);
           var preset=AcousticZoneProfile.Preset.valueOf(string(r));
           rows.add(new Row(name,new Tone(fade,outside,preset,number(r),number(r),number(r))));r.endArray();
         }
         r.endArray();r.endArray();if(r.peek()!=JsonToken.END_DOCUMENT)throw new IOException("Trailing content");return new Book(rows);
       }catch(RuntimeException malformed){throw new IOException("Invalid profile file",malformed);}
     }
   }
   private static String string(JsonReader r)throws IOException{if(r.peek()!=JsonToken.STRING)throw new IOException("Expected string");return r.nextString();}
   private static int number(JsonReader r)throws IOException{
     if(r.peek()!=JsonToken.NUMBER)throw new IOException("Expected number");
     var token=r.nextString();if(!token.matches("-?(0|[1-9][0-9]{0,3})"))throw new IOException("Not an integer");return Integer.parseInt(token);
   }
   void replace(Book before,Book after)throws IOException{
     Objects.requireNonNull(before);Objects.requireNonNull(after);directory();
     Path lock=dir.resolve("custommusic-zone-profiles.lock");
     if(Files.exists(lock,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(lock,LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid lock");
     try(var channel=FileChannel.open(lock,StandardOpenOption.CREATE,StandardOpenOption.WRITE,LinkOption.NOFOLLOW_LINKS);var held=channel.tryLock()){
       if(held==null||!read().equals(before))throw new IOException("Profile book changed");
       Path tmp=Files.createTempFile(dir,"custommusic-profiles-",".tmp");
       try{
         try(var w=new JsonWriter(Files.newBufferedWriter(tmp,StandardCharsets.UTF_8))){
           w.beginArray().value(1).beginArray();
           for(var row:after.rows()){
             var t=row.tone();w.beginArray().value(row.name()).value(t.fade()).value(t.outside()).value(t.preset().name())
               .value(t.bass()).value(t.mid()).value(t.treble()).endArray();
           }
           w.endArray().endArray();
         }
         if(!read().equals(before)||Files.size(tmp)>LIMIT)throw new IOException("Profile book changed");
         Files.move(tmp,path(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
       }finally{Files.deleteIfExists(tmp);}
     }catch(java.nio.channels.OverlappingFileLockException busy){throw new IOException("Profile book busy",busy);}
   }
 }
}
