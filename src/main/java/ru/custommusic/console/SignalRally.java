package ru.custommusic.console;

/** Original top-down time-trial racer. One deterministic tick = 50 ms; no external assets. */
public final class SignalRally implements ConsoleGame {
 private record Track(int length,double width,int ground,int edge,int lane,int highlight,double curve,double wave,int traffic){}
 private static final Track[] TRACKS={
  new Track(600,12,20,22,2,9,7,.021,92),       // Copper Pass: wide bends
  new Track(780,10,24,27,1,5,10,.028,76),     // Frostline: narrow, flowing ice road
  new Track(980,9,14,15,0,30,12,.037,64)      // Neon Switchback: rapid linked curves
 };
 private final ConsoleRecords records;
 private final ConsoleFrame frame=new ConsoleFrame();
 private int stage,ticks,checkpoints,penalties,contact,elapsedPenalty;
 private double distance,speed,x,motion;
 private boolean done,started;
 public SignalRally(ConsoleRecords records){this.records=records;restart(0);}
 public static int trackLength(int stage){return TRACKS[stage].length;}
 private Track track(){return TRACKS[stage];}
 private double center(double at){
  var t=track();return 32+t.curve*(StrictMath.sin(at*t.wave)*.68+StrictMath.sin(at*t.wave*.51+stage*.7)*.32);
 }
 private double obstacleX(int no){double d=obstacleAt(no);return center(d)+(no%2==0?-1:1)*track().width*.52;}
 private double obstacleAt(int no){return 35+no*track().traffic;}
 private int checkpointAt(int i){return (track().length*(i+1))/3;}
 @Override public boolean stageAvailable(int s){return s>=0&&s<stages()&&(s==0||records.best(s-1)>0);}
 @Override public int stages(){return TRACKS.length;}
 @Override public int stage(){return stage;}
 @Override public int elapsed(){return Math.min(ConsoleRecords.MAX,ticks+elapsedPenalty);}
 @Override public int progress(){return checkpoints==3?100:Math.clamp((int)(distance*100/track().length),0,99);}
 @Override public boolean finished(){return done;}
 @Override public void restart(int s){
  if(s<0||s>=stages()||!stageAvailable(s))return;stage=s;
  ticks=checkpoints=penalties=contact=elapsedPenalty=0;distance=speed=motion=0;x=center(0);started=done=false;paint();
 }
 double speed(){return speed;}double distance(){return distance;}double carX(){return x;}
 int checkpoints(){return checkpoints;}int penalties(){return penalties;}
 /** Testable navigation hint from actual course geometry, also shown by the center lane. */
 double guideTarget(){return center(distance+speed*2);}
 @Override public void tick(int controls){
  if(done)return;
  boolean gas=(controls&(UP|A))!=0,brake=(controls&(DOWN|B))!=0;
  if(gas)started=true;if(started&&ticks<ConsoleRecords.MAX)ticks++;
  if(brake)speed=Math.max(0,speed-.23);
  else if(gas)speed=Math.min(stage==0?3.15:stage==1?3.35:3.55,speed+.095);
  else speed=Math.max(0,speed-.055);
  double steer=((controls&RIGHT)!=0?1:0)-((controls&LEFT)!=0?1:0);
  motion=motion*.63+steer*(.35+Math.min(1,speed)*.33);x=Math.clamp(x+motion,3,61);
  boolean offroad=Math.abs(x-center(distance))>track().width-1.6;
  if(offroad){speed=Math.min(speed,.80);if(contact<=0){penalties++;contact=18;elapsedPenalty+=8;}}
  if(contact>0)contact--;
  double previous=distance;distance=Math.min(track().length,distance+speed);
  int first=Math.max(0,(int)((previous-35)/track().traffic)-1);
  int last=Math.min(32,first+3);
  for(int n=first;n<last;n++){
   double at=obstacleAt(n);if(at>=track().length-20)break;
   if(previous<at&&distance>=at&&Math.abs(x-obstacleX(n))<3.1){speed*=.2;elapsedPenalty+=24;penalties++;}
  }
  if(checkpoints<3&&distance>=checkpointAt(checkpoints)){
   if(Math.abs(x-center(checkpointAt(checkpoints)))<=track().width-2){
    checkpoints++;
    if(checkpoints==3){done=true;distance=track().length;records.record(stage,elapsed());}
   }else{
    distance=Math.max(previous,checkpointAt(checkpoints)-.01);
    speed=0;elapsedPenalty+=10;penalties++;
   }
  }
  if(elapsed()>=ConsoleRecords.MAX){done=true;speed=0;} // finite session; no record unless all gates passed
  paint();
 }
 @Override public ConsoleFrame frame(){return frame;}
 private void paint(){
  var t=track();frame.clear(t.ground);
  // A true scrolling course: rows project future distance, bend and visible checkpoint/obstacles.
  for(int y=7;y<ConsoleFrame.H;y++){
   double d=distance+(26-y)*3.2;
   int c=(int)Math.round(center(Math.max(0,d)));int half=(int)t.width;
   int strip=((int)Math.floor(d/7)&1)==0?t.edge:t.highlight;
   frame.rect(c-half-2,y,2,1,strip);frame.rect(c+half,y,2,1,strip);
   frame.rect(c-half,y,half*2,1,t.lane);
   if(((int)Math.floor(d/10)&1)==0)frame.rect(c,y,1,1,4);
   for(int i=checkpoints;i<3;i++)if(Math.abs(d-checkpointAt(i))<1.6){
    for(int xx=c-half;xx<c+half;xx+=2)frame.rect(xx,y,1,1,31);
   }
   for(int n=Math.max(0,(int)((d-35)/t.traffic)-1);n<Math.min(32,(int)((d-35)/t.traffic)+2);n++){
    double at=obstacleAt(n);if(at<t.length-20&&Math.abs(d-at)<4){
     int ox=(int)Math.round(obstacleX(n));frame.rect(ox-2,y,4,1,28);if(y%2==0)frame.rect(ox-1,y,2,1,8);
    }
   }
   // Shoulder landmarks distinguish the three courses without borrowed art.
   if(((int)Math.floor(d/14)&3)==0){int p=stage==0?22:stage==1?27:29;frame.rect(3,y,2,1,p);frame.rect(59,y,2,1,p);}
  }
  int car=(int)Math.round(x);
  frame.rect(car-3,24,6,6,0);frame.rect(car-2,23,4,7,stage==1?8:stage==2?26:12);
  frame.rect(car-1,24,2,2,5);frame.rect(car-2,29,1,1,29);frame.rect(car+1,29,1,1,29);
  frame.rect(0,0,64,7,0);frame.rect(1,1,22,5,1);frame.rect(1,1,(int)(22*progress()/100.0),5,12);
  int v=(int)Math.round(speed*24);frame.digit(25,1,v/10,5);frame.digit(29,1,v%10,5);
  for(int i=0;i<3;i++)frame.rect(35+i*4,2,3,3,i<checkpoints?12:3);
  int sec=elapsed()/20;frame.digit(48,1,(sec/100)%10,31);frame.digit(52,1,(sec/10)%10,31);frame.digit(56,1,sec%10,31);
  if(done){frame.rect(11,14,42,8,0);for(int i=0;i<21;i++)frame.rect(11+i*2,14,1,1,i%2==0?31:1);frame.rect(15,17,34,2,checkpoints==3?12:29);}
 }
}
