package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class BrowserNetworkTest {
 @TempDir Path folder;
 static ServerSocket listener()throws Exception{return new ServerSocket(0,5,InetAddress.getLoopbackAddress());}
 static String headers(InputStream in)throws Exception{var out=new ByteArrayOutputStream();while(out.size()<32768){out.write(in.read());String s=out.toString(StandardCharsets.ISO_8859_1);if(s.endsWith("\r\n\r\n"))return s;}throw new IOException();}
 static String request(BrowserNetwork n,String target)throws Exception{try(Socket s=new Socket("127.0.0.1",n.port())){s.setSoTimeout(3000);s.getOutputStream().write(("GET "+target+" HTTP/1.1\r\nHost: example.test\r\nProxy-Authorization: Basic attacker\r\n\r\n").getBytes(StandardCharsets.US_ASCII));return new String(s.getInputStream().readAllBytes(),StandardCharsets.US_ASCII);}}
 @Test void directAndHttpProxyKeepTheirRoutesAndCredentialsLocal()throws Exception{
  BrowserNetwork n=new BrowserNetwork(folder.resolve("network.json"));try(var server=listener()){
   var received=new CompletableFuture<String>();Thread.startVirtualThread(()->{try(var s=server.accept()){received.complete(headers(s.getInputStream()));s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes());}catch(Exception e){received.completeExceptionally(e);}});
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",server.getLocalPort(),1000,5000),"alice","secret");
   assertTrue(request(n,"http://unresolved.example.test/path").endsWith("OK"));String head=received.get(3,TimeUnit.SECONDS);assertTrue(head.startsWith("GET http://unresolved.example.test/path"));assertTrue(head.contains("YWxpY2U6c2VjcmV0"));assertFalse(head.contains("attacker"));String json=Files.readString(folder.resolve("network.json"));assertFalse(json.contains("secret"));assertFalse(json.contains("alice"));
  }finally{n.close();}
 }
 @Test void noDirectFallbackWhenProxyIsDead()throws Exception{
  var dead=listener();int port=dead.getLocalPort();dead.close();BrowserNetwork n=new BrowserNetwork(folder.resolve("network.json"));try(var target=listener()){
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",port,1000,5000),"","");assertTrue(request(n,"http://127.0.0.1:"+target.getLocalPort()+"/").startsWith("HTTP/1.1 502"));target.setSoTimeout(200);assertThrows(SocketTimeoutException.class,target::accept);assertEquals("refused",n.error());
  }finally{n.close();}
 }
 @Test void socks5AuthAndRemoteDnsAreUsed()throws Exception{
  BrowserNetwork n=new BrowserNetwork(folder.resolve("network.json"));try(var server=listener()){
   var name=new CompletableFuture<String>();Thread.startVirtualThread(()->{try(var s=server.accept()){var in=s.getInputStream();var out=s.getOutputStream();assertArrayEquals(new byte[]{5,1,2},in.readNBytes(3));out.write(new byte[]{5,2});assertEquals(1,in.read());assertEquals("u",new String(in.readNBytes(in.read())));assertEquals("p",new String(in.readNBytes(in.read())));out.write(new byte[]{1,0});assertArrayEquals(new byte[]{5,1,0,3},in.readNBytes(4));name.complete(new String(in.readNBytes(in.read())));in.readNBytes(2);out.write(new byte[]{5,0,0,1,0,0,0,0,0,0});headers(in);out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes());}catch(Throwable e){name.completeExceptionally(e);}});
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.SOCKS5,"127.0.0.1",server.getLocalPort(),1000,5000),"u","p");assertTrue(request(n,"http://does-not-resolve.invalid/").endsWith("OK"));assertEquals("does-not-resolve.invalid",name.get(3,TimeUnit.SECONDS));
  }finally{n.close();}
 }
 @Test void invalidConfigBlocksConnectionsUntilExplicitApply()throws Exception{
  Path file=folder.resolve("network.json");Files.writeString(file,"broken");BrowserNetwork n=new BrowserNetwork(file);try{assertTrue(request(n,"http://example.com/").startsWith("HTTP/1.1 502"));assertEquals("config",n.error());}finally{n.close();}
 }
 @Test void httpsProxyDoesNotTrustPlaintextOrInvalidTls()throws Exception{
  BrowserNetwork n=new BrowserNetwork(folder.resolve("network.json"));try(var server=listener()){
   Thread.startVirtualThread(()->{try(var s=server.accept()){s.getInputStream().readNBytes(5);s.getOutputStream().write("HTTP/1.1 200 OK\r\n\r\n".getBytes());}catch(Exception ignored){}});
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTPS,"127.0.0.1",server.getLocalPort(),1000,5000),"","");assertTrue(request(n,"http://example.test/").startsWith("HTTP/1.1 502"));assertEquals("tls",n.error());
  }finally{n.close();}
 }
 @Test void rejectsMalformedEndpoints(){assertThrows(IllegalArgumentException.class,()->new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"http://user:password@host",8080,1000,5000));}
 @Test void reopeningFormKeepsSessionAuthUntilExplicitlyCleared()throws Exception{
  var n=new BrowserNetwork(folder.resolve("network.json"));try(var server=listener()){
   var received=new CompletableFuture<java.util.List<String>>();Thread.startVirtualThread(()->{try{var heads=new java.util.ArrayList<String>();for(int i=0;i<3;i++)try(var s=server.accept()){heads.add(headers(s.getInputStream()));s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes());}received.complete(heads);}catch(Exception e){received.completeExceptionally(e);}});
   var settings=new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",server.getLocalPort(),1000,5000);
   n.apply(settings,"alice","secret");assertTrue(request(n,"http://example.test/").endsWith("OK"));
   n.apply(settings,"","",true);assertTrue(n.hasCredentials());assertTrue(request(n,"http://example.test/").endsWith("OK"));
   n.apply(settings,"","",false);assertFalse(n.hasCredentials());assertTrue(request(n,"http://example.test/").endsWith("OK"));
   var heads=received.get(3,TimeUnit.SECONDS);assertTrue(heads.get(0).contains("YWxpY2U6c2VjcmV0"));assertTrue(heads.get(1).contains("YWxpY2U6c2VjcmV0"));assertFalse(heads.get(2).contains("Proxy-Authorization"));assertFalse(Files.readString(folder.resolve("network.json")).contains("secret"));
  }finally{n.close();}
 }
 @Test void changedProxyEndpointDoesNotReceivePreviousCredentials()throws Exception{
  var n=new BrowserNetwork(folder.resolve("network.json"));try(var first=listener();var second=listener()){
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",first.getLocalPort(),1000,5000),"alice","secret");
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",second.getLocalPort(),1000,5000),"","",true);assertFalse(n.hasCredentials());
   var received=new CompletableFuture<String>();Thread.startVirtualThread(()->{try(var s=second.accept()){received.complete(headers(s.getInputStream()));s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes());}catch(Exception e){received.completeExceptionally(e);}});
   assertTrue(request(n,"http://example.test/").endsWith("OK"));assertFalse(received.get(3,TimeUnit.SECONDS).contains("Proxy-Authorization"));
  }finally{n.close();}
 }
 @Test void probeRejectsPrivateSchemesCredentialsAndMalformedPorts()throws Exception{
  BrowserNetwork n=new BrowserNetwork(folder.resolve("network.json"));try{
   for(String url:new String[]{"file:///C:/secret","http://example.com/","https://u:p@example.com/","https://example.com:65536/","https://example.com:0/","https://example.com/#secret"})assertThrows(IllegalArgumentException.class,()->n.probe(url),url);
  }finally{n.close();}
 }
}
