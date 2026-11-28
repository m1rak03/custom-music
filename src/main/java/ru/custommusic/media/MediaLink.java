package ru.custommusic.media;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/** Unwrap common search-engine redirects without fetching arbitrary remote content. */
public final class MediaLink {
 private MediaLink() {}
 public static String unwrap(String input) {
  if(input==null||input.length()>2048)return input;
  try {
   URI u=URI.create(input);
   String host=u.getHost();
   if(host==null||!(host.equalsIgnoreCase("google.com")||host.toLowerCase(java.util.Locale.ROOT).endsWith(".google.com")))return input;
   if(!"/url".equals(u.getPath())||u.getRawQuery()==null)return input;
   for(String arg:u.getRawQuery().split("&")) {
    int sep=arg.indexOf('=');if(sep<1)continue;
    String key=arg.substring(0,sep);
    if(!key.equals("url")&&!key.equals("q"))continue;
    String target=URLDecoder.decode(arg.substring(sep+1),StandardCharsets.UTF_8);
    if(target.length()>2048||!ru.custommusic.SharedPlayback.validUrl(target))return input;
    return target;
   }
  }catch(IllegalArgumentException ignored){}
  return input;
 }
 /** A website landing page requires the shared browser, not an HTMLVideoElement. */
 public static boolean likelyPage(String url) {
  try {String path=URI.create(unwrap(url)).getPath().toLowerCase(java.util.Locale.ROOT);
   if(path.endsWith(".mp4")||path.endsWith(".m4v")||path.endsWith(".webm")||path.endsWith(".m3u8")||path.endsWith(".mpd")||path.endsWith(".mov")||path.endsWith(".ogg"))return false;
   String host=URI.create(unwrap(url)).getHost();
   if(host==null)return true;
   String h=host.toLowerCase(java.util.Locale.ROOT);
   if(h.equals("1tv.ru")||h.endsWith(".1tv.ru")||h.equals("youtube.com")||h.endsWith(".youtube.com")||h.equals("google.com")||h.endsWith(".google.com"))return true;
   // Unknown extensionless endpoints may be direct HTTP streams; let the player try.
   return false;
  }catch(Exception e){return true;}
 }
}
