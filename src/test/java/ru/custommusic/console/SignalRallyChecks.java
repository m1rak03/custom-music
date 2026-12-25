package ru.custommusic.console;
import java.util.*;
public final class SignalRallyChecks {
 static int n;
 static void ok(boolean b){if(!b)throw new AssertionError("case "+(n+1));n++;}
 public static void main(String[] args){run();System.out.println(n+" racing checks passed");}
 static void run(){
  var rec=new ConsoleRecords();var g=new SignalRally(rec);
  ok(g.stage()==0&&g.stages()==3);g.restart(2);ok(g.stage()==0);
  for(int i=0;i<80;i++)g.tick(0);ok(g.distance()==0&&g.speed()==0);
  for(int i=0;i<35;i++)g.tick(ConsoleGame.UP);ok(g.speed()>0&&g.distance()>0);
  double v=g.speed();for(int i=0;i<15;i++)g.tick(ConsoleGame.DOWN);ok(g.speed()<v);
  double x=g.carX();for(int i=0;i<12;i++)g.tick(ConsoleGame.LEFT|ConsoleGame.UP);ok(g.carX()<x);
  g.restart(0);for(int i=0;i<200;i++)g.tick(ConsoleGame.UP|ConsoleGame.LEFT);ok(!g.finished()&&g.penalties()>0);
  g.restart(0);for(int s=0;s<3;s++){
   g.restart(s);ok(g.stage()==s);
   var other=new SignalRally(rec);other.restart(s);
   var pixels=new HashSet<Integer>();
   for(int i=0;i<5500&&!g.finished();i++){
    double target=g.guideTarget();int controls=ConsoleGame.UP;
    if(g.carX()>target+.8)controls|=ConsoleGame.LEFT;else if(g.carX()<target-.8)controls|=ConsoleGame.RIGHT;
    g.tick(controls);other.tick(controls);
    if(i%30==0)pixels.add(Arrays.hashCode(g.frame().bytes()));
   }
   ok(g.finished()&&g.progress()==100&&g.checkpoints()==3);ok(g.elapsed()>0&&rec.best(s)==g.elapsed());
   ok(other.finished()&&other.elapsed()==g.elapsed());ok(pixels.size()>5);ok(g.frame().bytes().length==ConsoleFrame.W*ConsoleFrame.H);
   int saved=g.elapsed();for(int i=0;i<50;i++)g.tick(ConsoleGame.UP);ok(g.elapsed()==saved);
  }
  var prior=rec.best(0);g.restart(0);ok(!g.finished()&&g.elapsed()==0&&g.progress()==0);ok(rec.best(0)==prior);
  ok(SignalRally.trackLength(0)!=SignalRally.trackLength(1)&&SignalRally.trackLength(1)!=SignalRally.trackLength(2));
 }
}
