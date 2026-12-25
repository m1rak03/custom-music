package ru.custommusic;

/** One controller's explicitly enabled, bounded redstone fade. An external change relinquishes
 * control: never overwrite a signal that is no longer the last value this transition owned. */
public final class CinemaFade {
 private static final int IDLE=0,SHOW=1,RETURN=2,HELD=3;
 public record State(int phase,int before,int last) {}
 private int phase,before,last;
 public State snapshot(){return new State(phase,before,last);}
 public static CinemaFade from(State s){
  var f=new CinemaFade();
  if(s.phase()<IDLE||s.phase()>HELD||s.before()<0||s.before()>15||s.last()<0||s.last()>15){f.phase=HELD;return f;}
  f.phase=s.phase();f.before=s.before();f.last=s.last();return f;
 }
 public boolean idle(){return phase==IDLE;}
 public void idleTarget(int configured){if(phase==SHOW||phase==RETURN)before=Math.clamp(configured,0,15);}
 /** advance only on the real paced server tick, never on a GUI click. */
 public int update(boolean running,int observed,int show,boolean advance){
  observed=Math.clamp(observed,0,15);show=Math.clamp(show,0,15);
  if(phase==HELD){if(!running)phase=IDLE;return observed;}
  if(phase==IDLE){if(!running)return observed;phase=SHOW;before=last=observed;}
  if(observed!=last){phase=running?HELD:IDLE;return observed;}
  phase=running?SHOW:RETURN;
  int goal=running?show:before;
  if(advance)last+=Math.clamp(goal-last,-2,2);
  if(phase==RETURN&&last==goal)phase=IDLE;
  return last;
 }
}
