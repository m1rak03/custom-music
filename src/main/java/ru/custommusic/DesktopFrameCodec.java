package ru.custommusic;

import javax.imageio.*;
import javax.imageio.stream.*;
import java.awt.image.*;
import java.io.*;

/** Bounded JPEG frames. Disk caches and render-thread compression are never used. */
public final class DesktopFrameCodec {
 public static final int WIDTH=1280,HEIGHT=720,MAX_FRAME_BYTES=512*1024;
 public record Frame(int width,int height,int[] rgb){public Frame{checkDimensions(width,height);if(rgb==null||rgb.length!=width*height)throw new IllegalArgumentException("Bad pixel count");}}
 private DesktopFrameCodec(){}
 public static byte[] encode(int[] rgb,int width,int height)throws IOException{try(var encoder=new Encoder(width,height)){return encoder.encode(rgb,MediaTransportConfig.value(MediaTransportConfig.QUALITY)/100f);}}
 /** One encoder per active stream, reused across frames rather than allocating a full image each time. */
 public static final class Encoder implements AutoCloseable {
  private final BufferedImage image;private final ImageWriter writer;private final int[] pixels;private final ByteArrayOutputStream bytes=new ByteArrayOutputStream(128*1024);
  public Encoder(int width,int height)throws IOException{checkDimensions(width,height);image=new BufferedImage(width,height,BufferedImage.TYPE_INT_RGB);pixels=((DataBufferInt)image.getRaster().getDataBuffer()).getData();var writers=ImageIO.getImageWritersByFormatName("jpeg");if(!writers.hasNext())throw new IOException("JPEG writer unavailable");writer=writers.next();}
  public byte[] encode(int[] rgb,float quality)throws IOException{
   if(rgb==null||rgb.length!=pixels.length)throw new IllegalArgumentException("Bad pixel count");System.arraycopy(rgb,0,pixels,0,pixels.length);
   for(float q=Math.clamp(quality,.4f,.95f);;q-=.15f){bytes.reset();try(var output=new MemoryCacheImageOutputStream(bytes)){writer.setOutput(output);var params=writer.getDefaultWriteParam();params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);params.setCompressionQuality(Math.max(.35f,q));writer.write(null,new IIOImage(image,null,null),params);output.flush();}finally{writer.setOutput(null);}
    if(bytes.size()>0&&bytes.size()<=MAX_FRAME_BYTES)return bytes.toByteArray();if(q<=.35f)throw new IOException("Desktop frame exceeds byte budget");
   }
  }
  public void close(){writer.dispose();bytes.reset();}
 }
 public static int[] decode(byte[] jpeg)throws IOException{return decodeFrame(jpeg).rgb();}
 public static Frame decodeFrame(byte[] jpeg)throws IOException{
  if(jpeg==null||jpeg.length<4||jpeg.length>MAX_FRAME_BYTES)throw new IOException("Invalid desktop frame length");
  try(var input=new MemoryCacheImageInputStream(new ByteArrayInputStream(jpeg))){var readers=ImageIO.getImageReaders(input);if(!readers.hasNext())throw new IOException("Unsupported image");var reader=readers.next();try{if(!reader.getFormatName().equalsIgnoreCase("JPEG"))throw new IOException("JPEG required");reader.setInput(input,true,true);int w=reader.getWidth(0),h=reader.getHeight(0);checkDimensions(w,h);var image=reader.read(0);return new Frame(w,h,image.getRGB(0,0,w,h,null,0,w));}finally{reader.dispose();}}
 }
 private static void checkDimensions(int width,int height){if(width<320||width>1920||height<180||height>1080)throw new IllegalArgumentException("Unsupported desktop frame dimensions");}
}
