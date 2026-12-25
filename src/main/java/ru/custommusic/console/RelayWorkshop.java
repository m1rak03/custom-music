package ru.custommusic.console;

import java.util.*;

/** Original two-worker logic game. One authenticated pad switches workers; no simulated second client. */
public final class RelayWorkshop implements ConsoleGame {
 private static final int COLS=12,ROWS=7;
 private static final int[] GATE_TICKS={120,100,85};
 private static final String[][] MAPS={
  { "############",
    "#A....#..X.#",
    "#.....#....#",
    "#...P.G....#",
    "#.....#....#",
    "#B....#..Y.#",
    "############" },
  { "############",
    "#A....#..X.#",
    "#..Q..#....#",
    "#..C..G....#",
    "#...P.#....#",
    "#B....#..Y.#",
    "############" },
  { "############",
    "#A..#...#X.#",
    "#...#...#..#",
    "#.P.G...H..#",
    "#...#C..#..#",
    "#B..#q..#Y.#",
    "############" }
 };
 private final ConsoleRecords records;
 private final ConsoleFrame frame=new ConsoleFrame();
 private final char[][] grid=new char[ROWS][COLS];
 private final boolean[][] crates=new boolean[ROWS][COLS];
 private final int[] bx=new int[2],by=new int[2],ex=new int[2],ey=new int[2],latches=new int[2];
 private int stage,active,ticks,lastMask,moves;
 private final int[] nextMove=new int[2];
 private boolean partner;
 private boolean done,won,started;
 public RelayWorkshop(ConsoleRecords records){this.records=records;restart(0);}
 @Override public int stages(){return MAPS.length;}
 @Override public int stage(){return stage;}
 @Override public boolean stageAvailable(int s){return s>=0&&s<stages()&&(s==0||records.best(8+s-1)>0);}
 @Override public void restart(int s){
  if(!stageAvailable(s))return;stage=s;active=ticks=lastMask=moves=0;Arrays.fill(nextMove,0);done=won=started=false;Arrays.fill(latches,0);
  for(int y=0;y<ROWS;y++)for(int x=0;x<COLS;x++){
   char c=MAPS[s][y].charAt(x);crates[y][x]=c=='C';
   if(c=='A'||c=='B'){int i=c-'A';bx[i]=x;by[i]=y;c='.';}
   if(c=='X'||c=='Y'){int i=c-'X';ex[i]=x;ey[i]=y;}
   grid[y][x]=c=='C'?'.':c;
  }
  refresh(false);paint();
 }
 public int activeBot(){return active;}
 public int botX(int bot){return bx[bot];}
 public int botY(int bot){return by[bot];}
 public boolean crateAt(int x,int y){return in(x,y)&&crates[y][x];}
 public int latch(int group){return latches[group];}
 public boolean gate(int group){return latches[group]>0;}
 private static boolean in(int x,int y){return x>=0&&x<COLS&&y>=0&&y<ROWS;}
 private boolean botAt(int x,int y){return bx[0]==x&&by[0]==y||bx[1]==x&&by[1]==y;}
 private static int group(char c){return c=='P'||c=='Q'?0:c=='p'||c=='q'?1:-1;}
 private boolean occupied(char tile,int x,int y){return crateAt(x,y)||(tile=='P'||tile=='p')&&botAt(x,y);}
 private boolean[] pressed(){
  boolean[] found={false,false},all={true,true};
  for(int y=0;y<ROWS;y++)for(int x=0;x<COLS;x++){int group=group(grid[y][x]);if(group>=0){found[group]=true;all[group]&=occupied(grid[y][x],x,y);}}
  return new boolean[]{found[0]&&all[0],found[1]&&all[1]};
 }
 private void refresh(boolean countdown){
  var held=pressed();
  for(int i=0;i<2;i++)if(held[i])latches[i]=GATE_TICKS[stage];else if(countdown&&latches[i]>0)latches[i]--;
 }
 private boolean floor(int x,int y){
  if(!in(x,y))return false;
  return switch(grid[y][x]){case '#'->false;case 'G'->gate(0);case 'H'->gate(1);default->true;};
 }
 private void move(int bot,int dx,int dy){
  int x=bx[bot]+dx,y=by[bot]+dy;
  if(!floor(x,y)||botAt(x,y))return;
  if(crateAt(x,y)){
   int nx=x+dx,ny=y+dy;if(!floor(nx,ny)||crateAt(nx,ny)||botAt(nx,ny))return;
   crates[y][x]=false;crates[ny][nx]=true;
  }
  bx[bot]=x;by[bot]=y;moves++;refresh(false);
 }
 private boolean atExit(int i){return bx[i]==ex[i]&&by[i]==ey[i];}
 @Override public boolean supportsTwoPlayers(){return true;}
 @Override public void partner(boolean connected){
  if(partner==connected)return;partner=connected;active=0;lastMask=0;Arrays.fill(nextMove,ticks+1);paint();
 }
 private boolean stepClock(int combined){
  if(done)return false;
  if(combined!=0)started=true;
  if(started&&ticks<ConsoleRecords.MAX)ticks++;
  if(ticks>=ConsoleRecords.MAX){done=true;paint();return false;}
  refresh(started);return true;
 }
 private void drive(int bot,int controls){
  int dx=((controls&RIGHT)!=0?1:0)-((controls&LEFT)!=0?1:0),dy=((controls&DOWN)!=0?1:0)-((controls&UP)!=0?1:0);
  if(((dx!=0)^(dy!=0))&&ticks>=nextMove[bot]){nextMove[bot]=ticks+6;move(bot,dx,dy);}
 }
 private void endTick(){
  if(atExit(0)&&atExit(1)){won=done=true;records.record(8+stage,Math.max(1,ticks));}
  paint();
 }
 @Override public void tick(int controls){
  if(partner){tickTwo(controls,0);return;}
  controls&=VALID;
  if(done)return;
  boolean swap=(controls&A)!=0&&(lastMask&A)==0,reset=(controls&B)!=0&&(lastMask&B)==0;
  if(reset){restart(stage);lastMask=controls;return;}
  if(!stepClock(controls))return;
  if(swap){active=1-active;nextMove[active]=ticks+1;}else drive(active,controls);
  lastMask=controls;endTick();
 }
 @Override public void tickTwo(int first,int second){
  if(!partner){tick(first);return;}
  first&=VALID;second&=VALID;
  if(done)return;
  if((first&B)!=0&&(lastMask&B)==0){restart(stage);lastMask=first;return;}
  if(!stepClock(first|second))return;
  // Alternate who moves first on collisions, never allow two bots in the same cell.
  if((ticks&1)==0){drive(0,first);drive(1,second);}else{drive(1,second);drive(0,first);}
  lastMask=first;endTick();
 }
 @Override public int elapsed(){return ticks;}
 @Override public int progress(){
  if(won)return 100;
  int p=(atExit(0)?1:0)+(atExit(1)?1:0),v=latches[0]>0?1:0;if(stage==2&&latches[1]>0)v++;
  return Math.min(95,p*35+v*(stage==2?10:20));
 }
 @Override public boolean finished(){return done;}
 @Override public ConsoleFrame frame(){return frame;}
 private int tileX(int x){return 2+x*5;}
 private int tileY(int y){return 7+y*4;}
 private void paint(){
  frame.clear(0);int wall=stage==0?2:stage==1?21:14;
  for(int y=0;y<ROWS;y++)for(int x=0;x<COLS;x++){
   int px=tileX(x),py=tileY(y);char c=grid[y][x];
   if(c=='#'){frame.rect(px,py,5,4,wall);frame.rect(px,py,5,1,stage==0?3:stage==1?22:15);continue;}
   frame.rect(px,py,5,4,(x+y)%2==0?1:0);
   switch(c){
    case 'P','Q','p','q'->{boolean heavy=c=='Q'||c=='q',on=occupied(c,x,y);int col=on?12:heavy?8:15;frame.rect(px+1,py+1,3,2,col);if(heavy)frame.rect(px+2,py+1,1,2,20);}
    case 'G','H'->{int i=c=='G'?0:1;frame.rect(px,py,5,1,gate(i)?12:28);if(!gate(i)){frame.rect(px+1,py+1,1,3,29);frame.rect(px+3,py+1,1,3,29);}}
    case 'X','Y'->{frame.rect(px,py,5,4,c=='X'?10:24);frame.rect(px+1,py+1,3,2,c=='X'?12:26);}
   }
   if(crates[y][x]){frame.rect(px,py,5,4,21);frame.rect(px+1,py+1,3,2,8);frame.rect(px+2,py+1,1,2,20);}
  }
  for(int i=0;i<2;i++){
   int px=tileX(bx[i]),py=tileY(by[i]),col=i==0?12:26;
   if(partner||active==i)frame.rect(px,py,5,4,31);
   frame.rect(px+1,py,3,3,col);frame.rect(px+1,py+1,1,1,0);frame.rect(px+3,py+1,1,1,0);frame.rect(px+1,py+3,3,1,i==0?10:24);
  }
  frame.rect(1,1,8,5,active==0?12:26);
  for(int i=0;i<2;i++){
   frame.rect(12+i*13,1,12,5,1);
   frame.rect(12+i*13,1,(int)Math.ceil(latches[i]*12.0/GATE_TICKS[stage]),5,i==0?12:15);
  }
  int sec=ticks/20;frame.digit(41,1,(sec/100)%10,5);frame.digit(45,1,(sec/10)%10,5);frame.digit(49,1,sec%10,5);
  for(int i=0;i<2;i++)frame.rect(55+i*4,2,3,3,atExit(i)?12:3);
  if(done){frame.rect(11,14,42,8,0);frame.rect(13,16,38,4,won?12:29);}
 }
}
