package ru.custommusic.client;

import java.util.List;

/** Opt-in GUI-only work reductions. No playback, socket, media or client-native frame policy. */
final class DesktopPerformancePolicy {
    record Bounds(int x,int y,int width,int height,boolean minimized){}
    record Stats(int drawn,int skipped,long skippedBrowserPolls){}
    enum Poll { NONE,DRAW,SKIP }
    private DesktopPerformancePolicy(){}
    static boolean quiet(boolean enabled,boolean idle,boolean presentation,boolean capture){
        return enabled&&idle&&!presentation&&!capture;
    }
    /** Content is clipped at x+4 ... x+w−4 and y+22 ... y+h−4.
     * A later window's opaque interior (inset 2) must contain ALL that clip.
     * No assumptions about overlapping rounded corners, shadows or partially covered views. */
    static boolean covered(List<Bounds> layers,int index,boolean enabled){
        if(!enabled||index<0||index>=layers.size())return false;
        var a=layers.get(index);
        if(a.minimized()||a.width()<=8||a.height()<=26)return false;
        long left=(long)a.x()+4,right=(long)a.x()+a.width()-4,top=(long)a.y()+22,bottom=(long)a.y()+a.height()-4;
        for(int i=index+1;i<layers.size();i++){
            var b=layers.get(i);
            if(!b.minimized()&&b.width()>4&&b.height()>4&&(long)b.x()+2<=left&&(long)b.y()+2<=top
                &&(long)b.x()+b.width()-2>=right&&(long)b.y()+b.height()-2>=bottom)return true;
        }
        return false;
    }
    /** The existing 10-tick UI address refresh cadence is preserved normally.
     * Eligible hidden UI address work uses 50 ticks; reopen causes one prompt refresh.
     * Counters record executed/skipped scheduled address UI operations, not FPS. */
    static final class AddressPoll {
        private boolean wasQuiet,refreshPending;
        private long drawn,skipped;
        Poll decide(int tick,boolean eligible,boolean quiet){
            if(wasQuiet&&!quiet)refreshPending=true;
            else if(quiet)refreshPending=false;
            wasQuiet=quiet;
            if(!eligible)return Poll.NONE;
            if(refreshPending){refreshPending=false;if(drawn<Long.MAX_VALUE)drawn++;return Poll.DRAW;}
            if(tick%10!=0)return Poll.NONE;
            if(quiet&&tick%50!=0){if(skipped<Long.MAX_VALUE)skipped++;return Poll.SKIP;}
            if(drawn<Long.MAX_VALUE)drawn++;return Poll.DRAW;
        }
        long drawn(){return drawn;}
        long skipped(){return skipped;}
    }
}
