package ru.custommusic.client;
import ru.custommusic.AudioChannelRole;
import net.minecraft.client.sounds.AudioStream;
import java.nio.*;
import java.util.function.Supplier;
import javax.sound.sampled.AudioFormat;
/** Shared decoded stereo history; positional outputs select a real channel or a mono mix. */
public final class VideoPcm {
 public ru.custommusic.AudioChannelLayout layout(){return ru.custommusic.AudioChannelLayout.STEREO;}
 /** Diagnostic: retained sample storage, excluding small reader buffers. */
 synchronized int allocatedPcmBytes(){return left==null?0:(left.length+right.length)*Short.BYTES;}
 private short[] left,right; // PCM is allocated only if audio actually arrives.
 private long end,lastPacket,mediaTime=-1;private int rate=48000;public volatile long packets;
 public synchronized void append(int sampleRate,byte[] data){append(sampleRate,-1,data,false);}
 public synchronized void appendStereo(int sampleRate,long presentationMs,byte[] data){append(sampleRate,presentationMs,data,true);}
 private void append(int sampleRate,long presentationMs,byte[] data,boolean stereo){int stride=stereo?4:2;if(sampleRate<8000||sampleRate>96000||data.length>16384||data.length%stride!=0)return;if(rate!=sampleRate||presentationMs>=0&&mediaTime>=0&&(presentationMs<mediaTime-250||presentationMs>mediaTime+1000))end=0;rate=sampleRate;if(data.length>0&&left==null){left=new short[96000];right=new short[96000];}for(int i=0;i<data.length;i+=stride){short l=(short)((data[i]&255)|(data[i+1]<<8)),r=stereo?(short)((data[i+2]&255)|(data[i+3]<<8)):l;int at=(int)(end++%left.length);left[at]=l;right[at]=r;}if(presentationMs>=0)mediaTime=presentationMs;lastPacket=System.nanoTime();packets++;}
 public synchronized int peak(){int peak=0;if(left!=null)for(long i=Math.max(0,end-4096);i<end;i++){int p=(int)(i%left.length);peak=Math.max(peak,Math.max(Math.abs((int)left[p]),Math.abs((int)right[p])));}return peak;}
 public synchronized void reset(){end=0;lastPacket=0;mediaTime=-1;left=null;right=null;}
 public synchronized boolean active(){return lastPacket!=0&&System.nanoTime()-lastPacket<800_000_000L;}
 /** A paused or disconnected sound feed must not retain its old PCM ring forever. */
 public synchronized void reclaimIdle(){if(lastPacket!=0&&System.nanoTime()-lastPacket>5_000_000_000L)reset();}
 public synchronized AudioStream reader(){return reader(()->AudioChannelRole.MIX);}
 public synchronized AudioStream reader(Supplier<AudioChannelRole> role){int formatRate=rate;return new AudioStream(){long cursor=Math.max(0,end-rate/12);boolean closed;
  public AudioFormat getFormat(){return new AudioFormat(formatRate,16,1,true,false);}
  public ByteBuffer read(int requested){synchronized(VideoPcm.this){if(closed)return null;int count=Math.min(4096,Math.max(2,requested&~1));ByteBuffer out=ByteBuffer.allocateDirect(count).order(ByteOrder.LITTLE_ENDIAN);if(cursor>end||end-cursor>rate/8)cursor=Math.max(0,end-rate/12);if(left!=null)cursor=Math.max(cursor,Math.max(0,end-left.length));int n=left==null?0:(int)Math.min(count/2,end-cursor);var selected=role.get();for(int i=0;i<n;i++){int at=(int)(cursor++%left.length);out.putShort(selected.sample(left[at],right[at]));}while(out.hasRemaining())out.put((byte)0);return out.flip();}}
  public void close(){closed=true;}
 };}
}
