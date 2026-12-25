package ru.custommusic.console;
import java.util.Arrays;
public final class RelayWorkshopChecks {
 static int n;
 static void ok(boolean v){if(!v)throw new AssertionError("case "+(n+1));n++;}
 public static void main(String[] args){run();System.out.println(n+" workshop checks passed");}
 private static int mask(char c){return switch(c){case 'L'->ConsoleGame.LEFT;case 'R'->ConsoleGame.RIGHT;case 'U'->ConsoleGame.UP;case 'D'->ConsoleGame.DOWN;case 'S'->ConsoleGame.A;default->throw new IllegalArgumentException();};}
 private static void send(RelayWorkshop g,char c){int m=mask(c);for(int i=0;i<5;i++)g.tick(m);for(int i=0;i<5;i++)g.tick(0);}
 private static void steps(RelayWorkshop g,String sequence){for(char c:sequence.toCharArray())send(g,c);}
 private static void networkSteps(RelayWorkshop g,String sequence){
  var pad=java.util.UUID.randomUUID();var nonce=java.util.UUID.randomUUID();var input=new ConsoleInput(pad,nonce);
  int seq=0,tick=1;
  for(char c:sequence.toCharArray())for(int i=0;i<10;i++,tick++){
   if(i%2==0)ok(input.accept(pad,nonce,seq++,tick,i<6?mask(c):0));
   g.tick(input.mask(tick));
  }
 }
 static void run(){
  var rec=new ConsoleRecords();var g=new RelayWorkshop(rec);
  ok(g.stage()==0&&g.stages()==3);g.restart(2);ok(g.stage()==0&&!g.stageAvailable(1));
  steps(g,"L");ok(g.botX(0)==1&&g.botY(0)==1);
  steps(g,"S");ok(g.activeBot()==1);for(int i=0;i<30;i++)g.tick(ConsoleGame.A);ok(g.activeBot()==0);for(int i=0;i<30;i++)g.tick(ConsoleGame.A);ok(g.activeBot()==0);g.restart(0);
  steps(g,"RRRDD");ok(g.gate(0)&&g.botX(0)==4&&g.botY(0)==3);
  steps(g,"S");ok(g.activeBot()==1);steps(g,"RRRRUURRRRDD");ok(g.botX(1)==9&&g.botY(1)==5&&!g.finished());
  steps(g,"SRRRRRUU");ok(g.finished()&&g.progress()==100&&rec.best(8)>0);
  int first=g.elapsed();for(int i=0;i<100;i++)g.tick(ConsoleGame.UP);ok(g.elapsed()==first);
  g.restart(1);ok(g.stage()==1&&g.activeBot()==0);
  steps(g,"DDDRRU");ok(g.crateAt(3,2)&&!g.gate(0));
  steps(g,"DR");ok(g.gate(0));
  steps(g,"SRRRRUURRRRDD");ok(g.botX(1)==9&&g.botY(1)==5);
  steps(g,"SRURRRRUU");ok(g.finished()&&rec.best(9)>0);
  g.restart(2);ok(g.stage()==2&&!g.gate(0)&&!g.gate(1));
  steps(g,"RDD");ok(g.gate(0));steps(g,"SRRUURRDD");ok(g.crateAt(5,5)&&g.gate(1));
  ok(g.botX(1)==5&&g.botY(1)==4);
  steps(g,"RURRRDD");ok(g.botX(1)==9&&g.botY(1)==5);
  steps(g,"SRRRRRRRUU");ok(g.finished()&&rec.best(10)>0);
  ok(g.frame().bytes().length==ConsoleFrame.W*ConsoleFrame.H);
  var fresh=new RelayWorkshop(new ConsoleRecords());fresh.restart(0);steps(fresh,"RRRDD");steps(fresh,"L");
  for(int i=0;i<200;i++)fresh.tick(0);ok(!fresh.gate(0)&&fresh.latch(0)==0);
  fresh.restart(0);var before=fresh.frame().bytes();steps(fresh,"R");ok(!Arrays.equals(before,fresh.frame().bytes()));
  fresh.tick(ConsoleGame.B);ok(fresh.botX(0)==1&&fresh.botY(0)==1&&fresh.elapsed()==0);
  var through=new ConsoleRecords();var network=new RelayWorkshop(through);
  String[] solutions={"RRRDDSRRRRUURRRRDDSRRRRRUU","DDDRRUDRSRRRRUURRRRDDSRURRRRUU","RDDSRRUURRDDRURRRDDSRRRRRRRUU"};
  for(int s=0;s<3;s++){network.restart(s);networkSteps(network,solutions[s]);ok(network.finished()&&through.best(8+s)>0);System.out.println("Network-cadence stage "+s+": "+network.elapsed()+" ticks");}
  // Wrong exit or blocked path cannot complete; a gate shuts after its plate is vacated.
  fresh.restart(0);steps(fresh,"RRRDD");steps(fresh,"L");for(int i=0;i<140;i++)fresh.tick(0);steps(fresh,"URRDD");steps(fresh,"R");ok(fresh.botX(0)==5&&!fresh.finished()&&!fresh.gate(0));
  var restored=ConsoleRecords.load(through.save());ok(restored.best(8)>0&&restored.best(9)>0&&restored.best(10)>0);

 }
}
