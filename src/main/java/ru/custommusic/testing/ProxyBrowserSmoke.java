package ru.custommusic.testing;
import ru.custommusic.client.*;
import net.minecraft.client.Minecraft;
import java.nio.file.*;

/** Voluntary local upstream fixture; demonstrates routing, not a different geographical region. */
public final class ProxyBrowserSmoke {
 private static BrowserNetwork relay;
 public static boolean networkOpened;
 public static void start(Minecraft mc)throws Exception{
  if(!Boolean.getBoolean("custommusic.proxySmoke"))return;
  relay=new BrowserNetwork(mc.gameDirectory.toPath().resolve("test-upstream.json"));relay.apply(BrowserNetwork.DEFAULT,"","");
  BrowserNetwork.get().apply(new BrowserNetwork.Settings(BrowserNetwork.Mode.HTTP,"127.0.0.1",relay.port(),10000,60000),"","");
 }
 public static void finish(Minecraft mc)throws Exception{
  if(relay==null)return;
  Files.writeString(mc.gameDirectory.toPath().resolve("proxy-result.txt"),"Upstream HTTP proxy requests: "+relay.requestCount()+"; browser gateway requests: "+BrowserNetwork.get().requestCount()+". Local upstream does not change geographical region.");
  if(relay.requestCount()<(Boolean.getBoolean("custommusic.networkSettingsSmoke")?1:5))throw new IllegalStateException("Chromium did not use the configured upstream proxy");
  BrowserNetwork.get().apply(BrowserNetwork.DEFAULT,"","");relay.close();relay=null;
 }
}
