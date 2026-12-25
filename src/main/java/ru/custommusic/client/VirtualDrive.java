package ru.custommusic.client;

import java.io.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;

/** A per-player, per-computer local sandbox. Nothing here is uploaded to the game server. */
public final class VirtualDrive {
 public static final long MAX_FILE=512L*1024*1024, MAX_TOTAL=2L*1024*1024*1024;
 public static final int MAX_ENTRIES=512, MAX_DEPTH=5;
 private static final Set<String> BLOCKED_SUFFIXES=Set.of("exe","dll","bat","cmd","com","ps1","sh","jar","msi","vbs","js","jse","wsf","scr","lnk");
 private final Path root;
 public record Entry(String name, boolean directory, long bytes){}
 public VirtualDrive(Path storage)throws IOException{
  Files.createDirectories(storage);if(Files.isSymbolicLink(storage))throw new IOException("Symbolic drive");
  root=storage.toRealPath();if(!Files.isDirectory(root,LinkOption.NOFOLLOW_LINKS))throw new IOException("Invalid drive");
 }
 public static String scope(String server,String player,String computer){
  try{
   byte[] digest=MessageDigest.getInstance("SHA-256").digest(server.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   return HexFormat.of().formatHex(digest,0,12)+"/"+UUID.fromString(computer)+"/"+UUID.fromString(player);
  }catch(Exception ex){throw new IllegalArgumentException("Invalid drive identity",ex);}
 }
 public static boolean validName(String name){
  if(name==null||name.isBlank()||name.length()>80||name.equals(".")||name.equals("..")||name.charAt(0)=='.'||name.endsWith(" ")||name.endsWith("."))return false;
  for(int i=0;i<name.length();i++){char c=name.charAt(i);if(!(Character.isLetterOrDigit(c)||c==' '||c=='-'||c=='_'||c=='.'||c=='('||c==')'))return false;}
  // Windows reserves device names even when they have an extension.
  String base=name.split("\\.",2)[0].toUpperCase(Locale.ROOT);
  if(Set.of("CON","PRN","AUX","NUL").contains(base)||base.matches("COM[1-9]|LPT[1-9]"))return false;
  return true;
 }
 private static void checkName(String name)throws IOException{if(!validName(name))throw new IOException("Invalid filename");}
 private Path locate(String relative,boolean mustExist)throws IOException{
  if(relative==null||relative.isBlank())return root;
  String[] pieces=relative.replace('\\','/').split("/",-1);
  if(pieces.length>MAX_DEPTH+1)throw new IOException("Too many folders");
  Path current=root;
  for(String p:pieces){checkName(p);current=current.resolve(p);if(Files.isSymbolicLink(current))throw new IOException("Symbolic links are forbidden");}
  if(!current.normalize().startsWith(root))throw new IOException("Outside virtual drive");
  if(mustExist&&!Files.exists(current,LinkOption.NOFOLLOW_LINKS))throw new IOException("File not found");
  return current;
 }
 public synchronized List<Entry> list(String folder)throws IOException{
  Path dir=locate(folder,true);if(!Files.isDirectory(dir,LinkOption.NOFOLLOW_LINKS))throw new IOException("Not a folder");
  List<Entry> entries=new ArrayList<>();try(var stream=Files.newDirectoryStream(dir)){
   for(Path path:stream){if(Files.isSymbolicLink(path))continue;boolean directory=Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS);if(!directory&&!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS))continue;
    entries.add(new Entry(path.getFileName().toString(),directory,directory?0:Files.size(path)));
   }
  }
  entries.sort(Comparator.comparing(Entry::directory).reversed().thenComparing(Entry::name,String.CASE_INSENSITIVE_ORDER));return List.copyOf(entries);
 }
 private long[] stats()throws IOException{
  long bytes=0;int count=0;try(var walk=Files.walk(root,MAX_DEPTH+1)){
   for(Path p:(Iterable<Path>)walk::iterator){if(p.equals(root))continue;if(Files.isSymbolicLink(p))throw new IOException("Symbolic link inside drive");
    if(Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)){bytes=Math.addExact(bytes,Files.size(p));count++;}
    else if(Files.isDirectory(p,LinkOption.NOFOLLOW_LINKS))count++;
    else throw new IOException("Unsupported file inside drive");
    if(count>MAX_ENTRIES||bytes>MAX_TOTAL)throw new IOException("Drive is full");
   }
  }return new long[]{bytes,count};
 }
 public synchronized void mkdir(String folder,String name)throws IOException{
  checkName(name);Path parent=locate(folder,true);if(!Files.isDirectory(parent,LinkOption.NOFOLLOW_LINKS))throw new IOException("Not a folder");
  if((folder.isEmpty()?0:folder.split("/").length)>=MAX_DEPTH)throw new IOException("Maximum depth reached");
  if(stats()[1]>=MAX_ENTRIES)throw new IOException("Drive is full");Files.createDirectory(parent.resolve(name));
 }
 public synchronized void rename(String folder,String from,String to)throws IOException{
  checkName(from);checkName(to);Path parent=locate(folder,true),source=locate(folder.isEmpty()?from:folder+"/"+from,true),target=parent.resolve(to);
  if(Files.exists(target,LinkOption.NOFOLLOW_LINKS))throw new FileAlreadyExistsException(to);
  Files.move(source,target);
 }
 public synchronized void delete(String folder,String name)throws IOException{
  checkName(name);Path source=locate(folder.isEmpty()?name:folder+"/"+name,true);
  // Directories must be empty. No recursive delete of personal files on one click.
  Files.delete(source);
 }
 public synchronized Path file(String folder,String name)throws IOException{
  checkName(name);Path p=locate(folder.isEmpty()?name:folder+"/"+name,true);
  if(!Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS))throw new IOException("Not a file");return p;
 }
 /** Stream into an exclusive temporary file and publish only after full size/quota checks. */
 private synchronized Path store(String folder,String name,InputStream input,long announced)throws IOException{
  checkName(name);if(announced>MAX_FILE)throw new IOException("File too large");Path parent=locate(folder,true);
  if(!Files.isDirectory(parent,LinkOption.NOFOLLOW_LINKS))throw new IOException("Not a folder");
  long[] current=stats();if(current[1]>=MAX_ENTRIES)throw new IOException("Drive is full");
  Path target=parent.resolve(name);if(Files.exists(target,LinkOption.NOFOLLOW_LINKS))throw new FileAlreadyExistsException(name);
  Path temp=Files.createTempFile(parent,".cm-tmp-",".part");boolean committed=false;
  try{
   long written=0;byte[] buf=new byte[65536];
   try(OutputStream out=Files.newOutputStream(temp,StandardOpenOption.WRITE,StandardOpenOption.TRUNCATE_EXISTING)){
    int read;while((read=input.read(buf))!=-1){if(read==0)continue;written+=read;if(written>MAX_FILE||written>MAX_TOTAL-current[0])throw new IOException("File quota exceeded");out.write(buf,0,read);}
   }
   if(written==0)throw new IOException("Empty file");
   // ATOMIC_MOVE is permitted to replace an existing target even without REPLACE_EXISTING.
   // The temp and target are in the same directory: publishing an exclusive hard link is
   // atomic and must fail if another writer already published that name. Unsupported
   // filesystems fail closed rather than falling back to a race-prone rename.
   try{Files.createLink(target,temp);}catch(UnsupportedOperationException ex){throw new IOException("Filesystem cannot safely publish a new file",ex);}
   committed=true;return target;
  }finally{
   try{Files.deleteIfExists(temp);}catch(IOException cleanup){if(!committed)throw cleanup;}
  }
 }
 /** A portable notebook can export a bounded text note into the same quota-managed drive. */
 public synchronized void createText(String folder,String name,String value)throws IOException{
  if(value==null||value.length()>PortableNoteStore.MAX_CHARS||!name.toLowerCase(Locale.ROOT).endsWith(".txt"))throw new IOException("Invalid note file");
  byte[] bytes=value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
  if(bytes.length==0)throw new IOException("Empty note");
  store(folder,name,new ByteArrayInputStream(bytes),bytes.length);
 }
 public synchronized String readText(String folder,String name)throws IOException{
  if(!name.toLowerCase(Locale.ROOT).endsWith(".txt"))throw new IOException("Text notes only");
  Path p=file(folder,name);if(Files.size(p)>2048)throw new IOException("Note too large");
  String value=Files.readString(p,java.nio.charset.StandardCharsets.UTF_8);
  if(value.length()>PortableNoteStore.MAX_CHARS)throw new IOException("Note too large");
  return value;
 }
 public Path importLocal(String folder,Path from)throws IOException{
  if(from==null||Files.isSymbolicLink(from)||!Files.isRegularFile(from,LinkOption.NOFOLLOW_LINKS))throw new IOException("Not a regular source file");
  String name=from.getFileName().toString();checkName(name);
  if(Files.size(from)>MAX_FILE)throw new IOException("File too large");
  try(InputStream in=Files.newInputStream(from)){return store(folder,name,in,Files.size(from));}
 }
 /** Only user-requested HTTPS downloads. No redirects, localhost, private-address or executable fetching. */
 public Path download(String folder,String address)throws IOException,InterruptedException{
  if(address==null||address.length()>2048)throw new IOException("Invalid URL");URI uri;
  try{uri=URI.create(address.trim());}catch(IllegalArgumentException ex){throw new IOException("Invalid URL",ex);}
  if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getPort()!=-1||uri.getRawFragment()!=null)throw new IOException("Public HTTPS URL required");
  String host=uri.getHost().toLowerCase(Locale.ROOT);
  if(host.equals("localhost")||host.endsWith(".local")||host.endsWith(".localhost")||host.endsWith(".internal"))throw new IOException("Private destination blocked");
  for(InetAddress ip:InetAddress.getAllByName(host))if(ip.isAnyLocalAddress()||ip.isLoopbackAddress()||ip.isLinkLocalAddress()||ip.isSiteLocalAddress()||ip.isMulticastAddress()||privateIp(ip))throw new IOException("Private destination blocked");
  String raw=uri.getPath();String name=raw.substring(raw.lastIndexOf('/')+1);checkName(name);
  int dot=name.lastIndexOf('.');if(dot<0||BLOCKED_SUFFIXES.contains(name.substring(dot+1).toLowerCase(Locale.ROOT)))throw new IOException("Unsupported download type");
  HttpClient http=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(10)).build();
  HttpRequest request=HttpRequest.newBuilder(uri).timeout(Duration.ofMinutes(5)).header("Accept","application/octet-stream,video/*,audio/*,*/*;q=0.5").GET().build();
  HttpResponse<InputStream> response=http.send(request,HttpResponse.BodyHandlers.ofInputStream());
  try(InputStream in=response.body()){
   if(response.statusCode()!=200)throw new IOException("HTTP "+response.statusCode()+" (redirects disabled)");
   long length=response.headers().firstValueAsLong("Content-Length").orElse(-1L);
   return store(folder,name,in,length);
  }
 }
 private static boolean privateIp(InetAddress ip){
  byte[] b=ip.getAddress();if(b.length==4){int a=b[0]&255,c=b[1]&255;return a==0||a==10||a==127||a>=224||a==169&&c==254||a==172&&c>=16&&c<=31||a==192&&c==168||a==100&&c>=64&&c<=127||a==198&&(c==18||c==19);}
  if(b.length==16)return (b[0]&0xfe)==0xfc;return true;
 }
}
