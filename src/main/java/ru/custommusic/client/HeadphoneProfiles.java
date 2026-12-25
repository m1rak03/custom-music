package ru.custommusic.client;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.text.Normalizer;
import java.util.*;

/** Personal headphone presets. The fixed local filename is independent of all display names. */
final class HeadphoneProfiles {
    static final int LIMIT=16, NAME_LIMIT=32;
    private static final int MAX_BYTES=32768;
    record Entry(String name,int volume,int bass){}
    private final Path file;
    private List<Entry> rows=List.of();
    private String selected="";
    private boolean writable=true;

    HeadphoneProfiles(Path file) {
        this.file=file.toAbsolutePath();
        if(Files.notExists(file))return;
        try(var stream=Files.newInputStream(file)) {
            byte[] bytes=stream.readNBytes(MAX_BYTES+1); if(bytes.length>MAX_BYTES)throw invalid();
            var root=JsonParser.parseString(new String(bytes,StandardCharsets.UTF_8)).getAsJsonObject();
            if(integer(root,"schema")!=1)throw invalid();
            var items=root.getAsJsonArray("profiles");if(items.size()>LIMIT)throw invalid();
            var loaded=new ArrayList<Entry>(); var names=new HashSet<String>();
            for(var item:items) {
                var obj=item.getAsJsonObject();
                var row=entry(string(obj,"name"),integer(obj,"volume"),integer(obj,"bass"));
                if(!names.add(key(row.name())))throw invalid(); loaded.add(row);
            }
            String active=string(root,"active");
            if(!active.isEmpty()&&loaded.stream().noneMatch(row->row.name().equals(active)))throw invalid();
            rows=List.copyOf(loaded);selected=active;
        } catch(IOException|RuntimeException e) { writable=false; }
    }
    List<Entry> rows(){return rows;}
    Entry active(){return rows.stream().filter(e->e.name().equals(selected)).findFirst().orElse(null);}
    boolean writable(){return writable;}
    static String cleanName(String name) {
        if(name==null)return "";
        String s=Normalizer.normalize(name.strip(),Normalizer.Form.NFC);
        if(s.isBlank()||s.codePointCount(0,s.length())>NAME_LIMIT||s.codePoints().anyMatch(c->
            c=='§'||Character.isISOControl(c)||Character.getType(c)==Character.FORMAT
            ||Character.getType(c)==Character.SURROGATE||Character.getType(c)==Character.LINE_SEPARATOR
            ||Character.getType(c)==Character.PARAGRAPH_SEPARATOR))return "";
        return s;
    }
    private static Entry entry(String name,int volume,int bass) throws IOException {
        String clean=cleanName(name);
        if(clean.isEmpty()||volume<0||volume>100||bass< -12||bass>12)throw invalid();
        return new Entry(clean,volume,bass);
    }
    private static String key(String s){return s.toLowerCase(Locale.ROOT);}
    private int index(String name) {
        String k=key(cleanName(name));
        for(int i=0;i<rows.size();i++)if(key(rows.get(i).name()).equals(k))return i;
        return -1;
    }
    void save(String name,int volume,int bass,boolean replace) throws IOException {
        Entry row=entry(name,volume,bass); int i=index(row.name());
        if(replace!=(i>=0)||i<0&&rows.size()>=LIMIT)throw invalid();
        var next=new ArrayList<>(rows);
        if(i<0)next.add(row); else next.set(i,new Entry(rows.get(i).name(),volume,bass));
        write(next,selected);
    }
    Entry select(String name) throws IOException {
        int i=index(name);if(i<0)throw invalid(); Entry e=rows.get(i);
        write(rows,e.name());return e;
    }
    void delete(String name) throws IOException {
        int i=index(name);if(i<0)throw invalid();
        var next=new ArrayList<>(rows);Entry old=next.remove(i);
        write(next,old.name().equals(selected)?"":selected);
    }
    private void write(List<Entry> next,String active) throws IOException {
        if(!writable)throw invalid();
        var root=new JsonObject();root.addProperty("schema",1);root.addProperty("active",active);
        var items=new JsonArray();
        for(Entry row:next){var obj=new JsonObject();obj.addProperty("name",row.name());obj.addProperty("volume",row.volume());obj.addProperty("bass",row.bass());items.add(obj);}
        root.add("profiles",items);
        Files.createDirectories(file.getParent());Path tmp=Files.createTempFile(file.getParent(),"profiles-",".tmp");
        try {
            Files.writeString(tmp,root.toString(),StandardCharsets.UTF_8);
            try {Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
        } finally {Files.deleteIfExists(tmp);}
        rows=List.copyOf(next);selected=active;
    }
    private static String string(JsonObject o,String k)throws IOException{
        var v=o.get(k);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isString())throw invalid();return v.getAsString();
    }
    private static int integer(JsonObject o,String k)throws IOException{
        var v=o.get(k);if(v==null||!v.isJsonPrimitive()||!v.getAsJsonPrimitive().isNumber()
            ||!v.getAsString().matches("-?(0|[1-9][0-9]{0,3})"))throw invalid();return v.getAsInt();
    }
    private static IOException invalid(){return new IOException("Invalid headphone preset or unsupported file");}
}
