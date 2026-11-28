package ru.custommusic.testing;
import ru.custommusic.*;
import ru.custommusic.client.*;
import ru.custommusic.network.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import com.google.gson.*;

/** Opt-in disposable-world AV acceptance test. No live world, account or website is used. */
public final class AvDisplaySmoke {
 private static com.sun.net.httpserver.HttpServer http;
 private static Path root;private static BlockPos a,b;private static UUID id;private static int stage,ticks,total,port;
 private static List<BlockPos> speakers;private static String url;private static final AtomicBoolean muted=new AtomicBoolean();private static long firstFrames;private static int firstPeak;
 public static boolean done;public static final List<String> checks=new ArrayList<>();
 private static void check(boolean value,String text){if(!value)throw new IllegalStateException(text);}
 private static void edit(Minecraft mc,java.util.function.Consumer<net.minecraft.server.level.ServerLevel> fn){mc.getSingleplayerServer().execute(()->fn.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()).serverLevel()));}
 private static byte[] wave(){int frames=48000;var data=ByteBuffer.allocate(44+frames*4).order(ByteOrder.LITTLE_ENDIAN);data.put("RIFF".getBytes()).putInt(36+frames*4).put("WAVEfmt ".getBytes()).putInt(16).putShort((short)1).putShort((short)2).putInt(48000).putInt(192000).putShort((short)4).putShort((short)16).put("data".getBytes()).putInt(frames*4);for(int i=0;i<frames;i++)data.putShort((short)(Math.sin(i*2*Math.PI*440/48000)*10000)).putShort((short)(Math.sin(i*2*Math.PI*660/48000)*10000));return data.array();}
 public static void start(Minecraft mc,BlockPos wallA,BlockPos wallB)throws Exception{
  root=Path.of(System.getProperty("custommusic.oneJarRunRoot")).toRealPath();check(root.equals(mc.gameDirectory.toPath().toRealPath())&&Files.isRegularFile(root.resolve("ONEJAR_SMOKE_ALLOWED")),"Unsafe AV root");a=wallA;b=wallB;id=((WebDisplayEntity)mc.level.getBlockEntity(a)).surface;
  http=com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1",0),8);int httpPort=http.getAddress().getPort();byte[] wav=wave();
  http.createContext("/",e->{String path=e.getRequestURI().getPath();byte[] bytes;String type;
   if(path.equals("/tone.wav")){bytes=wav;type="audio/wav";}
   else if(path.equals("/state")){muted.set(e.getRequestURI().getQuery()!=null&&e.getRequestURI().getQuery().contains("routed=true")&&e.getRequestURI().getQuery().contains("play=true"));bytes=new byte[0];type="text/plain";}
   else if(path.equals("/media")){type="text/html";bytes=("<!doctype html><style>body{margin:0;background:#17334a;color:white;font:30px sans-serif}canvas{position:fixed;inset:0;width:100%;height:100%}button{position:fixed;left:10%;top:10%;width:30%;height:25%;font:30px sans-serif}</style><canvas id=c width=1280 height=720></canvas><audio id=audio loop src='/tone.wav'></audio><button onclick='audio.play()'>Play stereo</button><script>let n=0;setInterval(()=>{const x=c.getContext('2d');x.fillStyle='#17334a';x.fillRect(0,0,1280,720);x.fillStyle='#60cbbb';x.fillRect((n++*17)%1100,280,180,240);x.fillStyle='white';x.font='42px sans-serif';x.fillText('HD shared video + stereo '+n,50,640)},33);setInterval(()=>fetch('/state?routed='+!!window.__cmCastRouted+'&play='+!audio.paused),500)</script>").getBytes(java.nio.charset.StandardCharsets.UTF_8);}
   else{type="text/html";bytes=("<title>AV_READY</title><style>body{margin:0}iframe{border:0;width:100vw;height:100vh}</style><iframe src='http://localhost:"+httpPort+"/media'></iframe>").getBytes(java.nio.charset.StandardCharsets.UTF_8);}
   e.getResponseHeaders().set("Content-Type",type);e.sendResponseHeaders(200,bytes.length==0?-1:bytes.length);if(bytes.length>0)e.getResponseBody().write(bytes);e.close();});http.start();url="http://127.0.0.1:"+httpPort+"/av";
  speakers=List.of(a.east().north(2),a.east(2).north(2),a.north().above());
  edit(mc,l->{for(int x=-5;x<=5;x++)for(int z=-5;z<=2;z++){l.setBlockAndUpdate(a.offset(x,-1,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());if(z<0)for(int y=0;y<6;y++)l.setBlockAndUpdate(a.offset(x,y,z),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());}l.setBlockAndUpdate(a.north(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(a.east().north(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(a.east(2).north(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());for(var p:speakers){l.setBlockAndUpdate(p,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());var s=(SpeakerEntity)l.getBlockEntity(p);s.mediaPreferred=true;s.sync();}MediaNetworks.flush(l);var player=l.getServer().getPlayerList().getPlayer(mc.player.getUUID());WebWallNetwork.open(player,(WebDisplayEntity)l.getBlockEntity(a),a);});
 }
 public static void tick(Minecraft mc)throws Exception{
  if(++total>7000)throw new IllegalStateException("AV timed out, stage="+stage+" packets="+WebWallClient.audioPackets(id)+" peak="+WebWallClient.audioPeak(id)+" voices="+DesktopAudio.voices(id));ticks++;
  WebWallClient.observe((WebDisplayEntity)mc.level.getBlockEntity(a),true);WebWallClient.observe((WebDisplayEntity)mc.level.getBlockEntity(b),false);
  if(stage==0&&ticks>30&&WebWallClient.controls(id)){for(var p:speakers)check(id.equals(((SpeakerEntity)mc.level.getBlockEntity(p)).mediaComputerId),"Speaker did not select wired web wall");WebWallClient.command((WebDisplayEntity)mc.level.getBlockEntity(a),WebWallNetwork.NAVIGATE,0,0,0,0,0,0,url);stage=1;ticks=0;return;}
  if(stage==1&&ticks>80){WebWallClient.command((WebDisplayEntity)mc.level.getBlockEntity(a),WebWallNetwork.INPUT,1,.25,.2,0,0,0,"");WebWallClient.command((WebDisplayEntity)mc.level.getBlockEntity(a),WebWallNetwork.INPUT,2,.25,.2,0,0,0,"");stage=2;ticks=0;return;}
  if(stage==2&&ticks>100){int peak=WebWallClient.audioPeak(id);check(peak>500,"Captured PCM is silent; packets="+WebWallClient.audioPackets(id)+" peak="+peak);check(muted.get(),"Shared iframe did not route its native output away from the player");check(DesktopAudio.voices(id)==3,"Expected three spatial speaker voices");check(WebWallNetwork.receivedAudio(id)>0,"Server did not receive stereo PCM");checks.add("Cross-origin iframe HTML audio yields non-silent stereo PCM through real Chromium and the server; native output is routed to a zero-gain graph; 3 wired speakers play on host");firstPeak=peak;
   if(Boolean.getBoolean("custommusic.avViewerRequired")){try(var available=new java.net.ServerSocket(0)){port=available.getLocalPort();}mc.getSingleplayerServer().setUsesAuthentication(false);check(mc.getSingleplayerServer().publishServer(net.minecraft.world.level.GameType.CREATIVE,false,port),"LAN publish failed");var json=new JsonObject();json.addProperty("port",port);json.addProperty("surface",id.toString());Files.writeString(root.resolve("av-server.json"),json.toString());stage=3;ticks=0;}else{stage=4;ticks=0;}return;}
  if(stage==3){if(ticks%40==0)com.mojang.logging.LogUtils.getLogger().info("AV_HOST videoFrames={} revision={} pcm={} peak={}",WebWallNetwork.receivedFrames(id),BrowserSurfaceCapture.revision(WebWallClient.browser(id)),WebWallClient.audioPackets(id),WebWallClient.audioPeak(id));edit(mc,l->{for(var p:l.getServer().getPlayerList().getPlayers())if(!p.getUUID().equals(mc.player.getUUID()))if(p.position().distanceToSqr(a.getX()-1,a.getY(),a.getZ()-3)>1)p.teleportTo(a.getX()-1,a.getY(),a.getZ()-3);});var result=root.resolve("listener-result.json");if(Files.isRegularFile(result)){var json=JsonParser.parseString(Files.readString(result)).getAsJsonObject();check(json.get("result").getAsString().equals("PASS"),"Second real client failed: "+json);checks.add("Second actual Minecraft client over LAN TCP received HD frames and non-silent PCM, and played all 3 connected speakers without hosting a browser");stage=4;ticks=0;}return;}
  if(stage==4){edit(mc,l->{var one=(SpeakerEntity)l.getBlockEntity(speakers.get(0));one.volumePercent=0;one.sync();var two=(SpeakerEntity)l.getBlockEntity(speakers.get(1));two.enabled=false;two.sync();});stage=5;ticks=0;return;}
  if(stage==5&&ticks>40){check(DesktopAudio.voices(id)==1,"Volume zero / disabled speakers remained audible");checks.add("Per-speaker volume and power remove only their corresponding output");edit(mc,l->{var last=(SpeakerEntity)l.getBlockEntity(speakers.get(2));last.enabled=false;last.sync();});stage=6;ticks=0;return;}
  if(stage==6&&ticks>40){check(DesktopAudio.voices(id)==0,"Screen emitted sound without speakers");check(WebWallClient.audioPeak(id)>500&&muted.get(),"Speaker removal lost capture or restored local native sound");checks.add("Without enabled speakers there are no world audio voices; native browser remains routed to silence while shared PCM is retained");done=true;close();}
 }
 public static void close(){if(http!=null){http.stop(0);http=null;}}
}
