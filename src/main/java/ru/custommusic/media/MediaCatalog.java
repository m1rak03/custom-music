package ru.custommusic.media;
import java.nio.file.*;
import java.io.IOException;
import java.util.*;
import com.google.gson.*;
/** Flat administrator-owned directory. HTTP/player input is never interpreted as a file path. */
public final class MediaCatalog {
 public record Entry(UUID id,String title,Path file,boolean publicAccess,Set<UUID> viewers,long durationMs){public Entry{viewers=Set.copyOf(viewers);}public Entry(UUID id,String title,Path file,boolean publicAccess,Set<UUID> viewers){this(id,title,file,publicAccess,viewers,0);}
 public boolean allowed(UUID viewer,boolean operator){return operator||publicAccess||viewers.contains(viewer);}public String mime(){return file.toString().toLowerCase(Locale.ROOT).endsWith(".webm")?"video/webm":"video/mp4";}}
 public static Map<UUID,Entry> load(Path folder,Path manifest)throws IOException{
  Files.createDirectories(folder);Path root=folder.toRealPath();if(!Files.isRegularFile(manifest)||Files.size(manifest)>1024*1024)throw new IOException("Missing/oversized catalog");
  try{var array=JsonParser.parseString(Files.readString(manifest)).getAsJsonArray();if(array.size()>1024)throw new IOException("Too many media entries");Map<UUID,Entry> entries=new LinkedHashMap<>();for(var item:array){var j=item.getAsJsonObject();UUID id=UUID.fromString(j.get("id").getAsString());String title=j.get("title").getAsString(),name=j.get("file").getAsString();if(title.isBlank()||title.length()>128||!name.matches("[a-zA-Z0-9 _.-]{1,128}")||name.contains("..")||!(name.toLowerCase(Locale.ROOT).endsWith(".mp4")||name.toLowerCase(Locale.ROOT).endsWith(".m4v")||name.toLowerCase(Locale.ROOT).endsWith(".webm")))throw new IOException("Invalid catalog entry");Path file=root.resolve(name);if(Files.isSymbolicLink(file)||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||!file.toRealPath().getParent().equals(root)||Files.size(file)==0)throw new IOException("Media must be a regular file inside the catalog root");Set<UUID> viewers=new HashSet<>();if(j.has("viewers")){var list=j.getAsJsonArray("viewers");if(list.size()>1024)throw new IOException("Too many viewers");for(var v:list)viewers.add(UUID.fromString(v.getAsString()));}var entry=new Entry(id,title,file,j.has("public")&&j.get("public").getAsBoolean(),Set.copyOf(viewers),j.has("durationMs")?j.get("durationMs").getAsLong():Mp4Duration.read(file));if(entry.durationMs()<0||entry.durationMs()>31_536_000_000L)throw new IOException("Invalid duration");if(entries.put(id,entry)!=null)throw new IOException("Duplicate asset UUID");}return Collections.unmodifiableMap(entries);
  }catch(RuntimeException ex){throw new IOException("Invalid media catalog",ex);}
 }
 public static UUID asset(String source){if(source==null||!source.startsWith("library:"))return null;try{var id=UUID.fromString(source.substring(8));return source.substring(8).equals(id.toString())?id:null;}catch(IllegalArgumentException ex){return null;}}
}
