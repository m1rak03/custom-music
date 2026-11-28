package ru.custommusic.client;

import net.minecraft.client.sounds.AudioStream;
import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.*;
import java.util.*;
import java.util.function.*;

/** One decoder per source session, independent OpenAL readers, bounded two-second PCM history. */
public final class SharedAudioStreams<K> {
    @FunctionalInterface public interface Factory { AudioStream open(IntSupplier bass,BooleanSupplier cancelled)throws IOException; }
    private final Map<K,Session> sessions=new HashMap<>();
    public AudioStream acquire(K key,int bass,Factory factory)throws IOException{
        Session session;
        synchronized(sessions){if(!sessions.containsKey(key)&&sessions.size()>=ru.custommusic.MediaLimitsConfig.value(ru.custommusic.MediaLimitsConfig.AUDIO))throw new IOException("Audio decoder limit reached");session=sessions.computeIfAbsent(key,k->new Session(factory,bass));session.references++;session.bass=bass;}
        try{return session.reader(()->release(key,session));}catch(IOException|RuntimeException ex){release(key,session);throw ex;}
    }
    public void bass(K key,int value){synchronized(sessions){Session s=sessions.get(key);if(s!=null)s.bass=value;}}
    public String error(K key){synchronized(sessions){Session s=sessions.get(key);if(s==null)return "";if(s.failure!=null)return Objects.toString(s.failure.getMessage(),"Audio stream failed");return AudioDecoderBudget.unwrap(s.decoder) instanceof LiveRadioStream live?live.error:"";}}
    public int size(){synchronized(sessions){return sessions.size();}}
    public void clear(){List<Session> old;synchronized(sessions){old=new ArrayList<>(sessions.values());sessions.clear();}old.forEach(Session::close);}
    private void release(K key,Session s){boolean close;synchronized(sessions){close=--s.references==0;if(close)sessions.remove(key,s);}if(close)s.close();}
    private static final class Session {
        private final Factory factory;
        private volatile AudioStream decoder;
        private AudioFormat format;
        private volatile boolean closed;
        private volatile int bass;
        private int references;
        private long base,end,clock;
        private boolean eof;
        private volatile IOException failure;
        private final ArrayDeque<Chunk> history=new ArrayDeque<>();
        private record Chunk(long start,byte[] bytes){}
        Session(Factory factory,int bass){this.factory=factory;this.bass=bass;}
        synchronized AudioStream reader(Runnable release)throws IOException{
            if(closed)throw new IOException("Audio session closed");
            if(failure!=null)throw failure;
            if(decoder==null){try{decoder=AudioDecoderBudget.open(()->factory.open(()->bass,()->closed));format=decoder.getFormat();if(format.getChannels()!=1||format.getSampleSizeInBits()!=16||format.isBigEndian())throw new IOException("Expected mono PCM16 LE");}catch(IOException ex){failure=ex;close();throw ex;}}
            long cursor=clock==0?base:Math.clamp(((System.nanoTime()-clock)*(long)format.getFrameRate()/1_000_000_000L)*2,base,end);
            return new AudioStream(){
                private long offset=cursor;
                private boolean released;
                public AudioFormat getFormat(){return format;}
                public ByteBuffer read(int requested)throws IOException{
                    synchronized(Session.this){
                        if(released||closed)return null;
                        if(failure!=null)throw failure;
                        if(clock==0)clock=System.nanoTime();
                        offset=Math.max(offset,base);
                        int size=Math.min(8192,Math.max(2,requested&~1));
                        ByteBuffer output=ByteBuffer.allocateDirect(size).order(ByteOrder.LITTLE_ENDIAN);
                        while(output.hasRemaining()){
                            if(offset>=end){
                                if(eof)break;
                                ByteBuffer pcm;
                                try{pcm=decoder.read(8192);}catch(IOException ex){failure=ex;throw ex;}
                                if(pcm==null||!pcm.hasRemaining()){eof=true;break;}
                                byte[] bytes=new byte[pcm.remaining()];pcm.get(bytes);history.add(new Chunk(end,bytes));end+=bytes.length;
                                long limit=(long)format.getFrameRate()*4;
                                while(history.size()>1&&end-history.peekFirst().start>limit)history.removeFirst();
                                base=history.peekFirst().start;offset=Math.max(offset,base);
                            }
                            boolean found=false;
                            for(Chunk chunk:history)if(offset>=chunk.start&&offset<chunk.start+chunk.bytes.length){int from=(int)(offset-chunk.start),n=Math.min(output.remaining(),chunk.bytes.length-from);output.put(chunk.bytes,from,n);offset+=n;found=true;break;}
                            if(!found)break;
                        }
                        return output.position()==0?null:output.flip();
                    }
                }
                public void close(){synchronized(Session.this){if(released)return;released=true;}release.run();}
            };
        }
        void close(){closed=true;synchronized(this){history.clear();AudioStream opened=decoder;decoder=null;if(opened!=null)try{opened.close();}catch(IOException ignored){}}}
    }
}
