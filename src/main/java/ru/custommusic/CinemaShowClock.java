package ru.custommusic;
/** Vanilla daylight-clock slots. Scheduling never uses wall time or performs media I/O. */
public final class CinemaShowClock{
 private CinemaShowClock(){}
 public static long next(long now,int slot){
  if(now<0||slot<0||slot>=4)return -1;
  long delta=Math.floorMod(slot*6000L-now%24000,24000);
  if(delta==0)delta=24000;
  return now>Long.MAX_VALUE-delta?-1:now+delta;
 }
 public static int remainingMinutes(long due,long now){
  if(now<0||due<=now)return 0;
  long delta=due-now, hours=delta/1000;
  if(hours>Integer.MAX_VALUE/60)return Integer.MAX_VALUE;
  return (int)Math.min(Integer.MAX_VALUE,hours*60+(delta%1000*60+999)/1000);
 }
}
