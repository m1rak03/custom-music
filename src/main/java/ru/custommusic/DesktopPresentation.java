package ru.custommusic;

/** Bounded, server-authoritative public state for a connected computer display.
 * This is not a pixel capture of the player's private GUI. */
public final class DesktopPresentation {
 public static final int BROWSER=0,MUSIC=1,DEVICES=2,VIDEO=3,SETTINGS=4,FILES=5,SYSTEM=6,COUNT=7;
 private DesktopPresentation(){}
 public static boolean valid(int app){return app>=0&&app<COUNT;}
 /** Presentation metadata must not mask an actively selected local VIDEO player. */
 public static boolean suppressComputerVideo(boolean sharedVideo,int presentedApp){
  return !sharedVideo&&presentedApp>BROWSER&&presentedApp!=VIDEO;
 }
 /** A selected video window wins over the shared-browser output on this client. */
 public static boolean preferVideoPlayer(int presentedApp){return presentedApp==VIDEO;}

 /** Device-provided titles may contain control characters or large untrusted metadata. */
 public static String safe(String value){
  if(value==null)return "";
  var s=new StringBuilder(Math.min(80,value.length()));
  for(int i=0;i<value.length()&&s.length()<80;i++){
   char c=value.charAt(i);if(!Character.isISOControl(c))s.append(c);
  }
  return s.toString();
 }
 public static String line(ComputerEntity c){return switch(c.presentationApp){
  case MUSIC -> safe(c.music.getString("Title"));
  case DEVICES -> Integer.toString(c.devices.size());
  default -> "";
 };}
 public static String detail(ComputerEntity c){return c.presentationApp==MUSIC
  ?(c.music.getBoolean("Playing")?"playing":"paused") :"";}
}
