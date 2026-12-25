package ru.custommusic;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.*;

/** A short-lived local identity; never serialized or sent to clients. Reads metadata only. */
public record CinemaAssetPin(Path file,Object key,long size,FileTime modified) {
 public static CinemaAssetPin capture(Path localFolder,Path entry) {
  if(localFolder==null||entry==null)return null;
  try {
   Path dir=localFolder.toAbsolutePath().normalize();if(Files.isSymbolicLink(dir))return null;
   Path realDir=dir.toRealPath(),file=entry.toAbsolutePath().normalize();
   if(!realDir.equals(file.getParent())||Files.isSymbolicLink(file)||!file.equals(file.toRealPath()))return null;
   var attrs=Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
   return attrs.isRegularFile()&&attrs.size()>0&&attrs.fileKey()!=null?new CinemaAssetPin(file,attrs.fileKey(),attrs.size(),attrs.lastModifiedTime()):null;
  }catch(IOException|SecurityException ex){return null;}
 }
}
