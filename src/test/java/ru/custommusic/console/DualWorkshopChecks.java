package ru.custommusic.console;
import java.util.UUID;
public final class DualWorkshopChecks {
 static int n;
 static void ok(boolean v){if(!v)throw new AssertionError("case "+(n+1));n++;}
 public static void main(String[] args){run();System.out.println(n+" two-pad checks passed");}
 static void pulse(RelayWorkshop g,int owner,int guest){for(int i=0;i<5;i++)g.tickTwo(owner,guest);for(int i=0;i<5;i++)g.tickTwo(0,0);}
 static int mask(char c){return switch(c){case 'L'->ConsoleGame.LEFT;case 'R'->ConsoleGame.RIGHT;case 'U'->ConsoleGame.UP;case 'D'->ConsoleGame.DOWN;default->0;};}
 static void moves(RelayWorkshop g,String a,String b){for(int i=0;i<Math.max(a.length(),b.length());i++)pulse(g,i<a.length()?mask(a.charAt(i)):0,i<b.length()?mask(b.charAt(i)):0);}
 static void run(){
  var rec=new ConsoleRecords();var g=new RelayWorkshop(rec);ok(g.supportsTwoPlayers());
  g.partner(true);pulse(g,ConsoleGame.RIGHT,ConsoleGame.RIGHT);ok(g.botX(0)==2&&g.botX(1)==2);
  pulse(g,ConsoleGame.A,ConsoleGame.A);ok(g.activeBot()==0);
  pulse(g,0,ConsoleGame.B);ok(g.botX(0)==2&&g.botX(1)==2);
  g.restart(0);g.partner(true);moves(g,"RRRDD","RRRR");ok(g.gate(0)&&g.botX(1)==5);
  moves(g,"","UURRRRDD");ok(g.botX(1)==9&&g.botY(1)==5);
  moves(g,"RRRRRUU","");ok(g.finished()&&rec.best(8)>0);
  g.restart(1);g.partner(true);moves(g,"DDDRRUDR","RRRR");ok(g.gate(0));moves(g,"","UURRRRDD");moves(g,"RURRRRUU","");ok(g.finished()&&rec.best(9)>0);
  g.restart(2);g.partner(true);moves(g,"RDD","RR");moves(g,"","UURRDDRURRRDD");moves(g,"RRRRRRRUU","");ok(g.finished()&&rec.best(10)>0);
  g.restart(0);g.partner(true);moves(g,"R","R");g.partner(false);int x=g.botX(0),b=g.botX(1);for(int i=0;i<10;i++)g.tick(0);ok(g.botX(0)==x&&g.botX(1)==b);
  g.tick(ConsoleGame.A);g.tick(0);ok(g.activeBot()==1);for(int i=0;i<5;i++)g.tick(ConsoleGame.RIGHT);ok(g.botX(1)>b&&g.botX(0)==x);
  UUID padA=UUID.randomUUID(),padB=UUID.randomUUID(),nonceA=UUID.randomUUID(),nonceB=UUID.randomUUID();
  var a=new ConsoleInput(padA,nonceA);var second=new ConsoleInput(padB,nonceB);
  ok(!a.accept(padB,nonceB,1,1,ConsoleGame.LEFT));ok(!second.accept(padA,nonceA,1,1,ConsoleGame.UP));
  ok(a.accept(padA,nonceA,1,1,ConsoleGame.LEFT));ok(second.accept(padB,nonceB,1,1,ConsoleGame.UP));
  ok(a.mask(2)==ConsoleGame.LEFT&&second.mask(2)==ConsoleGame.UP);ok(second.mask(12)==0);
 }
}
