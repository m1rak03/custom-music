package ru.custommusic.media;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.*;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

/** The cancellation gate is checked after the final byte, before publication. */
class PublishedMediaCommitTest {
    @TempDir Path root;

    @Test void cancelledAtCommitDoesNotPublishAndReleasesQuota()throws Exception {
        var store=new PublishedMediaStore(root.resolve("published"));
        var owner=UUID.randomUUID();
        for(int i=0;i<PublishedMediaStore.MAX_OWNER_FILES-1;i++)
            store.publish(owner,"item"+i+".mp4",1,new ByteArrayInputStream(new byte[]{1}));
        var calls=new AtomicInteger();
        assertThrows(IOException.class,()->store.publish(owner,"cancelled.mp4",1,
            new ByteArrayInputStream(new byte[]{2}),()->{calls.incrementAndGet();return false;}));
        assertEquals(1,calls.get());
        assertEquals(PublishedMediaStore.MAX_OWNER_FILES-1,store.count());
        assertFalse(store.owned(owner).stream().anyMatch(i->i.title().equals("cancelled.mp4")));
        try(var files=Files.list(store.directory())){
            assertEquals(PublishedMediaStore.MAX_OWNER_FILES,files.count(),"63 committed files and the index only");
        }
        assertNotNull(store.publish(owner,"replacement.mp4",1,new ByteArrayInputStream(new byte[]{3})));
        assertEquals(PublishedMediaStore.MAX_OWNER_FILES,new PublishedMediaStore(store.directory()).count());
    }

    @Test void noProgressInputDoesNotSpinOrLeaveTemporaryFile()throws Exception{
        var store=new PublishedMediaStore(root.resolve("published"));
        InputStream broken=new InputStream(){
            int reads;
            @Override public int read(){throw new AssertionError("Expected bounded bulk read");}
            @Override public int read(byte[] b,int at,int len){
                if(++reads>1)throw new AssertionError("A zero-byte read must abort, not spin");
                return 0;
            }
        };
        assertThrows(IOException.class,()->store.publish(UUID.randomUUID(),"zero.mp4",1,broken));
        assertEquals(0,store.count());
        try(var files=Files.list(store.directory())){assertEquals(0,files.count());}
    }
}
