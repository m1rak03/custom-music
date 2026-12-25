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
 @Test void credentialsAreNotRetainedForNonManualModes()throws Exception{
  var n=new BrowserNetwork(folder.resolve("manual-auth.json"));
  try{
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",18888,1000,5000),"fake-user","fake-password");assertTrue(n.hasCredentials());
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.SYSTEM,"",8080,1000,5000),"unused","unused");assertFalse(n.hasCredentials());
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.DIRECT,"",8080,1000,5000),"unused","unused");assertFalse(n.hasCredentials());
   assertFalse(Files.readString(folder.resolve("manual-auth.json")).contains("unused"));
  }finally{n.close();}
 }
 @Test void chromiumManagedFlagsAreCanonicalAcrossBothMcefHooks(){
  String[] original={"--other-flag","--proxy-server=http://127.0.0.1:2","--proxy-pac-url=http://127.0.0.1:3",
      "--enable-quic","--force-webrtc-ip-handling-policy=default","--host-resolver-rules=MAP * 127.0.0.1","--disable-web-security=true","--ignore-certificate-errors"};
  var first=BrowserNetwork.chromiumArguments(original,12345);var again=BrowserNetwork.chromiumArguments(first,12345);
  assertArrayEquals(first,again);
  var flags=java.util.Arrays.asList(first);
  assertTrue(flags.contains("--other-flag"));assertTrue(flags.contains("--proxy-server=http://127.0.0.1:12345"));
  assertTrue(flags.contains("--proxy-bypass-list=<-loopback>"));assertTrue(flags.contains("--disable-quic"));
  assertTrue(flags.contains("--force-webrtc-ip-handling-policy=disable_non_proxied_udp"));
  assertTrue(flags.contains("--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1"));
  assertFalse(flags.contains("--enable-quic"));assertFalse(flags.contains("--force-webrtc-ip-handling-policy=default"));
  assertFalse(flags.stream().anyMatch(v->v.startsWith("--ignore-certificate")||v.startsWith("--disable-web-security")||v.startsWith("--proxy-pac")));
  assertEquals(1,flags.stream().filter(v->v.startsWith("--proxy-server=")).count());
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

 private static String tunnel(BrowserNetwork n,String authority)throws Exception{
  try(Socket client=new Socket("127.0.0.1",n.port())){
   client.setSoTimeout(3000);
   client.getOutputStream().write(("CONNECT "+authority+" HTTP/1.1\r\nHost: "+authority+"\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
   return headers(client.getInputStream());
  }
 }
 @Test void httpProxyConnectUsesExactlyOnePairOfIpv6Brackets()throws Exception{
  var n=new BrowserNetwork(folder.resolve("ipv6-http.json"));
  try(var proxy=listener()){
   var head=new CompletableFuture<String>();
   Thread.startVirtualThread(()->{try(var socket=proxy.accept()){
    socket.setSoTimeout(3000);
    head.complete(headers(socket.getInputStream()));
    socket.getOutputStream().write("HTTP/1.1 200 Connection Established\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
   }catch(Exception e){head.completeExceptionally(e);}});
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",proxy.getLocalPort(),1500,5000),"","");
   assertTrue(tunnel(n,"[::1]:443").startsWith("HTTP/1.1 200"));
   String received=head.get(3,TimeUnit.SECONDS);
   assertTrue(received.startsWith("CONNECT [::1]:443 HTTP/1.1\r\n"),received);
   assertTrue(received.contains("Host: [::1]:443\r\n"),received);
  }finally{n.close();}
 }
 @Test void socks5UsesBinaryAddressTypesForIpLiterals()throws Exception{
  var n=new BrowserNetwork(folder.resolve("literal-socks.json"));
  try(var proxy=listener()){
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.SOCKS5,"127.0.0.1",proxy.getLocalPort(),1500,5000),"","");
   for(String host:java.util.List.of("127.0.0.1","[::1]")){
    var address=new CompletableFuture<byte[]>();
    Thread.startVirtualThread(()->{try(var socket=proxy.accept()){
     socket.setSoTimeout(3000);
     var in=socket.getInputStream();var out=socket.getOutputStream();
     assertArrayEquals(new byte[]{5,1,0},in.readNBytes(3));
     out.write(new byte[]{5,0});
     byte[] head=in.readNBytes(4);
     assertArrayEquals(new byte[]{5,1,0},java.util.Arrays.copyOf(head,3));
     int count=switch(head[3]){case 1->4;case 4->16;case 3->in.read();default->throw new IOException("unexpected address type");};
     byte[] bytes=in.readNBytes(count);
     var target=new ByteArrayOutputStream();target.write(head[3]);target.write(bytes);target.write(in.readNBytes(2));
     address.complete(target.toByteArray());
     out.write(new byte[]{5,0,0,1,0,0,0,0,0,0});
     headers(in);
     out.write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes(StandardCharsets.US_ASCII));
    }catch(Throwable e){address.completeExceptionally(e);}});
    assertTrue(request(n,"http://"+host+":8080/").endsWith("OK"),host);
    byte[] ip=InetAddress.getByName(host).getAddress();
    var expected=new ByteArrayOutputStream();expected.write(ip.length==4?1:4);expected.write(ip);expected.write(8080>>8);expected.write(8080&255);
    assertArrayEquals(expected.toByteArray(),address.get(3,TimeUnit.SECONDS),host);
   }
  }finally{n.close();}
 }
 @Test void oldProxyDnsResultCannotSendConnectOrCredentialsAfterRouteChange()throws Exception{
  var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
  var n=new BrowserNetwork(folder.resolve("stale-proxy.json"));
  try(var oldProxy=listener();var dns=new ru.custommusic.testing.DnsSmokeFixture((q,tcp)->{
   entered.countDown();if(!release.await(3,TimeUnit.SECONDS))throw new TimeoutException();
   var name=q.getQuestion().getName();
   return q.getQuestion().getType()==org.xbill.DNS.Type.A
     ?ru.custommusic.testing.DnsSmokeFixture.response(q,new org.xbill.DNS.ARecord(name,org.xbill.DNS.DClass.IN,60,InetAddress.getByAddress(new byte[]{127,0,0,1})))
     :ru.custommusic.testing.DnsSmokeFixture.response(q);
  })){
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"old-proxy.invalid",oldProxy.getLocalPort(),3000,5000,BrowserDns.Settings.custom(dns.endpoint())),"old-user","old-secret");
   // Open after applying: apply() deliberately closes existing accepted sockets.
   try(var active=new Socket("127.0.0.1",n.port())){
    active.getOutputStream().write("CONNECT target.invalid:443 HTTP/1.1\r\nHost: target.invalid:443\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
    assertTrue(entered.await(3,TimeUnit.SECONDS),"Old route must have entered DNS before applying its replacement");
    n.apply(BrowserNetwork.DEFAULT,"","");
    release.countDown();
    oldProxy.setSoTimeout(3500);
    Socket accepted;
    try{accepted=oldProxy.accept();}catch(SocketTimeoutException noOldDial){return;}
    try(accepted){
     accepted.setSoTimeout(3000);
     assertEquals(-1,accepted.getInputStream().read(),"Stale route must never write CONNECT, destination or old proxy authorization after being replaced");
    }
   }
  }finally{release.countDown();n.close();}
 }

 @Test void nullConfigFailsClosedAndCanBeRepairedByExplicitApply()throws Exception{
  Path file=folder.resolve("null-network.json");Files.writeString(file,"null");
  var n=new BrowserNetwork(file);
  try(var proxy=listener()){
   assertEquals("config",n.error());
   assertTrue(request(n,"http://127.0.0.1:"+proxy.getLocalPort()+"/").startsWith("HTTP/1.1 502"));
   proxy.setSoTimeout(200);assertThrows(SocketTimeoutException.class,proxy::accept);
   assertEquals("null",Files.readString(file),"Invalid config is not silently rewritten");
   proxy.setSoTimeout(3000);
   var received=new CompletableFuture<String>();
   Thread.startVirtualThread(()->{try(var accepted=proxy.accept()){
    accepted.setSoTimeout(3000);
    received.complete(headers(accepted.getInputStream()));
    accepted.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes(StandardCharsets.US_ASCII));
   }catch(Exception e){received.completeExceptionally(e);}});
   n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",proxy.getLocalPort(),1500,5000),"","");
   assertTrue(request(n,"http://example.test/").endsWith("OK"));
   assertTrue(received.get(3,TimeUnit.SECONDS).startsWith("GET http://example.test/"));
   assertEquals("",n.error());
  }finally{n.close();}
 }
}
