package ru.custommusic.client;

import net.minecraft.client.sounds.AudioStream;
import javax.sound.sampled.AudioFormat;
import java.io.*;
import java.net.*;
import java.nio.*;
import java.util.concurrent.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.*;

/** Bounded asynchronous MP3 broadcast: network stalls never block Minecraft's OpenAL executor. */
public final class LiveRadioStream implements AudioStream {
    private static final ExecutorService CLOSER=Executors.newFixedThreadPool(2,r->{Thread t=new Thread(r,"CustomMusic radio cleanup");t.setDaemon(true);return t;});
    private static final Map<String,Status> STATES=new LinkedHashMap<>(16,.75f,true);
    private static final class Status {int active;long seen;String message=ru.custommusic.Texts.tr("legacy.custommusic.m100");}
    private static synchronized Status state(String url) {
        long now=System.currentTimeMillis();
        STATES.entrySet().removeIf(entry->entry.getValue().active==0&&now-entry.getValue().seen>600000);
        Status result=STATES.computeIfAbsent(url,key->new Status());result.seen=now;
        while(STATES.size()>64){String remove=null;for(var entry:STATES.entrySet())if(entry.getValue().active==0&&!entry.getKey().equals(url)){remove=entry.getKey();break;}if(remove==null)remove=STATES.keySet().iterator().next();STATES.remove(remove);}
        return result;
    }
    public static synchronized String status(String url){Status status=STATES.get(url);return status==null?"":ru.custommusic.Texts.resolve(status.message);}
    private static synchronized void connecting(String url){Status state=state(url);if(state.active==0)state.message=ru.custommusic.Texts.tr("legacy.custommusic.m100");}
    private static synchronized void connected(String url){Status state=state(url);state.active++;state.message=ru.custommusic.Texts.tr("legacy.custommusic.m101");}
    private static synchronized void failed(String url,String error){Status state=state(url);if(state.active==0)state.message=error;}
    private static synchronized void ended(String url,String error){Status state=state(url);state.active=Math.max(0,state.active-1);state.message=state.active>0?ru.custommusic.Texts.tr("legacy.custommusic.m101"):error.isEmpty()?ru.custommusic.Texts.tr("legacy.custommusic.m102"):error;}
    private final Mp3AudioStream decoder;
    private final HttpURLConnection connection;
    private final BooleanSupplier cancelled;
    private final ArrayBlockingQueue<ByteBuffer> pcm=new ArrayBlockingQueue<>(12);
    private final Thread worker;
    private final String statusKey;
    private final AtomicBoolean released=new AtomicBoolean();
    private volatile boolean closed,eof;
    public volatile String error="";
    private LiveRadioStream(String statusKey,HttpURLConnection connection,InputStream input,IntSupplier bass,BooleanSupplier cancelled) throws IOException {
        this.statusKey=statusKey;this.connection=connection;this.cancelled=cancelled;
        decoder=new Mp3AudioStream(input,bass,()->closed||cancelled.getAsBoolean());
        connected(statusKey);
        worker=new Thread(this::pump,"CustomMusic broadcast");worker.setDaemon(true);worker.start();
    }
    public static boolean basicUrl(String value) {
        try {URI uri=URI.create(value);return value.length()<=256 && uri.getHost()!=null && uri.getUserInfo()==null && ("http".equalsIgnoreCase(uri.getScheme())||"https".equalsIgnoreCase(uri.getScheme()));}
        catch(Exception ex){return false;}
    }
    /** Resolves and rejects local/private addresses before every connection, including redirects. */
    public static URL validatePublicUrl(String value) throws IOException {
        if(!basicUrl(value))throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m103"));
        URI uri=URI.create(value);
        for(InetAddress address:InetAddress.getAllByName(uri.getHost()))if(!publicAddress(address))throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m104"));
        return uri.toURL();
    }
    static boolean publicAddress(InetAddress address) {
        if(address.isAnyLocalAddress()||address.isLoopbackAddress()||address.isLinkLocalAddress()||address.isSiteLocalAddress()||address.isMulticastAddress())return false;
        byte[] b=address.getAddress();int first=b[0]&255;
        if(b.length==4) {
            int second=b[1]&255;
            return first!=0&&first!=127&&first<224&&!(first==100&&second>=64&&second<=127)
                &&!(first==169&&second==254)&&!(first==192&&second==0)&&!(first==198&&(second==18||second==19));
        }
        // Public global-unicast IPv6 only. This excludes ULA, mapped IPv4, multicast and local ranges.
        return b.length==16&&(first&0xe0)==0x20;
    }
    public static LiveRadioStream open(String url,IntSupplier bass,BooleanSupplier cancelled) throws IOException {
        String statusKey=url;connecting(statusKey);
        HttpURLConnection connection=null;
        try {
            for(int redirects=0;redirects<=5;redirects++) {
                if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException(ru.custommusic.Texts.tr("legacy.custommusic.m105"));
                URL target=validatePublicUrl(url);
                connection=(HttpURLConnection)target.openConnection();connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(8000);connection.setReadTimeout(10000);
                connection.setRequestProperty("User-Agent","CustomMusic/1.3.0");connection.setRequestProperty("Icy-MetaData","1");connection.setRequestProperty("Accept","audio/mpeg, audio/mp3, application/octet-stream");
                int status=connection.getResponseCode();
                if(status>=300&&status<400) {
                    String location=connection.getHeaderField("Location");connection.disconnect();
                    if(location==null)throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m106"));
                    url=target.toURI().resolve(location).toString();continue;
                }
                if(status!=200)throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m107")+status);
                String type=connection.getContentType();
                if(type!=null && (type.contains("text/")||type.contains("mpegurl")||type.contains("aac")))throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m108"));
                InputStream input=new BufferedInputStream(connection.getInputStream(),16384);
                int interval=connection.getHeaderFieldInt("icy-metaint",0);
                if(interval>0)input=new IcyInputStream(input,interval,null);
                if(cancelled.getAsBoolean()){connection.disconnect();input.close();throw new InterruptedIOException(ru.custommusic.Texts.tr("legacy.custommusic.m105"));}
                return new LiveRadioStream(statusKey,connection,input,bass,cancelled);
            }
            throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m109"));
        }catch(Exception ex){if(connection!=null)connection.disconnect();failed(statusKey,friendlyError(ex));if(ex instanceof IOException io)throw io;throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m111"),ex);}
    }
    static String friendlyError(Exception e){
        if(e instanceof java.net.SocketTimeoutException || e instanceof java.net.http.HttpTimeoutException)
            return net.minecraft.network.chat.Component.translatable("radio.custommusic.error_timeout").getString();
        if(e instanceof java.net.UnknownHostException || e instanceof java.net.NoRouteToHostException)
            return net.minecraft.network.chat.Component.translatable("radio.custommusic.error_dns").getString();
        if(e instanceof java.io.InterruptedIOException)return net.minecraft.network.chat.Component.translatable("radio.custommusic.error_interrupted").getString();
        if(e instanceof java.io.IOException)return net.minecraft.network.chat.Component.translatable("radio.custommusic.error_connection").getString();
        return net.minecraft.network.chat.Component.translatable("radio.custommusic.error_decode").getString();
    }
    private void pump() {
        try {
            while(!closed&&!cancelled.getAsBoolean()) {
                ByteBuffer buffer=decoder.read(8192);if(buffer==null){eof=true;return;}
                while(!closed&&!cancelled.getAsBoolean()&&!pcm.offer(buffer,200,TimeUnit.MILLISECONDS)){}
            }
        }catch(InterruptedException ex){Thread.currentThread().interrupt();}
        catch(Exception ex){if(!closed)error=friendlyError(ex);}
        finally {eof=true;if(released.compareAndSet(false,true))ended(statusKey,error);connection.disconnect();try{decoder.close();}catch(IOException ignored){}}
    }
    @Override public AudioFormat getFormat(){return decoder.getFormat();}
    @Override public ByteBuffer read(int requested) throws IOException {
        if(closed||cancelled.getAsBoolean())return null;
        ByteBuffer buffer=pcm.poll();if(buffer!=null)return buffer;
        if(eof){if(!error.isEmpty())throw new IOException(error);return null;}
        // Brief silence keeps OpenAL alive while a bounded network queue catches up.
        return ByteBuffer.allocateDirect(2048).order(ByteOrder.LITTLE_ENDIAN);
    }
    @Override public void close() {
        if(closed)return;closed=true;if(released.compareAndSet(false,true))ended(statusKey,error);pcm.clear();worker.interrupt();CLOSER.execute(connection::disconnect);
    }
}
