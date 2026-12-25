package ru.custommusic;

/** Exact day-time trigger; no catch-up (sleep, unloaded chunks), and no repeat on clock rollback. */
public final class DailyEquipmentSchedule {
    private int tick = 18000;
    private boolean armed;
    private long lastAttempt = -1;
    public int tick(){ return tick; }
    public boolean armed(){ return armed; }
    public long lastAttempt(){ return lastAttempt; }
    public void setTick(int value){ if (value < 0 || value >= 24000) throw new IllegalArgumentException("day tick"); tick=value; disarm(); }
    public void arm(){ armed=true; }
    public void disarm(){ armed=false; }
    public boolean take(long time){
        if(!armed || time<0 || time%24000!=tick || time/24000<=lastAttempt) return false;
        lastAttempt=time/24000;
        return true;
    }
    public static DailyEquipmentSchedule restore(int tick,boolean armed,long last){
        var s=new DailyEquipmentSchedule();
        if(tick<0||tick>=24000||last< -1)return s;
        s.tick=tick;s.armed=armed;s.lastAttempt=last;
        return s;
    }
}
