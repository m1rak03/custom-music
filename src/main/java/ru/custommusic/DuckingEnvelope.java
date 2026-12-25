package ru.custommusic;
/** Numeric envelope only; sampled on the game thread. No stream or playback state. */
public final class DuckingEnvelope {
 public static final float FLOOR=.35f;
 private float from=1f,to=1f;
 private double started,duration;
 public float gain(double tick){if(duration<=0||tick>=started+duration)return to;if(tick<=started)return from;
  return (float)(from+(to-from)*(tick-started)/duration);}
 public void target(boolean active,double tick){
  float next=active?FLOOR:1f;if(next==to)return;
  from=gain(tick);to=next;started=tick;duration=active?5:10;
 }
}
