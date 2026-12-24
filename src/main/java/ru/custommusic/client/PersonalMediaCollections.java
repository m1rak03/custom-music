package ru.custommusic.client;

import com.google.gson.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;

/**
 * Personal, local-only references to media assets. The caller selects a
 * scope-specific file; collections never authorize a server asset or reveal
 * a media URL, title, path, or playback token.
 */
public final class PersonalMediaCollections {
    public static final int MAX_COLLECTIONS=16, MAX_ITEMS=32, MAX_FAVORITES=32;
    public static final int MAX_NAME_LENGTH=40, MAX_RESUME_ITEMS=128, MAX_RESUME_VISIBLE=32;
    // Same as SharedPlayback.MAX_POSITION; keep this model free of Minecraft classes.
    public static final long MAX_POSITION=31_536_000_000L;
    private static final int MAX_JSON_BYTES=64*1024;
    private static final UUID ZERO=new UUID(0,0);
    private static final Gson JSON=new GsonBuilder().disableHtmlEscaping().create();

    public record Collection(UUID id,String name) {}

    private static final class Entry {
        String name;
        final LinkedHashSet<UUID> items=new LinkedHashSet<>();
        Entry(String name){this.name=name;}
    }

    private final Path file;
    private final LinkedHashMap<UUID,Entry> collections=new LinkedHashMap<>();
    private final LinkedHashSet<UUID> favorites=new LinkedHashSet<>();
    // Iteration order: oldest to newest. The UI receives a bounded MRU snapshot.
    private final LinkedHashMap<UUID,Long> positions=new LinkedHashMap<>();
    private boolean dirty;
    private boolean replacementBlocked;

    public PersonalMediaCollections(Path file) {
        this.file=Objects.requireNonNull(file,"collections file").toAbsolutePath().normalize();
        load();
    }

    private static boolean validId(UUID id){return id!=null&&!ZERO.equals(id);}

    private static String string(JsonElement value){
        return value!=null&&value.isJsonPrimitive()&&value.getAsJsonPrimitive().isString()?value.getAsString():null;
    }

    private static UUID uuid(JsonElement value){
        String raw=string(value);
        if(raw==null||raw.length()!=36)return null;
        try {
            UUID id=UUID.fromString(raw);
            return validId(id)&&id.toString().equalsIgnoreCase(raw)?id:null;
        }catch(IllegalArgumentException malformed){return null;}
    }

    private static boolean space(int c){return Character.isWhitespace(c)||Character.isSpaceChar(c);}

    private static String normalizedName(String input){
        if(input==null)return null;
        if(input.codePoints().anyMatch(c->Character.isISOControl(c)||Character.getType(c)==Character.FORMAT
                ||Character.getType(c)==Character.SURROGATE||Character.getType(c)==Character.LINE_SEPARATOR
                ||Character.getType(c)==Character.PARAGRAPH_SEPARATOR||"/\\:*?\"<>|".indexOf(c)>=0))return null;
        int start=0,end=input.length();
        while(start<end&&space(input.codePointAt(start)))start+=Character.charCount(input.codePointAt(start));
        while(end>start&&space(input.codePointBefore(end)))end-=Character.charCount(input.codePointBefore(end));
        String name=Normalizer.normalize(input.substring(start,end),Normalizer.Form.NFC);
        if(name.isEmpty()||name.equals(".")||name.equals("..")||name.codePointCount(0,name.length())>MAX_NAME_LENGTH)return null;
        return name;
    }

    private boolean duplicateName(String name,UUID except){
        for(var entry:collections.entrySet())
            if(!entry.getKey().equals(except)&&entry.getValue().name.equalsIgnoreCase(name))return true;
        return false;
    }

    private static void readIds(JsonElement value,LinkedHashSet<UUID> target,int max){
        if(value==null||!value.isJsonArray())return;
        for(var row:value.getAsJsonArray()){
            UUID id=uuid(row);if(id!=null)target.add(id);
            if(target.size()>=max)break;
        }
    }

    private static long positivePosition(JsonElement value){
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())return 0;
        String raw=value.getAsString();
        if(!raw.matches("[0-9]{1,19}"))return 0;
        try{return Math.min(MAX_POSITION,Long.parseLong(raw));}
        catch(NumberFormatException invalid){return 0;}
    }

    private void putPosition(UUID id,long ms){
        positions.remove(id);
        positions.put(id,ms);
        while(positions.size()>MAX_RESUME_ITEMS)positions.pollFirstEntry();
    }

    private void load(){
        // No read-side write, mkdir, migration or cleanup. Unknown versions
        // and structurally unreadable files are not overwritten by a clean save.
        try {
            if(Files.notExists(file,LinkOption.NOFOLLOW_LINKS))return;
            // An unreadable/unknown complete file may belong to a newer
            // client. Preserve it even on mutation until explicitly removed;
            // a valid document with bad individual rows can still be edited.
            replacementBlocked=true;
            if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>MAX_JSON_BYTES)return;
            byte[] data;
            try(var stream=Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS)){
                data=stream.readNBytes(MAX_JSON_BYTES+1);
            }
            if(data.length>MAX_JSON_BYTES)return;
            String text=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(data)).toString();
            JsonElement tree=JsonParser.parseString(text);
            if(!tree.isJsonObject())return;
            JsonObject root=tree.getAsJsonObject();
            var version=root.get("version");
            if(version==null||!version.isJsonPrimitive()||!version.getAsJsonPrimitive().isNumber()||!"1".equals(version.getAsString()))return;

            var groups=root.get("collections");
            if(groups!=null&&groups.isJsonArray())for(var row:groups.getAsJsonArray()){
                if(collections.size()>=MAX_COLLECTIONS)break;
                if(!row.isJsonObject())continue;
                var group=row.getAsJsonObject();
                UUID id=uuid(group.get("id"));String name=normalizedName(string(group.get("name")));
                if(id==null||name==null||collections.containsKey(id)||duplicateName(name,null))continue;
                var entry=new Entry(name);readIds(group.get("items"),entry.items,MAX_ITEMS);
                collections.put(id,entry);
            }
            readIds(root.get("favorites"),favorites,MAX_FAVORITES);
            var resume=root.get("resume");
            if(resume!=null&&resume.isJsonArray())for(var row:resume.getAsJsonArray()){
                if(!row.isJsonObject())continue;
                var item=row.getAsJsonObject();
                UUID id=uuid(item.get("asset"));long ms=positivePosition(item.get("positionMs"));
                if(id!=null&&ms>0)putPosition(id,ms);
            }
            replacementBlocked=false;
        }catch(IOException|RuntimeException unreadable){
            // With no complete document, fail to an empty private model.
            replacementBlocked=true;
            collections.clear();favorites.clear();positions.clear();
        }
    }

    public synchronized List<Collection> collections(){
        return collections.entrySet().stream().map(e->new Collection(e.getKey(),e.getValue().name)).toList();
    }

    public synchronized UUID create(String name){
        name=normalizedName(name);
        if(name==null||collections.size()>=MAX_COLLECTIONS||duplicateName(name,null))return null;
        UUID id;
        do{id=UUID.randomUUID();}while(!validId(id)||collections.containsKey(id));
        collections.put(id,new Entry(name));dirty=true;return id;
    }

    public synchronized boolean rename(UUID id,String name){
        var entry=collections.get(id);name=normalizedName(name);
        if(entry==null||name==null||duplicateName(name,id))return false;
        if(!entry.name.equals(name)){entry.name=name;dirty=true;}
        return true;
    }

    public synchronized boolean delete(UUID id){
        if(collections.remove(id)==null)return false;
        dirty=true;return true;
    }

    public synchronized List<UUID> items(UUID collection){
        var entry=collections.get(collection);
        return entry==null?List.of():List.copyOf(entry.items);
    }

    public synchronized boolean add(UUID collection,UUID asset){
        var entry=collections.get(collection);
        if(entry==null||!validId(asset)||entry.items.size()>=MAX_ITEMS||!entry.items.add(asset))return false;
        dirty=true;return true;
    }

    public synchronized boolean remove(UUID collection,UUID asset){
        var entry=collections.get(collection);
        if(entry==null||!entry.items.remove(asset))return false;
        dirty=true;return true;
    }

    public synchronized List<UUID> favorites(){return List.copyOf(favorites);}
    public synchronized boolean isFavorite(UUID asset){return favorites.contains(asset);}

    public synchronized boolean setFavorite(UUID asset,boolean favorite){
        if(!validId(asset))return false;
        if(favorite){
            if(favorites.contains(asset))return true;
            if(favorites.size()>=MAX_FAVORITES)return false;
            favorites.add(asset);dirty=true;
        }else if(favorites.remove(asset))dirty=true;
        return true;
    }

    public synchronized long position(UUID asset){return positions.getOrDefault(asset,0L);}

    public synchronized List<UUID> resumeAssets(){
        return positions.reversed().keySet().stream().limit(MAX_RESUME_VISIBLE).toList();
    }

    public synchronized void remember(UUID asset,long positionMs){
        if(!validId(asset)||positionMs<=0)return;
        long ms=Math.min(MAX_POSITION,positionMs);
        var last=positions.lastEntry();
        if(last!=null&&last.getKey().equals(asset)&&last.getValue()==ms)return;
        putPosition(asset,ms);dirty=true;
    }

    public synchronized void clearPosition(UUID asset){
        if(positions.remove(asset)!=null)dirty=true;
    }

    public synchronized boolean dirty(){return dirty;}

    private static JsonArray ids(Iterable<UUID> values){
        var array=new JsonArray();
        for(UUID id:values)array.add(id.toString());
        return array;
    }

    private JsonObject json(){
        var root=new JsonObject();root.addProperty("version",1);
        var groups=new JsonArray();
        for(var pair:collections.entrySet()){
            var group=new JsonObject();group.addProperty("id",pair.getKey().toString());
            group.addProperty("name",pair.getValue().name);group.add("items",ids(pair.getValue().items));groups.add(group);
        }
        root.add("collections",groups);root.add("favorites",ids(favorites));
        var resume=new JsonArray();
        for(var pair:positions.entrySet()){
            var item=new JsonObject();item.addProperty("asset",pair.getKey().toString());
            item.addProperty("positionMs",pair.getValue());resume.add(item);
        }
        root.add("resume",resume);return root;
    }

    /**
     * A clean save is a no-op, including after a malformed or missing file.
     * A failed write keeps the model dirty for retry and leaves the old file
     * intact. Same-directory atomic rename is required rather than silently
     * degrading to a potentially non-atomic overwrite.
     */
    public synchronized boolean save(){
        if(!dirty)return true;
        Path temporary=null;
        try {
            byte[] data=JSON.toJson(json()).getBytes(StandardCharsets.UTF_8);
            if(data.length>MAX_JSON_BYTES||file.getParent()==null
                    ||(replacementBlocked&&!Files.notExists(file,LinkOption.NOFOLLOW_LINKS)))return false;
            Files.createDirectories(file.getParent());
            if(!Files.notExists(file,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))return false;
            temporary=Files.createTempFile(file.getParent(),"collections-",".tmp");
            try(var out=FileChannel.open(temporary,StandardOpenOption.WRITE)){
                var bytes=ByteBuffer.wrap(data);
                while(bytes.hasRemaining())if(out.write(bytes)<=0)throw new IOException("No collections write progress");
                out.force(true);
            }
            Files.move(temporary,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
            dirty=false;replacementBlocked=false;return true;
        }catch(IOException|RuntimeException failure){return false;}
        finally{
            if(temporary!=null)try{Files.deleteIfExists(temporary);}catch(IOException|RuntimeException ignored){}
        }
    }
}
