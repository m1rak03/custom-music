package ru.custommusic.client;

import com.google.gson.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;
import ru.custommusic.UnifiedMediaSearch.Ref;
import ru.custommusic.UnifiedMediaSearch.Kind;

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
    private static final int LEGACY_BYTES=64*1024, MAX_JSON_BYTES=128*1024;
    public static final int MAX_SMART=16, MAX_TAGGED=64, MAX_TAGS=4, MAX_BOOKMARKS=64, MAX_PER_VIDEO=16;
    private static final UUID ZERO=new UUID(0,0);
    private static final Gson JSON=new GsonBuilder().disableHtmlEscaping().create();

    public record Collection(UUID id,String name) {}
    public record Smart(UUID id,String name,List<String> tags){public Smart{tags=List.copyOf(tags);}}
    public record Bookmark(UUID id,UUID video,String label,long positionMs){}

    private static final class Entry {
        String name;
        final LinkedHashSet<UUID> items=new LinkedHashSet<>(),audio=new LinkedHashSet<>();
        Entry(String name){this.name=name;}
    }

    private final Path file;
    private final LinkedHashMap<UUID,Entry> collections=new LinkedHashMap<>();
    private final LinkedHashSet<UUID> favorites=new LinkedHashSet<>();
    // Iteration order: oldest to newest. The UI receives a bounded MRU snapshot.
    private final LinkedHashMap<UUID,Long> positions=new LinkedHashMap<>();
    private final LinkedHashMap<Ref,LinkedHashSet<String>> tags=new LinkedHashMap<>();
    private final LinkedHashMap<UUID,Smart> smart=new LinkedHashMap<>();
    private final LinkedHashMap<UUID,Bookmark> bookmarks=new LinkedHashMap<>();
    private boolean extended,bookmarkSchema,dirty;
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
        return smart.values().stream().anyMatch(v->!v.id().equals(except)&&v.name().equalsIgnoreCase(name));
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
            if(version==null||!version.isJsonPrimitive()||!version.getAsJsonPrimitive().isNumber())return;
            String v=version.getAsString();
            if(!"1".equals(v)&&!"2".equals(v)&&!"3".equals(v))return;
            if("1".equals(v)&&data.length>LEGACY_BYTES)return;
            extended=!"1".equals(v);bookmarkSchema="3".equals(v);
            // A markerless/unknown v2 document must not be silently replaced by a downlevel client.
            if(extended&&(!root.has("tags")||!root.get("tags").isJsonArray()||!root.has("smart")||!root.get("smart").isJsonArray()))return;
            if(bookmarkSchema&&(!root.has("bookmarks")||!root.get("bookmarks").isJsonArray()))return;

            var groups=root.get("collections");
            if(groups!=null&&groups.isJsonArray())for(var row:groups.getAsJsonArray()){
                if(collections.size()>=MAX_COLLECTIONS)break;
                if(!row.isJsonObject())continue;
                var group=row.getAsJsonObject();
                UUID id=uuid(group.get("id"));String name=normalizedName(string(group.get("name")));
                if(id==null||name==null||collections.containsKey(id)||duplicateName(name,null))continue;
                var entry=new Entry(name);readIds(group.get("items"),entry.items,MAX_ITEMS);
                if(extended&&entry.items.size()<MAX_ITEMS)readIds(group.get("audio"),entry.audio,MAX_ITEMS-entry.items.size());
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
            if(extended)loadExtended(root);
            replacementBlocked=false;
        }catch(IOException|RuntimeException unreadable){
            // With no complete document, fail to an empty private model.
            replacementBlocked=true;
            collections.clear();favorites.clear();positions.clear();tags.clear();smart.clear();bookmarks.clear();
        }
    }

    public synchronized List<Collection> collections(){
        return collections.entrySet().stream().map(e->new Collection(e.getKey(),e.getValue().name)).toList();
    }

    public synchronized UUID create(String name){
        name=normalizedName(name);
        if(name==null||collections.size()>=MAX_COLLECTIONS||duplicateName(name,null))return null;
        UUID id;
        do{id=UUID.randomUUID();}while(!validId(id)||collections.containsKey(id)||smart.containsKey(id));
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
        return validId(asset)&&addMedia(collection,new Ref(asset,Kind.VIDEO));
    }

    public synchronized boolean remove(UUID collection,UUID asset){
        return validId(asset)&&removeMedia(collection,new Ref(asset,Kind.VIDEO));
    }

    public synchronized List<Ref> mediaItems(UUID collection){
        var e=collections.get(collection);if(e==null)return List.of();
        var result=new ArrayList<Ref>();for(UUID id:e.items)result.add(new Ref(id,Kind.VIDEO));
        for(UUID id:e.audio)result.add(new Ref(id,Kind.AUDIO));return List.copyOf(result);
    }
    public synchronized boolean addMedia(UUID collection,Ref ref){
        var e=collections.get(collection);if(e==null||ref==null||e.items.size()+e.audio.size()>=MAX_ITEMS)return false;
        if(!(ref.kind()==Kind.AUDIO?e.audio:e.items).add(ref.id()))return false;
        if(ref.kind()==Kind.AUDIO)extended=true;dirty=true;return true;
    }
    public synchronized boolean removeMedia(UUID collection,Ref ref){
        var e=collections.get(collection);if(e==null||ref==null||!(ref.kind()==Kind.AUDIO?e.audio:e.items).remove(ref.id()))return false;
        dirty=true;return true;
    }
    private static String tag(String value){
        String t=normalizedName(value);
        if(t==null||t.contains(",")||t.codePointCount(0,t.length())>16)return null;
        t=t.toLowerCase(Locale.ROOT);
        return t.codePointCount(0,t.length())<=16?t:null;
    }
    private static List<String> rule(String source){
        if(source==null||source.length()>160)return List.of();
        var values=new LinkedHashSet<String>();
        for(String part:source.split(",",-1)){String t=tag(part);if(t==null)return List.of();values.add(t);}
        return values.size()>MAX_TAGS?List.of():List.copyOf(values);
    }
    public synchronized List<String> tags(Ref ref){var t=tags.get(ref);return t==null?List.of():List.copyOf(t);}
    public synchronized boolean setTag(Ref ref,String value,boolean on){
        String t=tag(value);if(ref==null||t==null)return false;
        var current=tags.get(ref);
        if(on){if(current==null){if(tags.size()>=MAX_TAGGED)return false;current=new LinkedHashSet<>();tags.put(ref,current);}
            if(current.contains(t))return true;if(current.size()>=MAX_TAGS)return false;current.add(t);
        }else{if(current==null||!current.remove(t))return false;if(current.isEmpty())tags.remove(ref);}
        extended=dirty=true;return true;
    }
    public synchronized List<Smart> smartCollections(){return List.copyOf(smart.values());}
    public synchronized UUID createSmart(String name,String definition){
        name=normalizedName(name);var tags=rule(definition);
        if(name==null||tags.isEmpty()||smart.size()>=MAX_SMART||duplicateName(name,null))return null;
        UUID id;do{id=UUID.randomUUID();}while(!validId(id)||smart.containsKey(id)||collections.containsKey(id));
        smart.put(id,new Smart(id,name,tags));extended=dirty=true;return id;
    }
    public synchronized boolean updateSmart(UUID id,String name,String definition){
        name=normalizedName(name);var tags=rule(definition);
        if(!smart.containsKey(id)||name==null||tags.isEmpty()||duplicateName(name,id))return false;
        smart.put(id,new Smart(id,name,tags));extended=dirty=true;return true;
    }
    public synchronized boolean deleteSmart(UUID id){if(smart.remove(id)==null)return false;extended=dirty=true;return true;}
    public synchronized List<Ref> smartItems(UUID id){
        var collection=smart.get(id);if(collection==null)return List.of();
        return matchingTags(collection.tags());
    }
    public synchronized List<Ref> taggedItems(String definition){return matchingTags(rule(definition));}
    private List<Ref> matchingTags(List<String> values){
        if(values.isEmpty())return List.of();
        return tags.entrySet().stream().filter(e->e.getValue().containsAll(values)).map(Map.Entry::getKey).toList();
    }
    private void loadExtended(JsonObject root){
        for(var row:root.getAsJsonArray("tags")){
            if(tags.size()>=MAX_TAGGED)break;if(!row.isJsonObject())continue;var obj=row.getAsJsonObject();
            UUID id=uuid(obj.get("asset"));String kind=string(obj.get("kind"));if(id==null||kind==null)continue;
            Kind type;try{type=Kind.valueOf(kind);}catch(IllegalArgumentException invalid){continue;}
            var values=new LinkedHashSet<String>();var a=obj.get("tags");if(a==null||!a.isJsonArray())continue;
            for(var value:a.getAsJsonArray()){String t=tag(string(value));if(t!=null)values.add(t);if(values.size()==MAX_TAGS)break;}
            if(!values.isEmpty())tags.putIfAbsent(new Ref(id,type),values);
        }
        for(var row:root.getAsJsonArray("smart")){
            if(smart.size()>=MAX_SMART)break;if(!row.isJsonObject())continue;var obj=row.getAsJsonObject();
            UUID id=uuid(obj.get("id"));String name=normalizedName(string(obj.get("name")));var values=rule(string(obj.get("rule")));
            if(id==null||name==null||values.isEmpty()||collections.containsKey(id)||smart.containsKey(id)||duplicateName(name,null))continue;
            smart.put(id,new Smart(id,name,values));
        }
        var marks=root.get("bookmarks");
        if(marks!=null&&marks.isJsonArray())for(var row:marks.getAsJsonArray()){
            if(bookmarks.size()>=MAX_BOOKMARKS)break;if(!row.isJsonObject())continue;var obj=row.getAsJsonObject();
            UUID id=uuid(obj.get("id")),video=uuid(obj.get("video"));String label=bookmarkLabel(string(obj.get("label")));
            long ms=bookmarkPosition(obj.get("ms"));if(id==null||video==null||label==null||ms<0||bookmarks.containsKey(id)||bookmarks.values().stream().filter(m->m.video().equals(video)).count()>=MAX_PER_VIDEO)continue;
            bookmarks.put(id,new Bookmark(id,video,label,ms));bookmarkSchema=true;
        }
    }

    private static String bookmarkLabel(String value){String n=normalizedName(value);return n!=null&&n.codePointCount(0,n.length())<=32?n:null;}
    private static long bookmarkPosition(JsonElement value){
        if(value==null||!value.isJsonPrimitive()||!value.getAsJsonPrimitive().isNumber())return -1;
        String raw=value.getAsString();if(!raw.matches("[0-9]{1,11}"))return -1;
        try{long ms=Long.parseLong(raw);return ms<=MAX_POSITION?ms:-1;}catch(NumberFormatException invalid){return -1;}
    }
    private static boolean validDuration(long d){return d>0&&d<=MAX_POSITION;}
    public synchronized UUID createBookmark(Ref video,String label,long position,long duration){
        label=bookmarkLabel(label);
        if(video==null||video.kind()!=Kind.VIDEO||label==null||!validDuration(duration)||position<0||position>=duration||bookmarks.size()>=MAX_BOOKMARKS||bookmarks.values().stream().filter(m->m.video().equals(video.id())).count()>=MAX_PER_VIDEO)return null;
        UUID id;do{id=UUID.randomUUID();}while(!validId(id)||bookmarks.containsKey(id));
        bookmarks.put(id,new Bookmark(id,video.id(),label,position));bookmarkSchema=extended=dirty=true;return id;
    }
    /** Unknown or changed duration never yields an apparently valid timestamp. */
    public synchronized List<Bookmark> bookmarks(Ref video,long duration){
        if(video==null||video.kind()!=Kind.VIDEO||!validDuration(duration))return List.of();
        return bookmarks.values().stream().filter(m->m.video().equals(video.id())&&m.positionMs()<duration).sorted(Comparator.comparingLong(Bookmark::positionMs).thenComparing(Bookmark::id)).toList();
    }
    public synchronized boolean deleteBookmark(Ref video,UUID id){
        var mark=bookmarks.get(id);if(video==null||video.kind()!=Kind.VIDEO||mark==null||!mark.video().equals(video.id()))return false;
        bookmarks.remove(id);bookmarkSchema=extended=dirty=true;return true;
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
        var root=new JsonObject();root.addProperty("version",bookmarkSchema?3:extended?2:1);
        var groups=new JsonArray();
        for(var pair:collections.entrySet()){
            var group=new JsonObject();group.addProperty("id",pair.getKey().toString());
            group.addProperty("name",pair.getValue().name);group.add("items",ids(pair.getValue().items));if(extended)group.add("audio",ids(pair.getValue().audio));groups.add(group);
        }
        root.add("collections",groups);root.add("favorites",ids(favorites));
        var resume=new JsonArray();
        for(var pair:positions.entrySet()){
            var item=new JsonObject();item.addProperty("asset",pair.getKey().toString());
            item.addProperty("positionMs",pair.getValue());resume.add(item);
        }
        root.add("resume",resume);
        if(extended){
            var tagRows=new JsonArray();for(var e:tags.entrySet()){
                var row=new JsonObject();row.addProperty("asset",e.getKey().id().toString());row.addProperty("kind",e.getKey().kind().name());
                var values=new JsonArray();e.getValue().forEach(values::add);row.add("tags",values);tagRows.add(row);
            }
            root.add("tags",tagRows);var groups2=new JsonArray();for(var v:smart.values()){
                var row=new JsonObject();row.addProperty("id",v.id().toString());row.addProperty("name",v.name());row.addProperty("rule",String.join(", ",v.tags()));groups2.add(row);
            }root.add("smart",groups2);
            if(bookmarkSchema){var marks=new JsonArray();for(var m:bookmarks.values()){
                var row=new JsonObject();row.addProperty("id",m.id().toString());row.addProperty("video",m.video().toString());row.addProperty("label",m.label());row.addProperty("ms",m.positionMs());marks.add(row);
            }root.add("bookmarks",marks);}
        }return root;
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
            if(data.length>(extended?MAX_JSON_BYTES:LEGACY_BYTES)||file.getParent()==null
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
