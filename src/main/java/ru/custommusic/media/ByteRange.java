package ru.custommusic.media;
/** Single RFC 9110 byte range; arithmetic is bounded to the actual file length. */
public record ByteRange(long start,long end,boolean partial) {
 public long length(){return end-start+1;}
 public static ByteRange parse(String header,long size){
  if(size<=0)throw new IllegalArgumentException("Empty media");if(header==null)return new ByteRange(0,size-1,false);
  if(!header.matches("bytes=[0-9]*-[0-9]*"))throw new IllegalArgumentException("Unsupported range");
  String[] parts=header.substring(6).split("-",-1);try{
   if(parts[0].isEmpty()){long suffix=Long.parseLong(parts[1]);if(suffix<=0)throw new IllegalArgumentException("Empty suffix");return new ByteRange(Math.max(0,size-suffix),size-1,true);}
   long start=Long.parseLong(parts[0]),end=parts[1].isEmpty()?size-1:Math.min(size-1,Long.parseLong(parts[1]));if(start>=size||end<start)throw new IllegalArgumentException("Unsatisfiable range");return new ByteRange(start,end,true);
  }catch(NumberFormatException ex){throw new IllegalArgumentException("Invalid range",ex);}
 }
}
