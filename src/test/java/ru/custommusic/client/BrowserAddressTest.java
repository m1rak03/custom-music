package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class BrowserAddressTest {
    @Test void acceptsWebAddresses(){assertEquals("https://example.com",BrowserScreenBridge.normalize("example.com"));assertEquals("https://example.com/radio?q=a",BrowserScreenBridge.normalize("https://example.com/radio?q=a"));}
    @Test void rejectsNonWebAddressAndCredentials(){for(String url:new String[]{"file:///C:/secret","javascript:alert(1)","data:text/html,test","https://user:pass@example.com/"})assertThrows(IllegalArgumentException.class,()->BrowserScreenBridge.normalize(url));}
}
