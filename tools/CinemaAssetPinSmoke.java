import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import ru.custommusic.CinemaAssetPin;
/** Standalone JDK regression runner. Only synthetic non-media text markers are used. */
public class CinemaAssetPinSmoke {
 private static void must(boolean v,String msg){if(!v)throw new AssertionError(msg);}
 public static void main(String[] args)throws Exception {
  var root=Files.createTempDirectory("local-cinema-markers-");var folder=Files.createDirectory(root.resolve("videos"));
  var file=Files.writeString(folder.resolve("fixture.webm"),"not media");var outside=Files.writeString(root.resolve("outside.webm"),"not media");
  var pin=CinemaAssetPin.capture(folder,file);must(pin!=null,"local regular supplied entry");must(pin.equals(CinemaAssetPin.capture(folder,file)),"unchanged metadata");
  must(CinemaAssetPin.capture(folder,outside)==null,"out of root");must(CinemaAssetPin.capture(folder,folder.resolve("missing.webm"))==null,"absent");
  var link=Files.createSymbolicLink(folder.resolve("alias.webm"),outside);must(CinemaAssetPin.capture(folder,link)==null,"symlink rejected");
  var moved=Files.move(file,root.resolve("old.webm"));Files.writeString(file,"not media");Files.setLastModifiedTime(file,Files.getLastModifiedTime(moved));
  must(!pin.equals(CinemaAssetPin.capture(folder,file)),"same-length replacement with identical mtime must invalidate identity");
  var next=CinemaAssetPin.capture(folder,file);Files.setLastModifiedTime(file,FileTime.fromMillis(100));must(!next.equals(CinemaAssetPin.capture(folder,file)),"modified timestamp");
  var empty=Files.createFile(folder.resolve("empty.webm"));must(CinemaAssetPin.capture(folder,empty)==null,"empty file");
  for(var p:new Path[]{empty,link,file,moved,outside,folder,root})Files.delete(p);System.out.println("8/8 local file identity checks passed; no media bytes opened");
 }
}
