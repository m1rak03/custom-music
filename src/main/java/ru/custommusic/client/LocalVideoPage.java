package ru.custommusic.client;
import java.nio.charset.StandardCharsets;
/** File objects are owned by Chromium and never transmitted to Minecraft or read into a Java byte array. */
public final class LocalVideoPage {
 private LocalVideoPage(){}
 public static String url(){try(var in=LocalVideoPage.class.getResourceAsStream("/assets/custommusic/video/player.html")){
  if(in==null)throw new IllegalStateException("Missing local video UI");String html=new String(in.readAllBytes(),StandardCharsets.UTF_8).replace("__LANG__",net.minecraft.client.Minecraft.getInstance().options.languageCode.startsWith("ru")?"ru":"en");
  return "data:text/html;charset=utf-8,"+java.net.URLEncoder.encode(html,StandardCharsets.UTF_8).replace("+","%20");
 }catch(java.io.IOException e){throw new IllegalStateException("Local video UI unavailable",e);}}
 public static String shared(){try(var in=LocalVideoPage.class.getResourceAsStream("/assets/custommusic/video/shared.html")){if(in==null)throw new IllegalStateException("Missing shared video UI");String html=new String(in.readAllBytes(),StandardCharsets.UTF_8).replace("__LANG__",net.minecraft.client.Minecraft.getInstance().options.languageCode.startsWith("ru")?"ru":"en");
  try(var hlsIn=LocalVideoPage.class.getResourceAsStream("/assets/custommusic/video/hls.min.js")){
   if(hlsIn==null)throw new IllegalStateException("Missing HLS decoder");
   String js=new String(hlsIn.readAllBytes(),StandardCharsets.UTF_8).replace("</script","<\\/script");
   html=html.replace("<!--__HLS_LIBRARY__-->","<script>"+js+"</script>");
  }
  return "data:text/html;charset=utf-8,"+java.net.URLEncoder.encode(html,StandardCharsets.UTF_8).replace("+","%20");}catch(java.io.IOException ex){throw new IllegalStateException(ex);}}
 public static String channels(String list){try(var input=LocalVideoPage.class.getResourceAsStream("/assets/custommusic/video/hls.min.js")){
  if(input==null)throw new IllegalStateException("Missing HLS backend");String library=new String(input.readAllBytes(),StandardCharsets.UTF_8).replace("</script","<\\/script");String html=java.net.URLDecoder.decode(url().substring("data:text/html;charset=utf-8,".length()),StandardCharsets.UTF_8);
  var entries=new java.util.ArrayList<java.util.Map<String,String>>();for(String line:list.split("\n")){int split=line.indexOf('|');if(split>0)entries.add(java.util.Map.of("name",line.substring(0,split),"url",line.substring(split+1).strip()));}
  String play=net.minecraft.network.chat.Component.translatable("channels.custommusic.play").getString();String controls="<select id='tvchannels'></select><button id='tune'>"+play+"</button>";String script="const stations="+new com.google.gson.Gson().toJson(entries)+";let hls;const choice=document.querySelector('#tvchannels');stations.forEach((s,i)=>choice.add(new Option(s.name,i)));document.querySelector('#tune').onclick=()=>{let s=stations[+choice.value];if(!s)return;if(hls)hls.destroy();if(s.url.split('?')[0].endsWith('.m3u8')&&Hls.isSupported()){hls=new Hls({enableWorker:false,maxBufferLength:30,maxMaxBufferLength:60,backBufferLength:30});hls.loadSource(s.url);hls.attachMedia(video);hls.on(Hls.Events.MANIFEST_PARSED,()=>video.play().catch(()=>{}));hls.on(Hls.Events.ERROR,(e,data)=>info(data.details));}else{video.src=s.url;video.play().catch(e=>info(e.name));}};";
  html=html.replace("media-src blob: data:;","media-src blob: data: https: http:;connect-src https: http:;").replace("<header>","<header>"+controls).replace("<script>","<script>"+library+"</script><script>");html=html.replace("</script>","</script>");html=html.replace("</html>","");html+="<script>"+script+"</script>";return "data:text/html;charset=utf-8,"+java.net.URLEncoder.encode(html,StandardCharsets.UTF_8).replace("+","%20");
 }catch(java.io.IOException e){throw new IllegalStateException(e);}}}
