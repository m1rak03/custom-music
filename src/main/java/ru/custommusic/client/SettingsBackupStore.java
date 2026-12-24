package ru.custommusic.client;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Two fixed local files; strict versioned schema, bounded reads, atomic same-directory writes. */
final class SettingsBackupStore {
    static final int MAX_BYTES=4096,SCHEMA=1;
    enum Slot {
        BACKUP("backup.json"),PREVIOUS("previous.json");
        final String file;
        Slot(String file){this.file=file;}
    }
    enum State {MISSING,VALID,INVALID,UNAVAILABLE}
    record ReadResult(State state,ClientSettingsSnapshot settings){}
    private static final Set<String> KEYS=Set.of("schema","menuScale","videoDecoders","audioDecoders","outputs",
        "browserSurfaces","textureWidth","textureHeight");
    private final Path folder;
    SettingsBackupStore(Path folder){this.folder=folder;}
    ReadResult read(Slot slot){
        try{
            if(Files.notExists(folder,LinkOption.NOFOLLOW_LINKS))return new ReadResult(State.MISSING,null);
            if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))return new ReadResult(State.INVALID,null);
            Path path=folder.resolve(slot.file);
            BasicFileAttributes attributes;
            try{attributes=Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);}
            catch(NoSuchFileException missing){return new ReadResult(State.MISSING,null);}
            if(!attributes.isRegularFile()||attributes.size()<1||attributes.size()>MAX_BYTES)
                return new ReadResult(State.INVALID,null);
            byte[] bytes;
            try(var in=Files.newInputStream(path,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){bytes=in.readNBytes(MAX_BYTES+1);}
            if(bytes.length==0||bytes.length>MAX_BYTES)return new ReadResult(State.INVALID,null);
            try{
                String json=StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
                return new ReadResult(State.VALID,decode(json));
            }catch(IOException|RuntimeException invalid){return new ReadResult(State.INVALID,null);}
        }catch(IOException|SecurityException failure){return new ReadResult(State.UNAVAILABLE,null);}
    }
    void write(Slot slot,ClientSettingsSnapshot snapshot)throws IOException{
        Files.createDirectories(folder);
        if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))throw new IOException("Backup directory is not a real directory");
        Path target=folder.resolve(slot.file);
        if(Files.exists(target,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(target,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Backup target is not a regular file");
        Path temp=Files.createTempFile(folder,"settings-",".tmp");
        try{
            Files.writeString(temp,encode(snapshot),StandardCharsets.UTF_8,StandardOpenOption.TRUNCATE_EXISTING);
            // Do not fall back to a non-atomic overwrite of a valid existing backup.
            Files.move(temp,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(temp);}
    }
    private static String encode(ClientSettingsSnapshot s){
        return "{\"schema\":"+SCHEMA+",\"menuScale\":"+s.menuScale()+",\"videoDecoders\":"+s.videoDecoders()
            +",\"audioDecoders\":"+s.audioDecoders()+",\"outputs\":"+s.outputs()+",\"browserSurfaces\":"+s.browserSurfaces()
            +",\"textureWidth\":"+s.textureWidth()+",\"textureHeight\":"+s.textureHeight()+"}\n";
    }
    private static ClientSettingsSnapshot decode(String text)throws IOException{
        Map<String,Integer> values=new HashMap<>();
        try(var reader=new JsonReader(new StringReader(text))){
            reader.setLenient(false);
            reader.beginObject();
            while(reader.hasNext()){
                String key=reader.nextName();
                if(!KEYS.contains(key)||values.containsKey(key)||reader.peek()!=JsonToken.NUMBER)throw new IOException("Unexpected setting");
                String value=reader.nextString();
                if(!value.matches("(0|[1-9][0-9]{0,3})"))throw new IOException("Setting must be an integer");
                values.put(key,Integer.parseInt(value));
            }
            reader.endObject();
            if(reader.peek()!=JsonToken.END_DOCUMENT||!values.keySet().equals(KEYS)||values.get("schema")!=SCHEMA)
                throw new IOException("Unsupported settings schema");
        }
        return new ClientSettingsSnapshot(values.get("menuScale"),values.get("videoDecoders"),values.get("audioDecoders"),
            values.get("outputs"),values.get("browserSurfaces"),values.get("textureWidth"),values.get("textureHeight"));
    }
}
