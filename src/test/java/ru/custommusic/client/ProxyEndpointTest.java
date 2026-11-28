package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProxyEndpointTest {
    @Test void importsUrlOrPlainAddressAndMode() {
        var socks=ProxyEndpoint.parse(" socks5://127.0.0.1:1080 ",BrowserNetwork.Mode.DIRECT);
        assertEquals(BrowserNetwork.Mode.SOCKS5,socks.mode());assertEquals("127.0.0.1",socks.host());assertEquals(1080,socks.port());
        var http=ProxyEndpoint.parse("proxy.example:3128",BrowserNetwork.Mode.DIRECT);
        assertEquals(BrowserNetwork.Mode.HTTP,http.mode());assertEquals(3128,http.port());
        assertEquals(BrowserNetwork.Mode.HTTPS,ProxyEndpoint.parse("proxy.example:8443",BrowserNetwork.Mode.HTTPS).mode());
        assertEquals(1080,ProxyEndpoint.parse("socks5h://localhost",BrowserNetwork.Mode.DIRECT).port());
    }
    @Test void decodesCredentialsWithoutLeakingThemInDiagnostics() {
        var value=ProxyEndpoint.parse("https://alice%2Btest:s%40cr%3Aet@proxy.example:443",BrowserNetwork.Mode.DIRECT);
        assertEquals("alice+test",value.user());assertEquals("s@cr:et",value.password());
        assertFalse(value.toString().contains(value.user()));assertFalse(value.toString().contains(value.password()));
        assertEquals("a+b",ProxyEndpoint.parse("http://a+b:p@localhost",BrowserNetwork.Mode.DIRECT).user());
    }
    @Test void supportsBracketedIpv6() {
        var value=ProxyEndpoint.parse("socks5://[::1]:1088",BrowserNetwork.Mode.DIRECT);
        assertEquals("::1",value.host());assertEquals(1088,value.port());
    }
    @Test void rejectsNonProxyUrlsInvalidPortsAndControlCharacters() {
        for(String value:new String[]{"", "file:///C:/secret", "ftp://proxy.example:80", "http://proxy.example:0", "http://proxy.example:65536", "http://proxy.example/path", "http://proxy.example/?token=secret", "http://proxy.example/#secret", "socks5://u:p%0D%0A@localhost", "localhost:80\r\nX:secret"}) {
            var ex=assertThrows(IllegalArgumentException.class,()->ProxyEndpoint.parse(value,BrowserNetwork.Mode.DIRECT));
            assertEquals("proxy_endpoint",ex.getMessage());
        }
    }
}
