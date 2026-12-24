package ru.custommusic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.media.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;

/** Synthetic bytes only; tests real store and JDK HTTP server on loopback. */
class MediaTransportStabilityTest {
    @TempDir Path root;

    @Test void slowCopyDoesNotBlockMetadataAndReservesOwnerQuota() throws Exception {
        var store = new PublishedMediaStore(root.resolve("published"));
        var owner = UUID.randomUUID();
        for (int i=0; i<PublishedMediaStore.MAX_OWNER_FILES-1; i++)
            store.publish(owner,"item"+i+".mp4",1,new ByteArrayInputStream(new byte[]{1}));
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        InputStream input = new InputStream() {
            boolean read;
            @Override public int read() throws IOException {
                if (read) return -1;
                entered.countDown();
                try { if (!release.await(10,TimeUnit.SECONDS)) throw new IOException("test timed out"); }
                catch (InterruptedException ex) { Thread.currentThread().interrupt(); throw new IOException(ex); }
                read=true; return 7;
            }
            @Override public int read(byte[] b,int offset,int length) throws IOException {
                int value=read();if(value<0)return -1;b[offset]=(byte)value;return 1;
            }
        };
        var pool=Executors.newFixedThreadPool(3);
        try {
            var pending=pool.submit(()->store.publish(owner,"pending.mp4",1,input));
            try {
                assertTrue(entered.await(3,TimeUnit.SECONDS));
                assertEquals(PublishedMediaStore.MAX_OWNER_FILES-1,
                    pool.submit(()->store.owned(owner).size()).get(2,TimeUnit.SECONDS),
                    "A slow HTTP body must not hold the game-facing store monitor");
                pool.submit(()->{
                    assertThrows(IOException.class,()->store.publish(owner,"overflow.mp4",1,new ByteArrayInputStream(new byte[]{8})));
                }).get(2,TimeUnit.SECONDS);
                var other=pool.submit(()->store.publish(UUID.randomUUID(),"other.mp4",1,new ByteArrayInputStream(new byte[]{9})));
                assertNotNull(other.get(2,TimeUnit.SECONDS));
            } finally {release.countDown();}
            assertNotNull(pending.get(4,TimeUnit.SECONDS));
            assertEquals(PublishedMediaStore.MAX_OWNER_FILES,store.owned(owner).size());
        } finally {release.countDown();pool.shutdownNow();}
    }

    @Test void validLargeUtf8IndexSurvivesRestart() throws Exception {
        Path folder=Files.createDirectory(root.resolve("published"));
        String title="界".repeat(76)+".mp4";
        String encoded=Base64.getUrlEncoder().withoutPadding().encodeToString(title.getBytes(StandardCharsets.UTF_8));
        StringBuilder index=new StringBuilder();UUID owner=null;
        int count=720;
        for(int i=0;i<count;i++){
            if(i%PublishedMediaStore.MAX_OWNER_FILES==0)owner=UUID.randomUUID();
            UUID id=UUID.randomUUID();Files.write(folder.resolve(id+".mp4"),new byte[]{1});
            index.append(id).append('\t').append(owner).append("\t1\t.mp4\t").append(encoded).append("\t0\n");
        }
        Path manifest=folder.resolve("index.tsv");Files.writeString(manifest,index);
        assertTrue(Files.size(manifest)>256*1024);
        var reopened=new PublishedMediaStore(folder);
        assertEquals(count,reopened.count());
        reopened.publish(UUID.randomUUID(),"fresh.webm",1,new ByteArrayInputStream(new byte[]{2}));
        assertEquals(count+1,new PublishedMediaStore(folder).count());
    }

    private MediaStreamServer.Settings settings(){
        return new MediaStreamServer.Settings("127.0.0.1",0,"http://127.0.0.1:0",4,2,8*1024*1024,false);
    }
    private static Socket stalled(String url) throws IOException {
        URI endpoint=URI.create(url);
        var socket=new Socket();
        socket.connect(new InetSocketAddress("127.0.0.1",endpoint.getPort()),2000);
        socket.setSoTimeout(5000);
        try {
            var output=socket.getOutputStream();
            output.write(("PUT "+endpoint.getRawPath()+" HTTP/1.1\r\nHost: 127.0.0.1:"+endpoint.getPort()+
                "\r\nContent-Length: 8\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            output.write(1);output.flush();
            return socket;
        }catch(IOException ex){socket.close();throw ex;}
    }
    private static long parts(PublishedMediaStore store)throws IOException {
        try(var files=Files.list(store.directory())){
            return files.filter(p->p.getFileName().toString().endsWith(".part")).count();
        }
    }
    private static void waitParts(PublishedMediaStore store,long expected)throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);
        while(parts(store)!=expected&&System.nanoTime()<deadline)Thread.sleep(20);
        assertEquals(expected,parts(store),"Temporary upload should be cleaned within four seconds");
    }

    private static void waitReceived(PublishedMediaStore store,long expected)throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(4), found;
        do {
            try(var files=Files.list(store.directory())){
                found=0;
                for(Path file:files.toList())if(file.getFileName().toString().endsWith(".part")&&Files.size(file)>0)found++;
            }
            if(found==expected)return;
            Thread.sleep(20);
        }while(System.nanoTime()<deadline);
        assertEquals(expected,found,"Wait for the first actual bytes before advancing the synthetic clock");
    }

    @Test void logoutAbortsAStalledUploadAndAnotherCanSucceed()throws Exception {
        var store=new PublishedMediaStore(root.resolve("published"));var owner=UUID.randomUUID();
        try(var service=new MediaStreamServer(settings(),Map.of(),null,System::currentTimeMillis,store)){
            try(var first=stalled(service.uploadLease(owner,"stalled-one.mp4",8));
                var second=stalled(service.uploadLease(owner,"stalled-two.mp4",8))){
                waitReceived(store,2);
                service.revokeUploads(owner);
                waitParts(store,0);
                assertEquals(0,store.count());
                try(var http=HttpClient.newHttpClient()){
                    String fresh=service.uploadLease(owner,"fresh.webm",1);
                    var response=http.send(HttpRequest.newBuilder(URI.create(fresh)).timeout(Duration.ofSeconds(5))
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(new byte[]{2})).build(),HttpResponse.BodyHandlers.ofString());
                    assertEquals(201,response.statusCode());
                    assertEquals(1,store.count());
                }
            }
        }
        assertEquals(1,new PublishedMediaStore(store.directory()).count());
    }

    @Test void idleUploadLeaseTimesOutWithoutDataOrTemporaryFile()throws Exception {
        var store=new PublishedMediaStore(root.resolve("published"));var owner=UUID.randomUUID();
        var clock=new AtomicLong(1000);
        try(var service=new MediaStreamServer(settings(),Map.of(),null,clock::get,store)){
            try(var socket=stalled(service.uploadLease(owner,"stalled.mp4",8))){
                waitReceived(store,1);
                clock.addAndGet(31_000);
                waitParts(store,0);
                assertEquals(0,store.count());
                assertTrue(service.catalog().isEmpty());
            }
        }
    }

    private static int status(HttpClient client,String url,String... ranges)throws Exception{
        var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5));
        for(String range:ranges)request.header("Range",range);
        return client.send(request.GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test void revokeViewerTakesAwayAllItsDevicesButNotAnotherViewer()throws Exception{
        Path file=Files.write(root.resolve("sample.mp4"),new byte[]{1,2,3,4});
        UUID asset=UUID.randomUUID(),first=UUID.randomUUID(),second=UUID.randomUUID(),device=UUID.randomUUID();
        var viewers=new HashSet<>(Set.of(first,second));
        var entry=new MediaCatalog.Entry(asset,"Synthetic",file,false,viewers);
        viewers.clear(); // Catalog snapshots own their ACL rather than sharing a mutable set.
        assertTrue(entry.allowed(first,false));assertTrue(entry.allowed(second,false));
        try(var service=new MediaStreamServer(settings(),Map.of(asset,entry),null,System::currentTimeMillis);
            var client=HttpClient.newHttpClient()){
            String a=service.grant(asset,first,device,false),a2=service.grant(asset,first,UUID.randomUUID(),false);
            String b=service.grant(asset,second,device,false);
            assertEquals(206,status(client,a,"bytes=0-1"));
            assertEquals(206,status(client,a2,"bytes=0-1"));
            assertEquals(206,status(client,b,"bytes=0-1"));
            assertEquals(416,status(client,b,"bytes=0-1","bytes=2-3"));
            service.revokeViewer(first);
            assertEquals(403,status(client,a));assertEquals(403,status(client,a2));
            assertEquals(206,status(client,b,"bytes=0-1"));
        }
    }

    @Test void stalledRejectedRequestCannotKeepWorkerForever()throws Exception{
        var store=new PublishedMediaStore(root.resolve("published"));
        var clock=new AtomicLong(1000);
        try(var service=new MediaStreamServer(settings(),Map.of(),null,clock::get,store)){
            try(var socket=stalled("http://127.0.0.1:"+service.port()+"/upload/"+"0".repeat(64))){
                var reader=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.US_ASCII));
                assertTrue(reader.readLine().contains("403"));
                String line;while((line=reader.readLine())!=null&&!line.isEmpty()){}
                clock.addAndGet(31_000);
                assertEquals(-1,reader.read(),"The idle timer must close a request stalled draining a rejected body");
                assertTrue(store.entries().isEmpty());
            }
        }
    }
}
