package ru.custommusic;
import java.util.*;
/** Scans a finite square, in slices; coordinates can only come from the supplied verified starts. */
public final class LocatorScan {
 public static final int RADIUS=24,PER_JOB=32,GLOBAL=160,MAX_JOBS=16,COOLDOWN=120;
 public record Point(int x,int y,int z){}
 public record Match(int chunkX,int chunkZ,Point point){}
 @FunctionalInterface public interface Probe {Point at(int chunkX,int chunkZ);}
 private final int cx,cz,r,side;private final double x,z;private int cursor;private final List<Match> matches=new ArrayList<>();
 public LocatorScan(int cx,int cz,int r,double x,double z){if(r<0||r>RADIUS)throw new IllegalArgumentException("Invalid radius");this.cx=cx;this.cz=cz;this.r=r;this.side=r*2+1;this.x=x;this.z=z;}
 public boolean inRadius(int x,int z){long dx=(long)x-cx,dz=(long)z-cz;return dx*dx+dz*dz<=(long)r*r;}
 /** Recover an unanswered mutation by browsing, never by replaying the mutation. */
 public static boolean replyExpired(boolean browse,long elapsedTicks){return elapsedTicks>(browse?30L:100L);}
 public boolean done(){return cursor>=side*side;}
 private double distance(Match m){double dx=m.point.x()+.5-x,dz=m.point.z()+.5-z;return dx*dx+dz*dz;}
 public int advance(int budget,Probe probe){
  int used=0;while(used<Math.clamp(budget,0,PER_JOB)&&!done()){
   int col=cx-r+cursor%side,row=cz-r+cursor/side;cursor++;used++;
   var point=probe.at(col,row);if(point!=null){matches.add(new Match(col,row,point));matches.sort(Comparator.comparingDouble(this::distance));if(matches.size()>16)matches.removeLast();}
  }return used;
 }
 public List<Match> matches(){return List.copyOf(matches);}
 public static String arrow(double dx,double dz,double yaw){
  if(dx*dx+dz*dz<=4.0)return "◎";
  long oct=Math.round((Math.toDegrees(Math.atan2(-dx,dz))-yaw)/45.0);
  return new String[]{"↑","↗","→","↘","↓","↙","←","↖"}[(int)Math.floorMod(oct,8L)];
 }
}
