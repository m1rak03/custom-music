package ru.custommusic.client;
import net.minecraft.client.sounds.AudioStream;
import java.io.IOException;
import java.nio.*;
import java.util.function.Supplier;
/** Per-output PCM filtering, never an MP3 decoder. Reader closure releases the shared session. */
public final class EqualizedStream implements AudioStream {
 public record Settings(int bass,int mid,int treble,boolean sub,int cutoff){}
 private final AudioStream input;private final Supplier<Settings> settings;private final OutputEqualizer eq;private Settings current;
 public EqualizedStream(AudioStream input,Supplier<Settings> settings){this.input=input;this.settings=settings;eq=new OutputEqualizer(input.getFormat().getSampleRate());}
 public javax.sound.sampled.AudioFormat getFormat(){return input.getFormat();}
 public ByteBuffer read(int size)throws IOException{var data=input.read(size);if(data==null)return null;var next=settings.get();if(!next.equals(current)){eq.configure(next.bass,next.mid,next.treble,next.sub,next.cutoff);current=next;}data.order(ByteOrder.LITTLE_ENDIAN);for(int i=data.position();i+1<data.limit();i+=2)data.putShort(i,(short)Math.round(32767*eq.process(data.getShort(i)/32768.0)));return data;}
 public void close()throws IOException{input.close();}
}
