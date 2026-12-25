package ru.custommusic.client;

import com.google.gson.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.*;

/** Browser-only loopback forward proxy. No JVM proxy properties, Authenticator or trust-store changes. */
public final class BrowserNetwork {
 public enum Mode { DIRECT, SYSTEM, HTTP, HTTPS, SOCKS5;
  boolean manual(){return this==HTTP||this==HTTPS||this==SOCKS5;}
 }
 public record Settings(Mode mode,String host,int port,int connectMs,int idleMs,BrowserDns.Settings dns){
  public Settings(Mode mode,String host,int port,int connectMs,int idleMs){this(mode,host,port,connectMs,idleMs,BrowserDns.Settings.DEFAULT);}
  public Settings { Objects.requireNonNull(mode);dns=dns==null?BrowserDns.Settings.DEFAULT:dns;host=host==null?"":host.trim();if(mode!=Mode.DIRECT&&mode!=Mode.SYSTEM&&(host.isBlank()||host.contains("://")||host.matches(".*[\\s/@\\r\\n].*")))throw new IllegalArgumentException("endpoint");if(port<1||port>65535||connectMs<1000||connectMs>60000||idleMs<5000||idleMs>300000)throw new IllegalArgumentException("range"); }
 }
 public static final Settings DEFAULT=new Settings(Mode.DIRECT,"",8080,10000,60000);
 private static final ExecutorService IO=Executors.newCachedThreadPool(r->{Thread t=new Thread(r,"CustomMusic browser network");t.setDaemon(true);return t;});
 private static BrowserNetwork instance;
 static volatile java.util.function.Predicate<URI> storageRoute=uri->false;
 private final Path file;
 private final ServerSocket listener;
 private final Set<Socket> sockets=ConcurrentHashMap.newKeySet();
 private volatile Settings settings;
 private volatile BrowserDns resolver;
 private volatile String username="",password="",error="";
 private volatile boolean configured=true;
 private volatile long epoch;
 private final java.util.concurrent.Semaphore slots=new java.util.concurrent.Semaphore(128);
 private final java.util.concurrent.atomic.AtomicInteger requests=new java.util.concurrent.atomic.AtomicInteger();
 public int requestCount(){return requests.get();}
 public static synchronized BrowserNetwork get()throws IOException{if(instance==null)instance=new BrowserNetwork(net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve("config/custommusic/browser-network.json"));return instance;}
 public BrowserNetwork(Path file)throws IOException{
  this.file=file;settings=DEFAULT;
  if(Files.exists(file))try{Settings loaded=new Gson().fromJson(Files.readString(file),Settings.class);if(loaded==null)throw new IllegalArgumentException();settings=loaded;}catch(Exception e){configured=false;error="config";}
  resolver=new BrowserDns(settings.dns(),settings.connectMs(),IO);
  listener=new ServerSocket(0,32,InetAddress.getByName("127.0.0.1"));IO.execute(()->{while(!listener.isClosed())try{Socket s=listener.accept();if(!slots.tryAcquire()){s.close();continue;}sockets.add(s);IO.execute(()->{try{serve(s);}finally{slots.release();sockets.remove(s);try{s.close();}catch(IOException ignored){}}});}catch(IOException e){if(!listener.isClosed())error="listener";}});
 }
 public Settings settings(){return settings;} public String error(){return error;} public int port(){return listener.getLocalPort();}
 public synchronized boolean hasCredentials(){return !username.isEmpty();}
 public synchronized void apply(Settings value,String user,String pass,boolean keepExisting)throws IOException{
  if(keepExisting&&user.isEmpty()&&pass.isEmpty()&&value.mode().manual()&&value.mode()==settings.mode()&&value.host().equalsIgnoreCase(settings.host())&&value.port()==settings.port()){
   user=username;pass=password;
  }
  apply(value,user,pass);
 }
 public synchronized void apply(Settings value,String user,String pass)throws IOException{
  // DIRECT and SYSTEM do not have a manually authenticated upstream route.
  // Never retain credentials for a route that will not use them.
  if(!value.mode().manual()){user="";pass="";}
  if(user.length()>255||pass.length()>255||user.matches(".*[\\r\\n:].*")||pass.matches(".*[\\r\\n].*"))throw new IllegalArgumentException("credentials");
  BrowserDns nextResolver=resolver!=null&&value.dns().equals(settings.dns())&&value.connectMs()==settings.connectMs()?resolver:new BrowserDns(value.dns(),value.connectMs(),IO);
  Files.createDirectories(file.toAbsolutePath().getParent());Path tmp=file.resolveSibling(file.getFileName()+".tmp");Files.writeString(tmp,new GsonBuilder().setPrettyPrinting().create().toJson(value));try{Files.move(tmp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
  configured=false;epoch++;for(Socket s:sockets)try{s.close();}catch(IOException ignored){}settings=value;resolver=nextResolver;username=user;password=pass;error="";configured=true;
 }
 public synchronized void close()throws IOException{configured=false;epoch++;username=password="";IOException failure=null;try{listener.close();}catch(IOException e){failure=e;}for(Socket s:sockets)try{s.close();}catch(IOException e){if(failure==null)failure=e;else failure.addSuppressed(e);}if(failure!=null)throw failure;}
 public static String[] chromiumArguments(String[] previous){
  int port;try{port=get().port();}catch(IOException e){throw new IllegalStateException("Browser network gateway unavailable",e);}
  return chromiumArguments(previous,port);
 }
 static String[] chromiumArguments(String[] previous,int port){
  // Both CefApp startup and getInstance hooks call this. Make the managed
  // route switches canonical and idempotent without touching unrelated options.
  Set<String> managed=Set.of("--disable-quic","--enable-quic","--force-webrtc-ip-handling-policy","--dns-prefetch-disable","--host-resolver-rules");
  List<String> args=new ArrayList<>();for(String flag:previous){
   int equals=flag.indexOf('=');String name=equals<0?flag:flag.substring(0,equals);
   if(!name.startsWith("--proxy-")&&!name.startsWith("--no-proxy")&&!name.equals("--disable-web-security")&&!name.startsWith("--ignore-certificate")&&!name.startsWith("--enable-widevine")&&!managed.contains(name))args.add(flag);
  }
  args.add("--proxy-server=http://127.0.0.1:"+port);args.add("--proxy-bypass-list=<-loopback>");args.add("--disable-quic");args.add("--force-webrtc-ip-handling-policy=disable_non_proxied_udp");args.add("--dns-prefetch-disable");args.add("--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1");return args.toArray(String[]::new);
 }
 private record Route(Settings settings,String user,String pass,long epoch,BrowserDns resolver){}
 private Route route(boolean tunnel,URI uri)throws IOException{
  Route snapshot;
  synchronized(this){
   if(!configured)throw new IOException("config");
   if(!tunnel && "127.0.0.1".equals(uri.getHost()) && storageRoute.test(uri))
    return new Route(DEFAULT,"","",epoch,resolver);
   snapshot=new Route(settings,username,password,epoch,resolver);
  }
  if(snapshot.settings().mode()!=Mode.SYSTEM)return snapshot;
  return new Route(system(snapshot.settings(),tunnel),"","",snapshot.epoch(),snapshot.resolver());
 }
 /** Static system proxy only: PAC/WPAD and DIRECT fallbacks are deliberately rejected. */
 private static String cachedEndpoint;
 private static long checkedAt;
 private static synchronized String windowsProxy()throws IOException{
  if(cachedEndpoint!=null&&System.nanoTime()-checkedAt<5_000_000_000L)return cachedEndpoint;
  if(!System.getProperty("os.name","").toLowerCase(Locale.ROOT).contains("win"))throw new IOException("system_unsupported");
  Process p=new ProcessBuilder("reg.exe","query","HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings").redirectErrorStream(true).start();
  try{if(!p.waitFor(3,TimeUnit.SECONDS)){p.destroyForcibly();throw new IOException("system_timeout");}}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("cancelled");}
  String text=new String(p.getInputStream().readNBytes(32768),java.nio.charset.Charset.forName("CP866"));
  if(text.contains("AutoConfigURL")||!text.matches("(?s).*ProxyEnable\\s+REG_DWORD\\s+0x1\\b.*"))throw new IOException("system_no_static");
  var m=java.util.regex.Pattern.compile("(?m)^\\s*ProxyServer\\s+REG_SZ\\s+(.+)$").matcher(text);if(!m.find())throw new IOException("system_no_static");cachedEndpoint=m.group(1).trim();
  checkedAt=System.nanoTime();
  return cachedEndpoint;
 }
 private static Settings system(Settings base,boolean tunnel)throws IOException{
  String endpoint=windowsProxy();
  if(endpoint.contains(";")||endpoint.contains("=")){
   String selected=null,socks=null;
   for(String part:endpoint.split(";")){
    String[] pair=part.trim().split("=",2);
    if(pair.length!=2||pair[1].isBlank())continue;
    String key=pair[0].trim();
    if(key.equalsIgnoreCase(tunnel?"https":"http"))selected=pair[1].trim();
    if(key.equalsIgnoreCase("socks"))socks=pair[1].trim();
   }
   if(selected!=null)endpoint=selected;
   else if(socks!=null)endpoint=socks.contains("://")?socks:"socks5://"+socks;
   else throw new IOException("system_mapping");
  }
  try{URI u=URI.create(endpoint.contains("://")?endpoint:"http://"+endpoint);Mode mode=switch(u.getScheme().toLowerCase(Locale.ROOT)){case "http"->Mode.HTTP;case "https"->Mode.HTTPS;case "socks","socks5"->Mode.SOCKS5;default->throw new IllegalArgumentException();};if(u.getUserInfo()!=null||u.getHost()==null)throw new IllegalArgumentException();return new Settings(mode,u.getHost(),u.getPort()<0?(mode==Mode.HTTPS?443:mode==Mode.SOCKS5?1080:80):u.getPort(),base.connectMs(),base.idleMs(),base.dns());}catch(IllegalArgumentException e){throw new IOException("system_invalid");}
 }
 private Socket connect(Route r,String host,int port,boolean tunnel)throws IOException{
  synchronized(this){if(r.epoch()!=epoch||!configured)throw new IOException("changed");}
  Settings s=r.settings();Socket sock=dial(s.mode()==Mode.DIRECT?host:s.host(),s.mode()==Mode.DIRECT?port:s.port(),s.connectMs(),r.resolver());
  try{
   // DNS/dial may outlive Apply. Register atomically with the route check
   // before negotiating TLS, SOCKS or writing an authenticated CONNECT.
   synchronized(this){if(r.epoch()!=epoch||!configured)throw new IOException("changed");sockets.add(sock);}
   sock.setSoTimeout(s.idleMs());sock.setTcpNoDelay(true);

   if(s.mode()==Mode.HTTPS){SSLSocket ssl=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(sock,s.host(),s.port(),true);var params=ssl.getSSLParameters();params.setEndpointIdentificationAlgorithm("HTTPS");ssl.setSSLParameters(params);ssl.setSoTimeout(s.idleMs());ssl.startHandshake();synchronized(this){if(r.epoch()!=epoch||!configured)throw new IOException("changed");sockets.remove(sock);sock=ssl;sockets.add(sock);}}
   if(s.mode()==Mode.SOCKS5)socks(sock,host,port,r);
   if(tunnel&&(s.mode()==Mode.HTTP||s.mode()==Mode.HTTPS)){
    String authority=authority(host,port);sock.getOutputStream().write(("CONNECT "+authority+" HTTP/1.1\r\nHost: "+authority+"\r\n"+auth(r)+"\r\n").getBytes(StandardCharsets.ISO_8859_1));String head=headers(sock.getInputStream());String status=head.split("\r\n",2)[0];if(!status.matches("HTTP/1\\.[01] 200(?: .*)?"))throw new IOException(status.contains(" 407")?"auth":"proxy_rejected");
   }if(r.epoch()!=epoch||!configured)throw new IOException("changed");return sock;
  }catch(IOException|RuntimeException e){sockets.remove(sock);try{sock.close();}catch(IOException close){e.addSuppressed(close);}throw e;}
 }
 /** Bounded DNS and staggered IPv4/IPv6 attempts. Never changes the selected proxy mode. */
 public static Socket dial(String host,int port,int timeout)throws IOException{return dial(host,port,timeout,new BrowserDns(BrowserDns.Settings.DEFAULT,timeout,IO));}
 private static Socket dial(String host,int port,int timeout,BrowserDns resolver)throws IOException{
  long deadline=System.nanoTime()+TimeUnit.MILLISECONDS.toNanos(timeout);CompletableFuture<InetAddress[]> dns=resolver.resolve(host);
  InetAddress[] addresses;try{addresses=dns.get(timeout,TimeUnit.MILLISECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("cancelled",e);}catch(TimeoutException e){throw new SocketTimeoutException("DNS timeout");}catch(ExecutionException e){if(e.getCause() instanceof IOException io)throw io;throw new UnknownHostException(host);}
  var winner=new CompletableFuture<Socket>();var attempts=ConcurrentHashMap.<Socket>newKeySet();var count=new java.util.concurrent.atomic.AtomicInteger();int n=Math.min(8,addresses.length);if(n==0)throw new UnknownHostException(host);
  // Prefer IPv4 on desktop networks without usable IPv6, but still try every address family.
  java.util.Arrays.sort(addresses,java.util.Comparator.comparingInt(ip->ip instanceof Inet4Address?0:1));
  for(int i=0;i<n;i++){final int index=i;final var ip=addresses[i];IO.execute(()->{Socket candidate=new Socket(Proxy.NO_PROXY);attempts.add(candidate);boolean keep=false;try{if(index>0)Thread.sleep(index*200L);long left=deadline-System.nanoTime();if(winner.isDone()||left<=0)return;candidate.connect(new InetSocketAddress(ip,port),(int)Math.max(1,TimeUnit.NANOSECONDS.toMillis(left)));keep=winner.complete(candidate);}catch(Exception e){if(count.incrementAndGet()==n)winner.completeExceptionally(e);}finally{attempts.remove(candidate);if(!keep)try{candidate.close();}catch(IOException ignored){}}});}
  try{return winner.get(Math.max(1,deadline-System.nanoTime()),TimeUnit.NANOSECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("cancelled",e);}catch(TimeoutException e){throw new SocketTimeoutException("Connection timeout");}catch(ExecutionException e){if(e.getCause() instanceof IOException io)throw io;throw new IOException("connection",e.getCause());}finally{winner.completeExceptionally(new IOException("cancelled"));for(var socket:attempts)if(!winner.isDone()||!socket.isConnected())try{socket.close();}catch(IOException ignored){}}
 }
 private static String authority(String host,int port){return (host.contains(":")&&!host.startsWith("[")?"["+host+"]":host)+":"+port;}
 private static String auth(Route r){return r.user().isEmpty()?"":"Proxy-Authorization: Basic "+Base64.getEncoder().encodeToString((r.user()+":"+r.pass()).getBytes(StandardCharsets.UTF_8))+"\r\n";}
 private static int read(InputStream in)throws IOException{int b=in.read();if(b<0)throw new EOFException();return b;}
 private static void socks(Socket socket,String host,int port,Route r)throws IOException{
  var in=socket.getInputStream();var out=socket.getOutputStream();boolean credentials=!r.user().isEmpty();out.write(new byte[]{5,1,(byte)(credentials?2:0)});if(read(in)!=5)throw new IOException("socks_protocol");int method=read(in);if(method==(credentials?2:0)){if(credentials){byte[] u=r.user().getBytes(StandardCharsets.UTF_8),p=r.pass().getBytes(StandardCharsets.UTF_8);if(u.length>255||p.length>255)throw new IOException("auth");out.write(1);out.write(u.length);out.write(u);out.write(p.length);out.write(p);if(read(in)!=1||read(in)!=0)throw new IOException("auth");}}else throw new IOException("auth");
  // URI hosts for IPv6 include brackets. Send numeric addresses as the
  // SOCKS5 IPv4/IPv6 binary forms, and leave ordinary DNS to the proxy.
  String name;try{name=BrowserDns.normalize(host);}catch(IllegalArgumentException ex){throw new IOException("host",ex);}
  byte[] ip=BrowserDns.literal(name);
  if(ip!=null){out.write(new byte[]{5,1,0,(byte)(ip.length==4?1:4)});out.write(ip);}
  else{byte[] domain=name.getBytes(StandardCharsets.US_ASCII);if(domain.length>255)throw new IOException("host");out.write(new byte[]{5,1,0,3,(byte)domain.length});out.write(domain);}
  out.write(port>>8);out.write(port&255);if(read(in)!=5||read(in)!=0)throw new IOException("socks_rejected");read(in);int type=read(in),n=switch(type){case 1->4;case 4->16;case 3->read(in);default->throw new IOException("socks_protocol");};for(int i=0;i<n+2;i++)read(in);
 }
 private static String headers(InputStream in)throws IOException{
  ByteArrayOutputStream bytes=new ByteArrayOutputStream();int state=0;while(bytes.size()<32768){int b=read(in);bytes.write(b);state=switch(state){case 0->b==13?1:0;case 1->b==10?2:0;case 2->b==13?3:0;default->b==10?4:0;};if(state==4)return bytes.toString(StandardCharsets.ISO_8859_1);}throw new IOException("headers");
 }
 private void serve(Socket client){Socket upstream=null;boolean established=false;long requestEpoch=epoch;try{
  client.setSoTimeout(settings.idleMs());String head=headers(client.getInputStream());requests.incrementAndGet();String[] lines=head.split("\r\n"),first=lines[0].split(" ",3);if(first.length!=3)throw new IOException("request");boolean tunnel=first[0].equals("CONNECT");URI uri=URI.create(tunnel?"https://"+first[1]:first[1]);if(uri.getHost()==null||uri.getUserInfo()!=null||(!tunnel&&!"http".equalsIgnoreCase(uri.getScheme())))throw new IOException("request");String host=uri.getHost();int port=uri.getPort()<0?(tunnel?443:80):uri.getPort();if(port<1||port>65535)throw new IOException("request");Route route=route(tunnel,uri);requestEpoch=route.epoch();upstream=connect(route,host,port,tunnel);
  if(tunnel)client.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
  else{boolean proxy=route.settings().mode()==Mode.HTTP||route.settings().mode()==Mode.HTTPS;String target=proxy?uri.toASCIIString():(uri.getRawPath()==null||uri.getRawPath().isEmpty()?"/":uri.getRawPath())+(uri.getRawQuery()==null?"":"?"+uri.getRawQuery());StringBuilder request=new StringBuilder(first[0]+" "+target+" HTTP/1.1\r\n");for(int i=1;i<lines.length;i++){String key=lines[i].split(":",2)[0];if(!key.equalsIgnoreCase("Proxy-Authorization")&&!key.equalsIgnoreCase("Proxy-Connection")&&!key.equalsIgnoreCase("Connection"))request.append(lines[i]).append("\r\n");}if(proxy)request.append(auth(route));request.append("Connection: close\r\n\r\n");upstream.getOutputStream().write(request.toString().getBytes(StandardCharsets.ISO_8859_1));}
  established=true;Socket remote=upstream;IO.execute(()->copy(client,remote));copy(remote,client);
 }catch(Exception e){synchronized(this){if(requestEpoch==epoch)error=classify(e);}if(!established)try{client.getOutputStream().write("HTTP/1.1 502 Bad Gateway\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));}catch(IOException ignored){}}
 finally{if(upstream!=null){sockets.remove(upstream);try{upstream.close();}catch(IOException ignored){}}}}
 private static void copy(Socket from,Socket to){try{from.getInputStream().transferTo(to.getOutputStream());}catch(IOException ignored){}finally{try{to.shutdownOutput();}catch(IOException ignored){}}}
 public static String classify(Exception e){if(e instanceof SSLException)return "tls";if(e instanceof SocketTimeoutException)return "timeout";if(e instanceof UnknownHostException)return "dns";if(e instanceof ConnectException)return "refused";String m=e.getMessage();return Set.of("auth","proxy_rejected","socks_rejected","system_unsupported","system_no_static","system_mapping","system_invalid","config").contains(m==null?"":m)?m:"connection";}
 /** Explicit DNS-only test. Queries the configured resolver directly, without changing proxy routing. */
 public CompletableFuture<String> probeDns(String host){
  String name=BrowserDns.normalize(host);BrowserDns current;synchronized(this){if(!configured)return CompletableFuture.completedFuture("error:config");current=resolver;}
  return current.resolve(name).handle((addresses,failure)->{if(failure!=null){while(failure instanceof CompletionException||failure instanceof ExecutionException)failure=failure.getCause();return "error:"+classify(failure instanceof Exception ex?ex:new IOException());}return "DNS "+java.util.Arrays.stream(addresses).map(InetAddress::getHostAddress).limit(8).collect(java.util.stream.Collectors.joining(", "));});
 }
 /** Real HTTPS request through the same gateway; default JVM TLS validation stays enabled. */
 public CompletableFuture<String> probe(){return probe("https://www.youtube.com/robots.txt");}
 public CompletableFuture<String> probe(String target){
  // Only headers are requested; no media body, cookies, login or page URL is persisted.
  URI uri=URI.create(target);if(!"https".equalsIgnoreCase(uri.getScheme())||uri.getHost()==null||uri.getUserInfo()!=null||uri.getFragment()!=null||uri.getPort()>65535||uri.getPort()==0||uri.getPort()< -1)throw new IllegalArgumentException("endpoint");
  error="";return CompletableFuture.supplyAsync(()->{try{var c=(HttpURLConnection)uri.toURL().openConnection(new Proxy(Proxy.Type.HTTP,new InetSocketAddress("127.0.0.1",port())));c.setRequestMethod("HEAD");c.setConnectTimeout(settings.connectMs());c.setReadTimeout(settings.idleMs());c.setInstanceFollowRedirects(false);try{int status=c.getResponseCode();return "HTTP "+status;}finally{c.disconnect();}}catch(Exception e){return "error:"+(error.isEmpty()?classify(e):error);}},IO);
 }
}
