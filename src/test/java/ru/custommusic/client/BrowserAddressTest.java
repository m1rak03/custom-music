package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class BrowserAddressTest {
    @Test void acceptsWebAddresses(){assertEquals("https://example.com",BrowserScreenBridge.normalize("example.com"));assertEquals("https://example.com/radio?q=a",BrowserScreenBridge.normalize("https://example.com/radio?q=a"));}
    @Test void rejectsNonWebAddressAndCredentials(){for(String url:new String[]{"file:///C:/secret","javascript:alert(1)","data:text/html,test","https://user:pass@example.com/"})assertThrows(IllegalArgumentException.class,()->BrowserScreenBridge.normalize(url));}

    @Test void bareHostPortsAndIpv6AreAddressesNotSchemesOrSearches(){
        for(String target:new String[]{"localhost:8080/path","example.com:8443/path","[::1]:8443/path","127.0.0.1:8080/path","[::1]"}){
            assertEquals("https://"+target,BrowserScreenBridge.normalize(target),target);
            assertEquals("https://"+target,BrowserScreenBridge.omnibox(target),target);
        }
        assertEquals("https://LOCALHOST",BrowserScreenBridge.omnibox("LOCALHOST"));
        assertTrue(BrowserScreenBridge.omnibox("localhostish").startsWith("https://www.google.com/search?q="));
        assertThrows(IllegalArgumentException.class,()->BrowserScreenBridge.normalize("javascript:123"));
    }
    @Test void rejectsOutOfRangeHttpPortsBeforeNavigation(){
        for(String target:new String[]{"https://example.com:0/","https://example.com:65536/","http://[::1]:65536/","localhost:0"})
            assertThrows(IllegalArgumentException.class,()->BrowserScreenBridge.normalize(target),target);
    }
}
