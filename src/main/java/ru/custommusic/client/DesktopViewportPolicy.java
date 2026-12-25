package ru.custommusic.client;
/** Full native desktop coordinates: fit before laying out windows, never scale the user's global GUI. */
final class DesktopViewportPolicy {
    enum Kind { STANDARD, SYSTEM, SETTINGS, FILES }
    record Bounds(int x,int y,int width,int height){}
    private DesktopViewportPolicy(){}
    static UiViewport fit(int w,int h,int percent){return UiViewport.fit(w,h,500,400,percent);}
    static Bounds clamp(UiViewport v,Kind kind,int x,int y,int w,int h){
        int maxW=v.width()-16,maxH=v.height()-60;
        int minW=kind==Kind.FILES?300:240;
        int minH=switch(kind){case FILES->300;case SYSTEM->190;case SETTINGS->166;default->150;};
        w=Math.clamp(w,Math.min(minW,maxW),maxW);h=Math.clamp(h,Math.min(minH,maxH),maxH);
        x=Math.clamp(x,4,Math.max(4,v.width()-w-4));y=Math.clamp(y,32,Math.max(32,v.height()-h-26));
        return new Bounds(x,y,w,h);
    }
    static int fileRows(int h){return Math.clamp((h-214)/18,1,6);}
    static int publishedRows(int h){return Math.clamp((h-166)/18,1,6);}
}
