package ru.custommusic.testing;
import ru.custommusic.*;
import ru.custommusic.client.*;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import java.nio.file.*;
import java.util.*;
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class VideoSmoke {
 private static int stage,ticks;private static BrowserScreen screen;
 private static Object field(Object o,String n)throws Exception{var f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 private static void js(String code)throws Exception{Object b=field(screen,"browser");b.getClass().getMethod("executeJavaScript",String.class,String.class,int.class).invoke(b,code,"",0);}
 @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!Boolean.getBoolean("custommusic.videoSmoke"))return;var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||mc.getOverlay()!=null)return;try{ticks++;
  if(ticks>800)throw new IllegalStateException("Video timeout stage "+stage);
  if(stage==0){screen=new BrowserScreen(null,LocalVideoPage.url(),null,true);mc.setScreen(screen);stage=1;ticks=0;return;}
  if(stage==1&&ticks>40&&screen.hasBrowser()&&!screen.isBrowserLoading()){
   String data=Base64.getEncoder().encodeToString(Files.readAllBytes(mc.gameDirectory.toPath().resolve("test.mp4")));
   js("(()=>{let raw=atob('"+data+"'),bytes=Uint8Array.from(raw,c=>c.charCodeAt(0)),dt=new DataTransfer();dt.items.add(new File([bytes],'test.mp4',{type:'video/mp4'}));document.querySelector('#files').files=dt.files;document.querySelector('#files').dispatchEvent(new Event('change'));})()");stage=2;ticks=0;return;}
  if(stage==2&&ticks==60){js("document.title='CHECK '+JSON.stringify({time:v.currentTime,frames:v.getVideoPlaybackQuality().totalVideoFrames,width:v.videoWidth,error:v.error?.code,status:document.querySelector('#status').textContent})");return;}
  if(stage==2&&ticks>65){var tabs=(List<?>)field(screen,"tabs");String title=((BrowserTab)tabs.getFirst()).title;if(!title.startsWith("CHECK "))return;var p=com.google.gson.JsonParser.parseString(title.substring(6)).getAsJsonObject();if(p.get("frames").getAsInt()<2||p.get("width").getAsInt()<1)throw new IllegalStateException(title);Files.writeString(mc.gameDirectory.toPath().resolve("video-result.txt"),"PASS MP4 decoded: "+p);try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(mc.gameDirectory.toPath().resolve("video-player.png"));}js("document.querySelector('#pause').click();document.querySelector('#seek').value=2;document.querySelector('#seek').dispatchEvent(new Event('input'));document.querySelector('#volume').value=.3;document.querySelector('#volume').dispatchEvent(new Event('input'));");stage=3;ticks=0;return;}
  if(stage==3&&ticks>15){js("document.title='SEEK '+JSON.stringify({time:v.currentTime,paused:v.paused,volume:v.volume})");stage=4;ticks=0;return;}
  if(stage==4&&ticks>10){String title=((BrowserTab)((List<?>)field(screen,"tabs")).getFirst()).title;if(!title.startsWith("SEEK "))return;var p=com.google.gson.JsonParser.parseString(title.substring(5)).getAsJsonObject();if(!p.get("paused").getAsBoolean()||Math.abs(p.get("volume").getAsDouble()-.3)>.01||Math.abs(p.get("time").getAsDouble()-2)>.5)throw new IllegalStateException(title);Files.writeString(mc.gameDirectory.toPath().resolve("video-result.txt"),"\nPASS pause, seek and volume: "+p,StandardOpenOption.APPEND);screen.removed();stage=5;mc.stop();}
 }catch(Exception e){try{Files.writeString(mc.gameDirectory.toPath().resolve("video-result.txt"),"FAIL: "+e);}catch(Exception ignored){}mc.stop();stage=5;}}
}
