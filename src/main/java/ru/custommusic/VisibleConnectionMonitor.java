package ru.custommusic;

/** Bounded monitor of this computer menu's authorized map replies. Stores counts, not positions,
 * addresses, names, timestamps of devices or other players' data. Unknown is not recovery. */
public final class VisibleConnectionMonitor {
    public static final int OVERLOAD=1, LOAD_RECOVERED=2, FEWER_ROUTES=4, ROUTES_RECOVERED=8;
    public enum Condition { CLEAR, OVER, UNKNOWN }
    /** The component budgets are config ceilings, not byte rates. A capped projection gives
     * a lower bound: above-budget is conclusive, below-budget is not. Zero means unavailable. */
    public record Reading(int cables,int devices,int links,int routes,int cableLimit,int deviceLimit,boolean partial) {
        public Reading {
            if(cables<0||devices<1||cables+devices>256||links<0||links>768||routes<0||routes>devices
                ||cableLimit<0||cableLimit>65536||deviceLimit<0||deviceLimit>4096)throw new IllegalArgumentException("Invalid visible load");
        }
        public Condition load(){
            if(cableLimit<1||deviceLimit<1)return Condition.UNKNOWN;
            if(cables>cableLimit||devices>deviceLimit)return Condition.OVER;
            return partial?Condition.UNKNOWN:Condition.CLEAR;
        }
    }
    private static final long MIN_SAMPLE=900,MAX_GAP=25_000,COOLDOWN=8_000;
    private final Latch load=new Latch(),routes=new Latch();
    private boolean seen;
    private long last;
    private int reference=-1;
    private static final class Latch {
        boolean on,notified;int run;long changed;
        void reset(){on=notified=false;run=0;}
        int update(boolean bad,long now,boolean notify,int up,int down){
            if(bad==on){run=0;return 0;}
            if(++run<2)return 0;
            run=2;
            if(notified&&now-changed<COOLDOWN)return 0;
            on=bad;run=0;changed=now;notified=true;
            return notify?(bad?up:down):0;
        }
    }
    public void reset(){seen=false;reference=-1;load.reset();routes.reset();}
    public int observe(Reading sample,long now,boolean notify){
        if(sample==null){reset();return 0;}
        if(seen){long span=now-last;if(span<0||span>MAX_GAP)reset();else if(span<MIN_SAMPLE)return 0;}
        seen=true;last=now;
        int events=0;
        if(sample.load()==Condition.UNKNOWN)load.run=0;
        else events|=load.update(sample.load()==Condition.OVER,now,notify,OVERLOAD,LOAD_RECOVERED);
        if(sample.partial()){reference=-1;routes.reset();}
        else {
            if(reference<0)reference=sample.routes();
            reference=Math.max(reference,sample.routes());
            events|=routes.update(sample.routes()<reference,now,notify,FEWER_ROUTES,ROUTES_RECOVERED);
        }
        return events;
    }
}
