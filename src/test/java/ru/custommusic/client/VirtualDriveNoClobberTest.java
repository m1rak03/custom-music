package ru.custommusic.client;
import java.io.*;
import java.nio.file.*;
import java.lang.reflect.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class VirtualDriveNoClobberTest {
    @TempDir Path temp;
    @Test void successfulPublicationRemovesTemporaryFileAndKeepsOriginalName()throws Exception{
        var drive=new VirtualDrive(temp);drive.createText("","notes.txt","sample text");
        assertEquals("sample text",drive.readText("","notes.txt"));
        try(var files=Files.list(temp)){assertEquals(1,files.count());}
    }
    @Test void destinationAppearingDuringStreamingIsNeverReplaced() throws Exception {
        var drive=new VirtualDrive(temp);var existing=temp.resolve("notes.txt");
        var source=new InputStream(){boolean sent;
            @Override public int read(byte[] buf,int off,int length)throws IOException{
                if(sent)return -1;sent=true;
                Files.writeString(existing,"keep this existing user text",StandardOpenOption.CREATE_NEW);
                buf[off]='x';return 1;
            }
            @Override public int read()throws IOException{byte[] b=new byte[1];return read(b,0,1)<0?-1:b[0]&255;}
        };
        var store=VirtualDrive.class.getDeclaredMethod("store",String.class,String.class,InputStream.class,long.class);store.setAccessible(true);
        var failure=assertThrows(InvocationTargetException.class,()->store.invoke(drive,"","notes.txt",source,1L),"A destination created while source streamed must reject publication");
        assertInstanceOf(FileAlreadyExistsException.class,failure.getCause());
        assertEquals("keep this existing user text",Files.readString(existing));
        try(var files=Files.list(temp)){assertEquals(1,files.count(),"Exclusive temporary import must be cleaned");}
    }
}
