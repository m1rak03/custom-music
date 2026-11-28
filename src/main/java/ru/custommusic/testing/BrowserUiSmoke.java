package ru.custommusic.testing;

import ru.custommusic.*;
import ru.custommusic.client.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import com.google.gson.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.lwjgl.glfw.GLFW;

/** Real CEF integration checks. Excluded from the distributed mod. Never signs into accounts. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class BrowserUiSmoke {
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static int stage,ticks,total,site,probeId;
    private static BrowserScreen browser;
    private static Path folder;
    private static double audioTime,videoTime;
    private static MusicSound mp3,radio;
    private static final StringBuilder report=new StringBuilder();
    private static final String[] sites={"https://example.com/","https://www.youtube.com/watch?v=jNQXAC9IVRw","https://music.yandex.ru/","https://open.spotify.com/"};
    private static Object field(Object o,String name)throws Exception{var f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);}
    private static void check(boolean yes,String message){if(!yes)throw new IllegalStateException(message);}
    private static void js(String code)throws Exception{Object surface=field(browser,"browser");surface.getClass().getMethod("executeJavaScript",String.class,String.class,int.class).invoke(surface,code,"",0);}
    private static void probe()throws Exception{js("document.title='PROBE '+btoa(unescape(encodeURIComponent(JSON.stringify({id:"+(++probeId)+",url:location.href.slice(0,180),text:(document.body?.innerText||'').slice(0,700),userAgent:navigator.userAgent,audio:Array.from(document.querySelectorAll('audio')).map(e=>({time:e.currentTime,paused:e.paused,volume:e.volume,ready:e.readyState,error:e.error?.code})),video:Array.from(document.querySelectorAll('video')).map(e=>({time:e.currentTime,paused:e.paused,volume:e.volume,ready:e.readyState,error:e.error?.code,width:e.videoWidth,frames:e.getVideoPlaybackQuality?.().totalVideoFrames})),wave:document.createElement('audio').canPlayType('audio/wav'),mp3:document.createElement('audio').canPlayType('audio/mpeg'),webm:document.createElement('video').canPlayType('video/webm; codecs=\"vp8,vorbis\"'),h264:document.createElement('video').canPlayType('video/mp4; codecs=\"avc1.42E01E\"'),eme:!!navigator.requestMediaKeySystemAccess,input:document.querySelector('#input')?.value,scroll:scrollY}))))");}
    private static JsonObject result()throws Exception{var tabs=(List<?>)field(browser,"tabs");String title=((BrowserTab)tabs.get(browser.activeTab())).title;if(!title.startsWith("PROBE "))return null;var obj=JsonParser.parseString(new String(Base64.getDecoder().decode(title.substring(6)),StandardCharsets.UTF_8)).getAsJsonObject();return obj.get("id").getAsInt()==probeId?obj:null;}
    private static void navigate(String url)throws Exception{EditBox address=(EditBox)field(browser,"address");browser.keyPressed(GLFW.GLFW_KEY_L,0,GLFW.GLFW_MOD_CONTROL);address.setValue(url);browser.keyPressed(GLFW.GLFW_KEY_ENTER,0,0);}
    private static void capture(String name)throws Exception{var mc=Minecraft.getInstance();try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(folder.resolve(name+".png"));}}
    private static String fixture(){
        int frames=44100*3;ByteBuffer wav=ByteBuffer.allocate(44+frames*2).order(ByteOrder.LITTLE_ENDIAN);wav.put("RIFF".getBytes(StandardCharsets.US_ASCII)).putInt(36+frames*2).put("WAVEfmt ".getBytes(StandardCharsets.US_ASCII)).putInt(16).putShort((short)1).putShort((short)1).putInt(44100).putInt(88200).putShort((short)2).putShort((short)16).put("data".getBytes(StandardCharsets.US_ASCII)).putInt(frames*2);for(int i=0;i<frames;i++)wav.putShort((short)(Math.sin(i*2*Math.PI*440/44100)*1500));
        String html="""
            <html><meta charset='utf-8'><style>body{margin:0;background:#e8f0fe;font:18px Arial;color:#202124}button{position:absolute;left:20px;top:20px;width:220px;height:34px}#input{position:absolute;left:20px;top:72px;width:220px;height:28px}video{position:absolute;left:270px;top:20px;width:240px;height:135px}.long{height:2200px;padding:190px 20px}canvas{display:none}</style>
            <button id='play'>PLAY HTML5 audio + video</button><input id='input' placeholder='Keyboard / clipboard'><video id='video' controls loop></video><audio id='audio' loop></audio><canvas width='240' height='135'></canvas><div class='long'><h2>CustomMusic Chromium</h2><p>Real HTML5 WAV audio and recorded VP8 WebM video.</p><p>Scroll, tabs, bookmarks, history, volume and zoom.</p><a href='https://example.com/'>Example website</a></div>
            <script>const a=document.querySelector('audio'),v=document.querySelector('video'),c=document.querySelector('canvas'),ctx=c.getContext('2d');a.src='data:audio/wav;base64,WAVE';let n=0;setInterval(()=>{ctx.fillStyle=['#4285f4','#34a853','#fbbc04'][n++%3];ctx.fillRect(0,0,240,135);ctx.fillStyle='white';ctx.font='24px Arial';ctx.fillText('HTML5 video '+n,15,75)},66);let chunks=[],rec=new MediaRecorder(c.captureStream(15),{mimeType:'video/webm;codecs=vp8'});rec.ondataavailable=e=>chunks.push(e.data);rec.onstop=()=>{v.src=URL.createObjectURL(new Blob(chunks,{type:'video/webm'}));document.title='Fixture ready'};rec.start();setTimeout(()=>rec.stop(),1500);document.querySelector('#play').onclick=()=>{a.play();v.play()};</script></html>
            """.replace("WAVE",Base64.getEncoder().encodeToString(wav.array()));
        return "data:text/html;charset=utf-8,"+java.net.URLEncoder.encode(html,StandardCharsets.UTF_8).replace("+","%20");
    }
    private static void startSounds(Minecraft mc)throws Exception{
        Path path=folder.resolve("silence.mp3");byte[] frame=new byte[417];frame[0]=(byte)255;frame[1]=(byte)251;frame[2]=(byte)144;try(var out=Files.newOutputStream(path)){for(int i=0;i<6000;i++)out.write(frame);}
        MusicEntity e=new MusicEntity(mc.player.blockPosition(),CustomMusic.PLAYER.get().defaultBlockState());e.setLevel(mc.level);var disc=new net.minecraft.world.item.ItemStack(CustomMusic.DISC.get());DiscData.write(disc,UUID.randomUUID().toString(),"Browser regression",150000);e.setItem(0,disc);e.playing=true;e.startedTick=mc.level.getGameTime();mp3=new MusicSound(e,path);mc.getSoundManager().play(mp3);
        MusicEntity r=new MusicEntity(mc.player.blockPosition().east(),CustomMusic.RADIO.get().defaultBlockState());r.setLevel(mc.level);r.radioUrl="https://ice1.somafm.com/groovesalad-128-mp3";r.playing=true;r.startedTick=mc.level.getGameTime();radio=new MusicSound(r,null);mc.getSoundManager().play(radio);
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){if(!Boolean.getBoolean("custommusic.browserSmoke")||Boolean.getBoolean("custommusic.networkSettingsSmoke"))return;var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null||mc.getOverlay()!=null)return;
        try{
            if(++total>6500)throw new IllegalStateException("Browser timeout stage="+stage);
            if(stage==0){folder=mc.gameDirectory.toPath().resolve("browser-captures");Files.createDirectories(folder);mc.options.pauseOnLostFocus=false;ProxyBrowserSmoke.start(mc);browser=new BrowserScreen(null,fixture());mc.setScreen(browser);GLFW.glfwHideWindow(mc.getWindow().getWindow());browser.profile().zoom(100);stage=1;ticks=0;return;}
            ticks++;if(ticks%100==0)LOG.info("BROWSER_STAGE {} ticks={} url={} title={}",stage,ticks,browser.browserUrl().substring(0,Math.min(100,browser.browserUrl().length())),((BrowserTab)((List<?>)field(browser,"tabs")).get(browser.activeTab())).title.substring(0,Math.min(40,((BrowserTab)((List<?>)field(browser,"tabs")).get(browser.activeTab())).title.length())));
            if(stage==1){if(ticks<65||!browser.hasBrowser()||browser.browserTextureId()<=0)return;double scale=mc.getWindow().getGuiScale();browser.mouseClicked(4+60/scale,80+35/scale,0);browser.mouseReleased(4+60/scale,80+35/scale,0);startSounds(mc);stage=2;ticks=0;return;}
            if(stage==2&&ticks==40){probe();return;}
            if(stage==2&&ticks>45){var p=result();if(p==null)return;check(!p.getAsJsonArray("audio").isEmpty()&&!p.getAsJsonArray("video").isEmpty(),"Missing HTML5 fixture");var a=p.getAsJsonArray("audio").get(0).getAsJsonObject();var v=p.getAsJsonArray("video").get(0).getAsJsonObject();check(!a.get("paused").getAsBoolean()&&!v.get("paused").getAsBoolean(),"HTML5 media did not start: "+p);audioTime=a.get("time").getAsDouble();videoTime=v.get("time").getAsDouble();report.append("INITIAL HTML5: ").append(p).append('\n');browser.setMediaVolume(35);stage=3;ticks=0;return;}
            if(stage==3&&ticks==15){probe();return;}
            if(stage==3&&ticks>20){var p=result();if(p==null)return;var a=p.getAsJsonArray("audio").get(0).getAsJsonObject();var v=p.getAsJsonArray("video").get(0).getAsJsonObject();check(Math.abs(a.get("volume").getAsDouble()-.35)<.01&&Math.abs(v.get("volume").getAsDouble()-.35)<.01,"HTML5 volume");check(a.get("time").getAsDouble()!=audioTime&&v.get("time").getAsDouble()!=videoTime&&v.get("frames").getAsInt()>1,"Playback time/frames did not advance");check(mc.getSoundManager().isActive(mp3)&&mp3.error.isEmpty(),"MP3 active="+mc.getSoundManager().isActive(mp3)+" error="+mp3.error);report.append("PLAYING HTML5 + MP3: ").append(p).append(" radioActive=").append(mc.getSoundManager().isActive(radio)).append(" radioError=").append(radio.error).append('\n');capture("01-media");double scale=mc.getWindow().getGuiScale();browser.mouseClicked(4+60/scale,80+85/scale,0);browser.mouseReleased(4+60/scale,80+85/scale,0);for(char c:"keyboard".toCharArray())browser.charTyped(c,0);browser.mouseScrolled(4+100/scale,80+130/scale,0,-3);stage=4;ticks=0;return;}
            if(stage==4&&ticks==12){probe();return;}
            if(stage==4&&ticks>18){var p=result();if(p==null)return;check(p.get("input").getAsString().equals("keyboard"),"Keyboard input: "+p);check(p.get("scroll").getAsDouble()>0,"Mouse wheel did not scroll");report.append("INPUT AND SCROLL PASS\n");browser.keyPressed(GLFW.GLFW_KEY_EQUAL,0,GLFW.GLFW_MOD_CONTROL);check(browser.profile().zoom()>100,"Zoom setting");browser.openTab("https://example.com/");check(browser.tabCount()==2&&browser.liveSurfaceCount()==1,"Tabs must use one live CEF surface");stage=5;ticks=0;return;}
            if(stage==5&&ticks>100&&!browser.isBrowserLoading()){if(browser.profile().bookmarked(browser.browserUrl()))browser.profile().toggleBookmark(browser.browserUrl(),"Example");browser.keyPressed(GLFW.GLFW_KEY_D,0,GLFW.GLFW_MOD_CONTROL);check(browser.profile().bookmarked(browser.browserUrl()),"Bookmark");browser.keyPressed(GLFW.GLFW_KEY_B,0,GLFW.GLFW_MOD_CONTROL);stage=6;ticks=0;return;}
            if(stage==6&&ticks>10){capture("02-bookmarks");browser.keyPressed(GLFW.GLFW_KEY_ESCAPE,0,0);browser.selectTab(0);check(browser.tabCount()==2&&browser.liveSurfaceCount()==1,"Restoring discarded tab count="+browser.tabCount()+" live="+browser.liveSurfaceCount()+" disposed="+field(browser,"disposed")+" failure="+browser.failureText()+" screen="+mc.screen);stage=7;ticks=0;return;}
            if(stage==7&&ticks==65){probe();return;}
            if(stage==7&&ticks>70){var p=result();if(p==null)return;check(p.getAsJsonArray("audio").get(0).getAsJsonObject().get("paused").getAsBoolean(),"Discarded audio resumed without user gesture");report.append("DISCARD/RESTORE PASS: inactive native browser closed; restored media paused\n");browser.closeTab(0);check(browser.tabCount()==1,"Tab close");navigate(sites[0]);stage=8;ticks=0;return;}
            if(stage==8&&ticks==220){probe();return;}
            if(stage==8&&ticks>230){var p=result();if(p==null&&ticks<300)return;report.append("SITE OPEN ").append(sites[site]).append(" url=").append(browser.browserUrl()).append(" diagnostics=").append(p).append('\n');capture("site-"+site+"-open");if(site>0){double scale=mc.getWindow().getGuiScale();browser.mouseClicked(browser.width/2.0,80+60/scale,0);browser.mouseReleased(browser.width/2.0,80+60/scale,0);js("document.querySelector('.ytp-play-button')?.click();document.querySelectorAll('audio,video').forEach(e=>e.play().catch(()=>{}));");}stage=9;ticks=0;return;}
            if(stage==9&&ticks==100){probe();return;}
            if(stage==9&&ticks>110){var p=result();if(p==null&&ticks<150)return;report.append("SITE PLAY ATTEMPT ").append(sites[site]).append(" diagnostics=").append(p).append('\n');capture("site-"+site+"-play");if(++site<sites.length){navigate(sites[site]);stage=8;ticks=0;}else{browser.keyPressed(GLFW.GLFW_KEY_H,0,GLFW.GLFW_MOD_CONTROL);stage=10;ticks=0;}return;}
            if(stage==10&&ticks>10&&Boolean.getBoolean("custommusic.proxySmoke")&&!ProxyBrowserSmoke.networkOpened){ProxyBrowserSmoke.networkOpened=true;browser.openNetwork();ticks=0;return;}
            if(stage==10&&ticks>10){capture("03-history");report.append("RADIO FINAL active=").append(mc.getSoundManager().isActive(radio)).append(" error=").append(radio.error).append(" status=").append(LiveRadioStream.status("https://ice1.somafm.com/groovesalad-128-mp3")).append('\n');check(browser.profile().history().size()>0,"History empty");if(Boolean.getBoolean("custommusic.proxySmoke"))capture("04-network");ProxyBrowserSmoke.finish(mc);browser.removed();check(browser.liveSurfaceCount()==0,"CEF surface leaked");check(mc.getSoundManager().isActive(mp3),"Closing browser stopped MP3");mp3.dispose();radio.dispose();report.append("PASS: desktop browser, HTML5 frames/audio time, volume, input, scrolling, zoom, tabs/discard, bookmarks/history persistence, independent MP3 lifecycle. Site availability recorded separately.\n");Files.writeString(folder.resolve("result.txt"),report);LOG.info("BROWSER_UI_SMOKE PASS");stage=11;mc.stop();}
        }catch(Exception ex){LOG.error("BROWSER_UI_SMOKE FAIL",ex);try{Files.writeString(folder.resolve("result.txt"),report+"\nFAIL: "+ex);}catch(Exception ignored){}if(mp3!=null)mp3.dispose();if(radio!=null)radio.dispose();stage=11;mc.stop();}
    }
}
