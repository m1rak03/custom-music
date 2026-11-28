package ru.custommusic;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.custommusic.client.VirtualDrive;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class VirtualDriveTest {
 @TempDir Path root;
 @Test void foldersPersistAndFilesImportWithoutSharing()throws Exception{
  Path local=Files.writeString(root.resolve("example.mp3"),"private test audio");
  var first=new VirtualDrive(root.resolve("playerA"));first.mkdir("","Music");
  first.importLocal("Music",local);
  assertEquals("private test audio",Files.readString(first.file("Music","example.mp3")));
  assertEquals(1,first.list("Music").size());
  var reopened=new VirtualDrive(root.resolve("playerA"));assertEquals(1,reopened.list("Music").size());
  assertTrue(new VirtualDrive(root.resolve("playerB")).list("").isEmpty());
  reopened.rename("Music","example.mp3","example_2.mp3");
  assertThrows(Exception.class,()->reopened.file("Music","example.mp3"));
  assertThrows(Exception.class,()->reopened.delete("","Music"));
  reopened.delete("Music","example_2.mp3");reopened.delete("","Music");
  assertTrue(reopened.list("").isEmpty());
 }
 @Test void rejectsTraversalAndLinks()throws Exception{
  var drive=new VirtualDrive(root.resolve("files"));
  for(String name:List.of("..",".","../tmp","a/b","a\\b",".hidden","bad:name"," ","x?y","CON","LPT1.txt"))assertFalse(VirtualDrive.validName(name),name);
  assertThrows(Exception.class,()->drive.mkdir("../escape","safe"));
  assertThrows(Exception.class,()->drive.mkdir("","../escape"));
  Path source=Files.writeString(root.resolve("x.txt"),"hello");
  drive.importLocal("",source);
  assertThrows(FileAlreadyExistsException.class,()->drive.importLocal("",source));
  Path link=root.resolve("link.txt");
  try{Files.createSymbolicLink(link,source);assertThrows(Exception.class,()->drive.importLocal("",link));}
  catch(UnsupportedOperationException|java.nio.file.FileSystemException ignored){}
 }
 @Test void rejectsUnsafeDownloadsBeforeNetwork()throws Exception{
  var drive=new VirtualDrive(root.resolve("files"));
  for(String url:List.of("file:///etc/passwd","http://example.com/file.mp3","https://localhost/test.mp3", "https://127.0.0.1/test.mp3","https://example.com/malware.exe","https://example.com/../wrong.mp3")){
   if(url.contains("../"))continue;
   assertThrows(Exception.class,()->drive.download("",url),url);
  }
 }
 @Test void refusesOversizeFilesWithoutLoadingThem()throws Exception{
  var drive=new VirtualDrive(root.resolve("files"));
  Path huge=root.resolve("huge.mp4");
  try(var f=new java.io.RandomAccessFile(huge.toFile(),"rw")){f.setLength(VirtualDrive.MAX_FILE+1);}
  assertThrows(java.io.IOException.class,()->drive.importLocal("",huge));
  assertTrue(drive.list("").isEmpty());
 }
 @Test void scopingDoesNotContainServerOrPlayerSecrets(){
  String v=VirtualDrive.scope("example.org:25565",UUID.randomUUID().toString(),UUID.randomUUID().toString());
  assertFalse(v.contains("example.org"));assertEquals(3,v.split("/").length);
 }
}
