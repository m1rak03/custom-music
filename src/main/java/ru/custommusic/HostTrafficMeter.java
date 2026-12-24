package ru.custommusic;

/** Count encoded JPEG payloads accepted for LOCAL submission by one current hosting lease.
 * Never measures socket delivery, viewer bandwidth, RTT, audio or other streams. */
public final class HostTrafficMeter {
    public record Window(long bytesPerSecond,long budgetBytesPerSecond,int accepted,int rejected){}
    private static final long SECOND=1_000_000_000L,MAX=5*SECOND;
    private boolean started;private long since,budget,bytes,last;private int accepted,rejected;
    private Window window;
    public void clear(){started=false;window=null;bytes=0;accepted=rejected=0;}
    /** Called by WebWallQualityController under that lease's existing synchronization. */
    public void sample(long now,long budgetPerSecond){
        if(budgetPerSecond<1){clear();return;}
        if(!started){started=true;since=now;budget=budgetPerSecond;return;}
        long dt=now-since;budget=Math.min(budget,budgetPerSecond);
        if(dt>=0&&dt<SECOND)return;
        window=dt>=SECOND&&dt<=MAX?new Window(Math.round(bytes*(double)SECOND/dt),budget,accepted,rejected):null;
        last=now;since=now;budget=budgetPerSecond;bytes=0;accepted=rejected=0;
    }
    public void completed(int size,boolean posted){
        if(!started||size<1||size>512*1024)return;
        if(posted){bytes+=size;accepted++;}else rejected++;
    }
    public Window read(long now){long age=now-last;return window!=null&&age>=0&&age<=MAX?window:null;}
}
