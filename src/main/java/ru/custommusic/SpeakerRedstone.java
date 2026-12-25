package ru.custommusic;

/** Input and output are mutually exclusive; only a fresh edge can toggle the speaker. */
public final class SpeakerRedstone {
    public enum Mode {
        OFF,PULSE,COMPARATOR;
        static Mode read(int value){return value>=0&&value<values().length?values()[value]:OFF;}
        Mode next(){return values()[(ordinal()+1)%values().length];}
    }
    private Mode mode=Mode.OFF;
    private boolean sampled,lastHigh;

    Mode mode(){return mode;}
    void select(Mode mode){this.mode=mode==null?Mode.OFF:mode;sampled=false;lastHigh=false;}

    /** A missing neighborhood invalidates the baseline. A loaded high after that never creates a synthetic pulse. */
    boolean observe(Boolean high){
        if(mode!=Mode.PULSE)return false;
        if(high==null){sampled=false;return false;}
        boolean rise=sampled&&!lastHigh&&high;
        lastHigh=high;sampled=true;return rise;
    }

    int output(boolean enabled,int volume){
        return mode==Mode.COMPARATOR&&enabled?(15*Math.clamp(volume,0,100)+50)/100:0;
    }
}
