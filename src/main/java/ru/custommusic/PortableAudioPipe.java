package ru.custommusic;
import java.io.*;import java.util.*;
/** Single decoder input, bounded in memory to three network slices. Never leaves a media cache. */
public final class PortableAudioPipe extends InputStream {
    private static final int BUFFER_LIMIT=3*PortablePlayerPolicy.CHUNK;
    private final int end;
    private int next,used,cursor;
    private boolean closed;
    private final Deque<byte[]> data=new ArrayDeque<>();
    public PortableAudioPipe(int start,int end){if(start<0||end<=start||end>64*1024*1024)throw new IllegalArgumentException();next=start;this.end=end;}
    public synchronized int wanted(){return !closed&&data.size()<3&&next<end&&used+Math.min(PortablePlayerPolicy.CHUNK,end-next)<=BUFFER_LIMIT?next:-1;}
    public synchronized boolean accept(int offset,byte[] slice){
        if(offset!=next||wanted()<0||slice.length<1||slice.length>Math.min(PortablePlayerPolicy.CHUNK,end-next))return false;
        data.addLast(slice);next+=slice.length;used+=slice.length;notifyAll();return true;
    }
    public synchronized boolean ready(){return used>0&&!closed;}
    @Override public int read()throws IOException{byte[] one=new byte[1];return read(one,0,1)<0?-1:one[0]&255;}
    @Override public synchronized int read(byte[] b,int at,int count)throws IOException{
        Objects.checkFromIndexSize(at,count,b.length);if(count==0)return 0;
        long deadline=System.nanoTime()+8_000_000_000L;
        while(data.isEmpty()&&!closed&&next<end){
            if(System.nanoTime()>=deadline)throw new IOException("Playback stream timed out");
            try{wait(400);}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new InterruptedIOException();}
        }
        if(closed)throw new IOException("Playback session closed");if(data.isEmpty())return -1;
        byte[] first=data.getFirst();int n=Math.min(count,first.length-cursor);System.arraycopy(first,cursor,b,at,n);used-=n;cursor+=n;
        if(cursor==first.length){data.removeFirst();cursor=0;}return n;
    }
    @Override public synchronized void close(){closed=true;data.clear();cursor=used=0;notifyAll();}
}
