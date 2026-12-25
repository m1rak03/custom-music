package ru.custommusic.client;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Local notes only; bounded, atomic replacement and no arbitrary paths. */
public final class PortableNoteStore {
    public static final int MAX_CHARS=512;
    private static final long MAX_BYTES=2048;
    private final Path dir,note;
    public PortableNoteStore(Path path)throws IOException{
        Files.createDirectories(path);
        if(Files.isSymbolicLink(path)||!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid note directory");
        dir=path.toRealPath();note=dir.resolve("note.txt");
    }
    public String read()throws IOException{
        if(!Files.exists(note,LinkOption.NOFOLLOW_LINKS))return "";
        if(!Files.isRegularFile(note,LinkOption.NOFOLLOW_LINKS)||Files.size(note)>MAX_BYTES)throw new IOException("Invalid note");
        String text=Files.readString(note,StandardCharsets.UTF_8);if(text.length()>MAX_CHARS)throw new IOException("Invalid note size");
        return text;
    }
    public void save(String value)throws IOException{
        if(value==null||value.length()>MAX_CHARS||value.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)throw new IllegalArgumentException("Note size");
        if(Files.exists(note,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(note,LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid note");
        Path temp=Files.createTempFile(dir,".note-",".tmp");
        try{
            Files.writeString(temp,value,StandardCharsets.UTF_8,StandardOpenOption.TRUNCATE_EXISTING);
            try{Files.move(temp,note,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException ex){Files.move(temp,note,StandardCopyOption.REPLACE_EXISTING);}
        }finally{Files.deleteIfExists(temp);}
    }
}
