package ru.custommusic.client;
/** Content visibility, letterbox and brightness shared by the display's active content paths. */
final class DisplayVisualPolicy {
 private DisplayVisualPolicy(){}
 static boolean content(boolean enabled,int brightness,boolean permitted){return enabled&&brightness>0&&permitted;}
 static int dim(int argb,int brightness){int p=Math.clamp(brightness,0,100);return (argb&0xff000000)|((argb>>>16&255)*p/100<<16)|((argb>>>8&255)*p/100<<8)|(argb&255)*p/100;}
 static VideoFit.Size consoleFit(double w,double h,int aspect){return VideoFit.fit(w,h,aspect,16d/9);}
}
