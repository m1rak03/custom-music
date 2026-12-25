package ru.custommusic.client;
import net.minecraft.client.sounds.AudioStream;import ru.custommusic.MediaLimitsConfig;import java.io.IOException;
/** A single budget across spatial MP3/radio and private listening pools. */
public final class AudioDecoderBudget {
 @FunctionalInterface public interface Factory {AudioStream open()throws IOException;}
 static final class Full extends IOException {Full(){super("Audio decoder limit reached");}}
 private static int active;
 public static synchronized int active(){return active;}
 public static AudioStream open(Factory factory)throws IOException{synchronized(AudioDecoderBudget.class){if(active>=MediaLimitsConfig.value(MediaLimitsConfig.AUDIO))throw new Full();active++;}AudioStream decoded;try{decoded=factory.open();}catch(IOException|RuntimeException|Error ex){release();throw ex;}return new Wrapper(decoded);}
 public static AudioStream unwrap(AudioStream stream){return stream instanceof Wrapper w?w.decoded:stream;}
 private static final class Wrapper implements AudioStream {final AudioStream decoded;Wrapper(AudioStream decoded){this.decoded=decoded;}private boolean closed;public javax.sound.sampled.AudioFormat getFormat(){return decoded.getFormat();}public java.nio.ByteBuffer read(int size)throws IOException{return decoded.read(size);}public synchronized void close()throws IOException{if(closed)return;closed=true;try{decoded.close();}finally{release();}}}
 private static synchronized void release(){active--;}
}
