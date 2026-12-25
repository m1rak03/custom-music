package ru.custommusic.client;
/** Content visibility, letterbox and brightness shared by the display's active content paths. */
final class DisplayVisualPolicy {
 private DisplayVisualPolicy(){}
 static boolean content(boolean enabled,int brightness,boolean permitted){return enabled&&brightness>0&&permitted;}
 static int dim(int argb,int brightness){int p=Math.clamp(brightness,0,100);return (argb&0xff000000)|((argb>>>16&255)*p/100<<16)|((argb>>>8&255)*p/100<<8)|(argb&255)*p/100;}
 /** The low-bandwidth desktop's original colors, dimmed before any geometry or text reaches the GPU. */
 enum DesktopFallbackTone {
  BACKDROP(0xff142d24), BAR(0xff0e211a), WINDOW_BODY(0xff324b40),
  ACTIVE_TITLE(0xff88b78b), INACTIVE_TITLE(0xff586f60), WINDOW_CONTENT(0xff1e3329),
  DESKTOP_LABEL(0xffe4f4df), APP_LABEL(0xfff9ffe9), MUSIC_LABEL(0xffd0ebd2),
  MUSIC_DETAIL(0xffc0d0c4), MINIMIZED_DOCK(0xff92a69a), ACTIVE_DOCK(0xffe8f3e6);
  private final int original;
  DesktopFallbackTone(int original){this.original=original;}
  int at(int brightness){return dim(original,brightness);}
 }
 static VideoFit.Size consoleFit(double w,double h,int aspect){return VideoFit.fit(w,h,aspect,16d/9);}
}
