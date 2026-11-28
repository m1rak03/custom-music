package ru.custommusic.media;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.io.IOException;
/** Bounded ISO-BMFF mvhd probe. Skips mdat with long seeks; never decodes or reads the whole movie. */
public final class Mp4Duration {
 private record Atom(long body,long end,int type){}
 private static int type(String s){return ByteBuffer.wrap(s.getBytes(java.nio.charset.StandardCharsets.US_ASCII)).getInt();}
 private static ByteBuffer read(FileChannel file,long pos,int size)throws IOException{var b=ByteBuffer.allocate(size).order(ByteOrder.BIG_ENDIAN);while(b.hasRemaining()){int n=file.read(b,pos+b.position());if(n<0)throw new IOException("Truncated atom");if(n==0)throw new IOException("No metadata progress");}return b.flip();}
 private static Atom atom(FileChannel file,long at,long limit)throws IOException{if(limit-at<8)return null;var b=read(file,at,8);long size=Integer.toUnsignedLong(b.getInt());int type=b.getInt();long header=8;if(size==1){if(limit-at<16)return null;size=read(file,at+8,8).getLong();header=16;}else if(size==0)size=limit-at;if(size<header||size>limit-at)return null;return new Atom(at+header,at+size,type);}
 public static long read(Path path){try(var file=FileChannel.open(path,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){long pos=0,size=file.size();for(int i=0;i<4096&&pos<size;i++){var a=atom(file,pos,size);if(a==null)return 0;if(a.type==type("moov")){long child=a.body;for(int j=0;j<4096&&child<a.end;j++){var box=atom(file,child,a.end);if(box==null)return 0;if(box.type==type("mvhd")){if(box.end-box.body<20)return 0;int length=(int)Math.min(32,box.end-box.body);var data=read(file,box.body,length);int version=Byte.toUnsignedInt(data.get(0));if(version>1||version==1&&length<32)return 0;long scale=Integer.toUnsignedLong(data.getInt(version==1?20:12));long duration=version==1?data.getLong(24):Integer.toUnsignedLong(data.getInt(16));double ms=scale>0?(double)duration*1000/scale:0;return duration>0&&Double.isFinite(ms)&&ms>0&&ms<=31_536_000_000L?(long)ms:0;}child=box.end;}return 0;}pos=a.end;}return 0;}catch(IOException|RuntimeException ex){return 0;}}
}
