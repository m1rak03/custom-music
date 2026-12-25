package ru.custommusic.console;

import java.util.Objects;

/**
 * An original deterministic 20 Hz platformer. Traverse a relay plant, collect its three
 * charge cells, charge the far relay and bring its signal back to the dock. Geometry, scenery and mechanics
 * are local; no sound assets, external services or world changes.
 */
public final class RelayRunner implements ConsoleGame {
 public static final int GAME_ID=1;
 private static final int Q=16,W=3,H=5;
 private static final int[] GOLD={355,365,370}, UPDRAFT_COLUMNS={71,147};
 private record Deck(int x,int end,int top){}
 private record Cell(int x,int y){}
 private record Level(Deck[] decks,Cell[] cells,int checkpoint,int checkTop,int exit,int exitTop){}
 private static Deck d(int a,int b,int y){return new Deck(a,b,y);}
 private static Cell c(int x,int y){return new Cell(x,y);}
 private static final Level[] LEVELS={
  new Level(new Deck[]{d(0,32,30),d(40,81,28),d(92,116,28),d(124,150,24),d(158,188,29),d(197,235,27)},
    new Cell[]{c(17,26),c(103,23),c(176,23)},100,28,227,27),
  new Level(new Deck[]{d(0,28,30),d(36,64,26),d(72,96,26),d(130,152,22),d(157,188,27),d(197,232,25)},
    new Cell[]{c(47,22),c(140,18),c(207,20)},84,26,225,25),
  new Level(new Deck[]{d(0,32,30),d(42,70,25),d(85,109,19),d(120,145,26),d(160,182,22),d(195,237,24)},
    new Cell[]{c(52,21),c(137,22),c(214,20)},96,19,229,24)
 };
 private final ConsoleRecords records;
 private int stage,x,y,vx,vy,ticks,prev,jumpBuffer,coyote,checkpoint,mask,deaths,peak,flash;
 private boolean grounded,lift,finished,returning,facingRight;private int homeward;
 public RelayRunner(ConsoleRecords records){this.records=Objects.requireNonNull(records);restart(0);}
 public int stage(){return stage;}public int stages(){return LEVELS.length;}public int elapsed(){return ticks;}
 public boolean finished(){return finished;}
 /** Bronze/silver/gold; clean fast circuits earn gold. */
 public int medal(){return !finished?0:deaths==0&&ticks<=GOLD[stage]?3:ticks<=445?2:1;}
 public boolean returning(){return returning;}
 public int cells(){return Integer.bitCount(mask);}public int checkpoint(){return checkpoint;}public int deaths(){return deaths;}
 public int playerX(){return Math.floorDiv(x,Q);}public int playerY(){return Math.floorDiv(y,Q);}public boolean grounded(){return grounded;}
 public int progress(){return finished?100:returning?Math.min(99,55+44*homeward/LEVELS[stage].exit):Math.min(54,peak*42/LEVELS[stage].exit+cells()*4);}
 /** Slot 7 uses descending positive milestones; slots 4..6 are independent time records. */
 public int unlockedStage(){int mark=records.best(7);return mark>=1&&mark<=3?Math.min(2,4-mark):0;}
 @Override public boolean stageAvailable(int requested){return requested>=0&&requested<LEVELS.length&&requested<=unlockedStage();}
 @Override public void restart(int requested){
  if(!stageAvailable(requested))return;stage=requested;ticks=prev=jumpBuffer=coyote=checkpoint=mask=deaths=peak=flash=0;
  finished=returning=false;homeward=0;facingRight=true;spawn();
 }
 private void spawn(){var level=LEVELS[stage];int xpos=checkpoint==0?3:checkpoint==2?level.exit-2:level.checkpoint;int top=checkpoint==0?30:checkpoint==2?level.exitTop:level.checkTop;
  x=xpos*Q;y=(top-H)*Q;vx=vy=jumpBuffer=0;grounded=true;lift=false;coyote=3;
 }
 private void respawn(){if(deaths<Integer.MAX_VALUE)deaths++;flash=10;spawn();}
 private int liftTop(int t){int cycle=t%96,triangle=cycle<48?cycle:96-cycle;return 30-triangle/6;}
 private boolean overlapsQ(int left,int a,int end){return left<(long)end*Q&&(long)left+W*Q>(long)a*Q;}
 private boolean deckOverlap(int left,int top,Deck d){return overlapsQ(left,d.x,d.end)&&top<(long)ConsoleFrame.H*Q&&(long)top+H*Q>(long)d.top*Q;}
 private boolean solid(int left,int top){for(var f:LEVELS[stage].decks)if(deckOverlap(left,top,f))return true;return false;}
 private static int to(int v,int goal,int amount){return v<goal?Math.min(v+amount,goal):Math.max(v-amount,goal);}
 @Override public void tick(int controls){
  if(finished)return;controls&=VALID;int edge=controls&~prev;prev=controls;int last=ticks;
  if(ticks<Integer.MAX_VALUE)ticks++;if(flash>0)flash--;
  if((edge&B)!=0){respawn();return;}
  if(stage==1&&lift&&grounded)y+=(liftTop(ticks)-liftTop(last))*Q;
  int horizontal=((controls&RIGHT)!=0?1:0)-((controls&LEFT)!=0?1:0);
  if(horizontal!=0)facingRight=horizontal>0;
  // Copper Yard: the open slotted belt helps to the right, but never takes away steering.
  int belt=stage==0&&grounded&&playerX()>=61&&playerX()<79?(returning?-5:5):0;
  vx=to(vx,horizontal*22+belt,horizontal==0?4:5);
  if((edge&(A|UP))!=0)jumpBuffer=5;
  if(grounded)coyote=3;
  if(jumpBuffer>0&&coyote>0){vy=-37;grounded=false;lift=false;jumpBuffer=coyote=0;}
  boolean held=(controls&(A|UP))!=0;
  if(!held&&vy< -16)vy=-16;
  boolean wind=stage==2&&held&&((playerX()>=69&&playerX()<86)||(playerX()>=144&&playerX()<160))&&playerY()>6;
  vy=Math.clamp(vy+(wind?-2:(controls&DOWN)!=0&&!grounded?6:3),-35,40);
  // Fixed-point substeps prevent tunnelling into a one-pixel platform lip.
  for(int n=Math.abs(vx),step=Integer.signum(vx);n>0;n--){int nx=x+step;if(nx<0||nx>(LEVELS[stage].exit+5)*Q||solid(nx,y)){vx=0;break;}x=nx;}
  grounded=false;lift=false;
  for(int n=Math.abs(vy),step=Integer.signum(vy);n>0;n--){
   int ny=y+step;
   boolean onLift=stage==1&&step>0&&overlapsQ(x,100,122)&&y+H*Q<=liftTop(ticks)*Q&&ny+H*Q>liftTop(ticks)*Q;
   if(onLift||solid(x,ny)){if(step>0){grounded=true;lift=onLift;}vy=0;break;}
   if(ny<5*Q){vy=0;break;}y=ny;
  }
  if(!grounded&&coyote>0)coyote--;if(jumpBuffer>0)jumpBuffer--;
  var level=LEVELS[stage];int px=playerX(),py=playerY();
  if(py>ConsoleFrame.H+4){respawn();return;}
  for(int i=0;i<level.cells.length;i++){var cell=level.cells[i];
   if(px+W>=cell.x-2&&px<=cell.x+2&&py+H>=cell.y-3&&py<=cell.y+2)mask|=1<<i;}
  if((checkpoint==0||returning&&checkpoint==2)&&px+W>=level.checkpoint&&px<=level.checkpoint+9&&py+H<=level.checkTop+1&&py+H>=level.checkTop-13)checkpoint=1;
  peak=Math.max(peak,Math.max(0,px-3));
  if(!returning&&mask==7&&grounded&&px+W>=level.exit&&py+H==level.exitTop){returning=true;checkpoint=2;flash=8;}
  if(returning)homeward=Math.max(homeward,level.exit-px);
  if(returning&&grounded&&px<=5&&py+H==30){finished=true;vx=vy=0;records.record(4+stage,ticks);records.record(7,3-stage);}
 }
 private static void point(ConsoleFrame f,int x,int y,int c){f.rect(x,y,1,1,c);}
 @Override public ConsoleFrame frame(){
  var f=new ConsoleFrame();var l=LEVELS[stage];int cam=Math.clamp(playerX()-20,0,l.exit+10-ConsoleFrame.W);int tick=ticks;
  f.clear(stage==0?1:stage==1?24:14);
  // Distant silhouette, drawn at one-third camera speed, not a texture copied from any game.
  for(int i=-1;i<6;i++){
   int sx=i*18-Math.floorMod(cam/3,18);int seed=i+Math.floorDiv(cam/3,18);int rise=8+Math.floorMod(seed*17+stage*5,10);
   if(stage==0){
    f.rect(sx,35-rise,8,rise+1,2);f.rect(sx+1,33-rise,5,2,2);
    f.rect(sx+10,29-rise,3,rise+7,2);f.rect(sx+9,29-rise,5,1,3);
    for(int j=0;j<2;j++)f.rect(sx+1+3*j,36-rise,1,2,3);
   }else if(stage==1){
    f.rect(sx,5,2,26,1);f.rect(sx,13+Math.floorMod(seed,4),13,2,25);f.rect(sx+11,8,2,9,25);
    for(int j=0;j<3;j++)point(f,sx+5+j*3,11+Math.floorMod(seed*7-j*4+tick/9,16),26);
   }else{
    f.rect(sx+2,33-rise,8,rise+3,1);f.rect(sx+4,30-rise,4,3,1);f.rect(sx+5,27-rise,1,4,2);
    point(f,sx+5,26-rise,(seed+tick/20)%2==0?29:3);f.rect(sx+3,35-rise,1,2,15);
   }
  }
  if(stage==2)for(int wx:UPDRAFT_COLUMNS)for(int j=0;j<3;j++)for(int k=0;k<2;k++){
   int yy=9+Math.floorMod(21*j+7*k-tick/2,23);int xx=wx-cam+3*k+Math.floorMod(j,2);point(f,xx,yy,27);f.rect(xx-1,yy+1,3,1,26);}
  for(var d:l.decks){int sx=d.x-cam,width=d.end-d.x;int ground=stage==0?20:stage==1?10:1,edge=stage==0?8:stage==1?12:15;
   f.rect(sx,d.top,width,36-d.top,ground);f.rect(sx,d.top,width,1,edge);
   for(int a=d.x+2;a<d.end;a+=6){point(f,a-cam,d.top+2,3);if(stage==0)f.rect(a-cam,d.top+4,2,1,21);}
  }
  if(stage==0)for(int sx=61;sx<80;sx++)point(f,sx-cam,28,Math.floorMod(sx-tick/2,4)==0?9:7);
  if(stage==1){int yy=liftTop(tick);f.rect(106-cam,yy+2,3,36-yy,2);f.rect(100-cam,yy,22,2,12);for(int i=0;i<3;i++)point(f,104+i*4-cam,yy+1,10);}
  // High-contrast outline + bobbing center makes cells readable against all three palettes.
  for(int i=0;i<3;i++)if((mask&(1<<i))==0){var c=l.cells[i];int sx=c.x-cam,sy=c.y+(tick/8+i)%2;
   f.rect(sx-1,sy-2,3,5,0);f.rect(sx-2,sy-1,5,3,0);f.rect(sx-1,sy-1,3,3,9);point(f,sx,sy,7);}
  // The receiving dock and relay form the two ends of the circuit.
  int dock=3-cam;f.rect(dock-1,24,1,6,3);f.rect(dock+3,24,1,6,3);f.rect(dock-1,23,5,1,returning?12:3);
  if(returning)point(f,dock+1,22-(tick/6%2),13);
  int flag=l.checkpoint-cam;f.rect(flag,l.checkTop-8,1,8,4);f.rect(flag+1,l.checkTop-8,4,3,checkpoint==1?12:3);
  int ex=l.exit-cam;f.rect(ex-2,l.exitTop-9,7,9,0);f.rect(ex-1,l.exitTop-8,5,8,mask==7?10:20);
  for(int i=0;i<3;i++)point(f,ex+i,l.exitTop-7,(mask&(1<<i))!=0?12:7);if(mask==7)f.rect(ex,l.exitTop-4,2,4,12);
  int px=playerX()-cam,py=playerY();if(flash%4<2){f.rect(px,py,W,H,0);f.rect(px-1,py+1,5,2,23);point(f,px+(facingRight?2:0),py+1,10);f.rect(px,py+3,3,1,7);point(f,px+(grounded&&vx!=0?tick/3%2*2:0),py+4,4);}
  if(returning&&!finished&&flash%4<2)point(f,px+(facingRight?-1:3),py+3,13);
  // Status strip uses only geometry; the flap count does not rely on colour alone.
  f.rect(0,0,64,5,0);
  for(int i=0;i<3;i++){f.rect(2+i*5,1,3,3,(mask&(1<<i))!=0?9:2);if((mask&(1<<i))!=0)point(f,3+i*5,2,7);}
  f.rect(20,2,29,1,2);f.rect(20,2,progress()*29/100,1,stage==2?26:12);
  f.rect(52,2,5,1,returning?13:8);int tip=returning?53:55;point(f,tip,1,returning?13:8);point(f,tip,3,returning?13:8);
  for(int i=0;i<=stage;i++)f.rect(62-i*3,1,1,3,4);
  if(finished){int medal=medal(),metal=medal==3?9:medal==2?4:7;f.rect(23,11,18,14,0);f.rect(24,12,16,12,10);f.rect(28,17,2,2,13);f.rect(30,19,2,2,13);f.rect(32,17,2,2,13);f.rect(34,15,2,2,13);f.rect(36,13,2,2,13);for(int i=0;i<medal;i++)f.rect(28+i*3,22,2,1,metal);}
  return f;
 }
}
