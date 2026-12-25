package ru.custommusic.client;

/** The projector consumes an already-selected frame; it never creates or starts a media source. */
final class ProjectionPicture {
 private ProjectionPicture(){}
 static boolean linked(long anchor,Long assigned,boolean current,boolean facing,String status){
  return current&&facing&&assigned!=null&&assigned.longValue()==anchor&&"ready".equals(status);
 }
 static boolean content(boolean linked,boolean enabled,int brightness,boolean permitted){
  return linked&&enabled&&brightness>0&&permitted;
 }
 /** Zero on a powered optical link means an intentionally dark picture, not loss of signal. */
 static boolean black(boolean linked,boolean enabled,int brightness){return linked&&enabled&&brightness<=0;}
 static boolean relay(boolean content,boolean shared,String route,boolean endpoint){
  return content&&!shared&&"connected".equals(route)&&endpoint;
 }
 static int intensity(int percent){return Math.clamp(percent,0,100)*255/100;}
 static double captureAspect(int width,int height){return width>0&&height>0?width/(double)height:16d/9;}
}
