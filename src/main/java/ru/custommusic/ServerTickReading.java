package ru.custommusic;

/** Numeric allowlist of server simulation timing, never player/device/host information.
 * Units are microseconds per tick; -1 means unavailable. Tick count is not wall-clock uptime. */
public record ServerTickReading(int processedTicks,long averageMicros,long budgetMicros,Mode mode) {
    public enum Mode { NORMAL,FROZEN,STEPPING,SPRINTING,UNKNOWN }
    private static final int WARMUP_TICKS=100;
    // A rejected pathological value is displayed as unavailable, never clamped to a fictitious measurement.
    private static final long MAX_MICROS=600_000_000L;
    public ServerTickReading{
        if(processedTicks< -1||!valid(averageMicros)||!valid(budgetMicros)||mode==null||
            processedTicks<WARMUP_TICKS&&averageMicros!=-1)throw new IllegalArgumentException("Invalid server timing reading");
    }
    private static boolean valid(long micros){return micros==-1||micros>0&&micros<=MAX_MICROS;}
    private static long measuredMicros(long nanos){
        return nanos<=0||nanos>MAX_MICROS*1000L?-1:Math.max(1,nanos/1000);
    }
    public static ServerTickReading measured(int ticks,long averageNanos,long budgetNanos,Mode mode){
        return new ServerTickReading(ticks<0?-1:ticks,ticks<WARMUP_TICKS?-1:measuredMicros(averageNanos),
            measuredMicros(budgetNanos),mode==null?Mode.UNKNOWN:mode);
    }
    /** A recent mean is compared only in normal (not paused/sprinting) mode. */
    public boolean overBudget(){return mode==Mode.NORMAL&&averageMicros>0&&budgetMicros>0&&averageMicros>budgetMicros;}
}
