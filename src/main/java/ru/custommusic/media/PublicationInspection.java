package ru.custommusic.media;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.*;
import java.util.*;
import java.util.function.Predicate;

/** Read-only snapshot. Digests, server paths and other publishers' rows never leave this worker. */
public final class PublicationInspection {
 public record Usage(long used,long reserved,int files,int pending){
  public long byteLimit(){return PublishedMediaStore.MAX_OWNER_BYTES;}
  public int fileLimit(){return PublishedMediaStore.MAX_OWNER_FILES;}
  public long freeBytes(){return Math.max(0,byteLimit()-used-reserved);}
  public int freeFiles(){return Math.max(0,fileLimit()-files-pending);}
 }
 public record Match(int group,String title,long bytes){}
 public record Report(List<Match> matches,int unreadable){
  public Report {matches=List.copyOf(matches);}
 }
 private record Content(long bytes,String hash){}
 private PublicationInspection(){}
 /** Snapshot already contains only this owner's committed items (at most 64, at most 2 GiB). */
 static Report scan(Path root,List<PublishedMediaStore.Item> own,Predicate<PublishedMediaStore.Item> stillOwned) throws InterruptedIOException {
  if(own.size()>PublishedMediaStore.MAX_OWNER_FILES)throw new IllegalArgumentException("Owner limit");
  var frequencies=new HashMap<Long,Integer>();long bytes=0;
  for(var item:own){bytes=Math.addExact(bytes,item.bytes());frequencies.merge(item.bytes(),1,Integer::sum);}
  if(bytes>PublishedMediaStore.MAX_OWNER_BYTES)throw new IllegalArgumentException("Byte limit");
  var buckets=new LinkedHashMap<Content,List<PublishedMediaStore.Item>>();int unknown=0;
  byte[] buffer=new byte[65536];
  for(var item:own){
   interrupted();if(frequencies.get(item.bytes())<2||!stillOwned.test(item))continue;
   try{
    var key=new Content(item.bytes(),digest(item.path(root),item.bytes(),buffer));
    buckets.computeIfAbsent(key,k->new ArrayList<>()).add(item);
   }catch(InterruptedIOException stop){throw stop;}
   catch(IOException e){if(stillOwned.test(item))unknown++;}
  }
  List<Match> matches=new ArrayList<>();int group=0;
  for(var bucket:buckets.values()){
   var remaining=bucket.stream().filter(stillOwned).toList();if(remaining.size()<2)continue;
   group++;for(var item:remaining)matches.add(new Match(group,item.title(),item.bytes()));
  }
  return new Report(matches,unknown);
 }
 private static void interrupted()throws InterruptedIOException{if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Stopped");}
 private static String digest(Path file,long expected,byte[] buffer)throws IOException{
  var before=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
  if(!before.isRegularFile()||before.size()!=expected)throw new IOException("Unavailable");
  MessageDigest md;try{md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
  long left=expected;
  try(var in=Files.newInputStream(file,StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS)){
   while(left>0){interrupted();int n=in.read(buffer,0,(int)Math.min(left,buffer.length));if(n<=0)throw new IOException("Changed");md.update(buffer,0,n);left-=n;}
   if(in.read()!=-1)throw new IOException("Changed");
  }
  var after=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
  if(!after.isRegularFile()||after.size()!=expected||!Objects.equals(before.fileKey(),after.fileKey())||!before.lastModifiedTime().equals(after.lastModifiedTime()))throw new IOException("Changed");
  return HexFormat.of().formatHex(md.digest());
 }
}
