package ru.custommusic.desktop;
import java.io.*;
/** Bounded, timestamped media blocks carried by the raw game-connection subchannel.
 * Legacy stream serialization is retained for the optional standalone relay tests. */
public record RelayPacket(int kind,long time,byte[] data){
 public static final int IMAGE=1,AUDIO=2;
 public RelayPacket{if(kind!=IMAGE&&kind!=AUDIO||data==null||data.length<1||data.length>(kind==IMAGE?512*1024:16388))throw new IllegalArgumentException("Media packet limit");}
 public void write(DataOutputStream out)throws IOException{out.writeByte(kind);out.writeLong(time);out.writeInt(data.length);out.write(data);out.flush();}
 public static RelayPacket read(DataInputStream in)throws IOException{int kind=in.readUnsignedByte();long time=in.readLong();int n=in.readInt();if(kind!=IMAGE&&kind!=AUDIO||n<1||n>(kind==IMAGE?512*1024:16388))throw new IOException("Media packet limit");byte[] bytes=in.readNBytes(n);if(bytes.length!=n)throw new EOFException();return new RelayPacket(kind,time,bytes);}
}
