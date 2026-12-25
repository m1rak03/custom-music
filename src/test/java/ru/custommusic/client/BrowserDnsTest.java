package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.xbill.DNS.*;
import ru.custommusic.testing.DnsSmokeFixture;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class BrowserDnsTest {
    @TempDir Path folder;
    private BrowserDns resolver(String servers) { return new BrowserDns(BrowserDns.Settings.custom(servers),1500,ForkJoinPool.commonPool()); }
    private static Message loopback(Message query) throws Exception {
        var q=query.getQuestion();
        return q.getType()==Type.A ? DnsSmokeFixture.response(query,new ARecord(q.getName(),DClass.IN,60,InetAddress.getByAddress(new byte[]{127,0,0,1}))) : DnsSmokeFixture.response(query);
    }
    @Test void validatesNumericServersAndPreservesIpv6AndPorts() {
        assertEquals(53,BrowserDns.endpoint("1.1.1.1").getPort());
        assertEquals(5353,BrowserDns.endpoint("[::1]:5353").getPort());
        assertEquals(4,BrowserDns.Settings.custom("1.1.1.1;8.8.8.8 9.9.9.9, [::1]:5353").servers().size());
        for(String invalid:new String[]{"resolver.example","https://dns.example/query","0.0.0.0","224.0.0.1","1.1.1.1:0","1.1.1.1:65536","[::1]:x"})assertThrows(IllegalArgumentException.class,()->BrowserDns.endpoint(invalid));
        assertThrows(IllegalArgumentException.class,()->BrowserDns.Settings.custom(""));
        assertThrows(IllegalArgumentException.class,()->BrowserDns.Settings.custom("1.1.1.1,2.2.2.2,3.3.3.3,4.4.4.4,5.5.5.5"));
    }
    @Test void resolvesBothFamiliesAndReusesBoundedTtlCache()throws Exception {
        var aQueries=new AtomicInteger();
        try(var dns=new DnsSmokeFixture((q,tcp)->{
            var question=q.getQuestion();if(question.getType()==Type.A){aQueries.incrementAndGet();return DnsSmokeFixture.response(q,new ARecord(question.getName(),DClass.IN,60,InetAddress.getByAddress(new byte[]{127,0,0,1})));}
            return DnsSmokeFixture.response(q,new AAAARecord(question.getName(),DClass.IN,60,InetAddress.getByAddress(new byte[]{0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,1})));
        })){
            var resolver=resolver(dns.endpoint());var values=resolver.resolve("custom-only.invalid").get(3,TimeUnit.SECONDS);
            assertEquals(2,values.length);assertTrue(Arrays.stream(values).anyMatch(Inet4Address.class::isInstance));assertTrue(Arrays.stream(values).anyMatch(Inet6Address.class::isInstance));
            resolver.resolve("custom-only.invalid").get(3,TimeUnit.SECONDS);assertEquals(1,aQueries.get());
        }
    }
    @Test void followsCnameAndRetriesTruncatedRepliesOverTcp()throws Exception {
        try(var dns=new DnsSmokeFixture((q,tcp)->{
            if(!tcp){var r=DnsSmokeFixture.response(q);r.getHeader().setFlag(Flags.TC);return r;}
            if(q.getQuestion().getName().toString().equals("alias.invalid."))return DnsSmokeFixture.response(q,new CNAMERecord(q.getQuestion().getName(),DClass.IN,60,Name.fromString("target.invalid.")));
            return loopback(q);
        })){
            assertEquals("127.0.0.1",resolver(dns.endpoint()).resolve("alias.invalid").get(4,TimeUnit.SECONDS)[0].getHostAddress());
            assertTrue(dns.udpQueries()>0);assertTrue(dns.tcpQueries()>0);
        }
    }
    @Test void triesOnlyConfiguredServersAndFailsWithoutSystemFallback()throws Exception {
        try(var dead=new DnsSmokeFixture((q,tcp)->null);var good=new DnsSmokeFixture((q,tcp)->loopback(q))){
            assertEquals("127.0.0.1",resolver(dead.endpoint()+","+good.endpoint()).resolve("fallback.invalid").get(4,TimeUnit.SECONDS)[0].getHostAddress());assertTrue(dead.udpQueries()>0);assertTrue(good.udpQueries()>0);
        }
        try(var denied=new DnsSmokeFixture((q,tcp)->{var r=DnsSmokeFixture.response(q);r.getHeader().setRcode(Rcode.NXDOMAIN);return r;})){
            var ex=assertThrows(ExecutionException.class,()->resolver(denied.endpoint()).resolve("www.google.com").get(3,TimeUnit.SECONDS));assertInstanceOf(UnknownHostException.class,ex.getCause());
        }
    }
    @Test void literalsAndLocalhostNeverReachCustomDns()throws Exception {
        try(var dns=new DnsSmokeFixture((q,tcp)->{throw new AssertionError("Unexpected DNS query");})){
            var resolver=resolver(dns.endpoint());assertEquals("127.0.0.1",resolver.resolve("127.0.0.1").get()[0].getHostAddress());assertTrue(resolver.resolve("[::1]").get()[0] instanceof Inet6Address);assertTrue(resolver.resolve("localhost").get()[0].isLoopbackAddress());assertEquals(0,dns.udpQueries());
        }
    }
    @Test void gatewayUsesCustomDnsAndLoadsOldConfigWithoutMigration()throws Exception {
        var file=folder.resolve("network.json");Files.writeString(file,"{\"mode\":\"DIRECT\",\"host\":\"\",\"port\":8080,\"connectMs\":1500,\"idleMs\":5000}");
        var n=new BrowserNetwork(file);try(var dns=new DnsSmokeFixture((q,tcp)->loopback(q));var server=BrowserNetworkTest.listener()){
            assertEquals(BrowserDns.Mode.SYSTEM,n.settings().dns().mode());
            n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.DIRECT,"",8080,1500,5000,BrowserDns.Settings.custom(dns.endpoint())),"","");
            var completed=new CompletableFuture<String>();Thread.startVirtualThread(()->{try(var s=server.accept()){completed.complete(BrowserNetworkTest.headers(s.getInputStream()));s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes());}catch(Exception ex){completed.completeExceptionally(ex);}});
            assertTrue(BrowserNetworkTest.request(n,"http://only-custom.invalid:"+server.getLocalPort()+"/").endsWith("OK"));assertTrue(completed.get(3,TimeUnit.SECONDS).startsWith("GET /"));
            var restored=new BrowserNetwork(file);try{assertEquals(n.settings().dns(),restored.settings().dns());}finally{restored.close();}
        }finally{n.close();}
    }
    @Test void proxyResolvesSiteNamesRemotelyWhileCustomDnsResolvesOnlyItsEndpoint()throws Exception {
        var names=ConcurrentHashMap.<String>newKeySet();var n=new BrowserNetwork(folder.resolve("proxy.json"));
        try(var dns=new DnsSmokeFixture((q,tcp)->{names.add(q.getQuestion().getName().toString());return loopback(q);});var server=BrowserNetworkTest.listener()){
            var received=new CompletableFuture<String>();Thread.startVirtualThread(()->{try(var s=server.accept()){received.complete(BrowserNetworkTest.headers(s.getInputStream()));s.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nConnection: close\r\n\r\nOK".getBytes());}catch(Exception ex){received.completeExceptionally(ex);}});
            n.apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"proxy-only.invalid",server.getLocalPort(),1500,5000,BrowserDns.Settings.custom(dns.endpoint())),"","");
            assertTrue(BrowserNetworkTest.request(n,"http://private-site.invalid/path").endsWith("OK"));assertTrue(received.get(3,TimeUnit.SECONDS).contains("http://private-site.invalid/path"));assertEquals(Set.of("proxy-only.invalid."),names);
        }finally{n.close();}
    }

    @Test void cancellingOneCallerDoesNotCancelSharedDnsLookup()throws Exception {
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        try(var dns=new DnsSmokeFixture((q,tcp)->{
            entered.countDown();
            if(!release.await(2,TimeUnit.SECONDS))throw new TimeoutException();
            return loopback(q);
        })){
            var r=resolver(dns.endpoint());
            var first=r.resolve("pending-cancel.invalid");
            assertTrue(entered.await(1,TimeUnit.SECONDS));
            var second=r.resolve("pending-cancel.invalid");
            try{assertTrue(first.cancel(false));}
            finally{release.countDown();}
            assertEquals("127.0.0.1",second.get(3,TimeUnit.SECONDS)[0].getHostAddress());
        }finally{release.countDown();}
    }
    @Test void concurrentDnsCallersOwnIndependentAddressArrays()throws Exception {
        var entered=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        try(var dns=new DnsSmokeFixture((q,tcp)->{
            entered.countDown();
            if(!release.await(2,TimeUnit.SECONDS))throw new TimeoutException();
            return loopback(q);
        })){
            var r=resolver(dns.endpoint());
            var first=r.resolve("pending-array.invalid");
            assertTrue(entered.await(1,TimeUnit.SECONDS));
            var second=r.resolve("pending-array.invalid");
            release.countDown();
            var a=first.get(3,TimeUnit.SECONDS);
            var b=second.get(3,TimeUnit.SECONDS);
            a[0]=null;
            assertEquals("127.0.0.1",b[0].getHostAddress());
            assertNotSame(a,b);
        }finally{release.countDown();}
    }
}
