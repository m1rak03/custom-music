package ru.custommusic;

/** Native model-space physical controls; no browser, network or media dependencies. */
public final class WallPanelGeometry {
 public enum F {NORTH,EAST,SOUTH,WEST}
 public enum D {SCREEN,WALL,KEYBOARD}
 public enum K {GRID,INFO,LINK,CHECK}
 private WallPanelGeometry(){}
 public static K key(D d,F f,String face,double x,double y,double z){
  if(d==null||f==null||!inside(x)||!inside(y)||!inside(z))return null;
  double u=16*switch(f){case NORTH->x;case EAST->z;case SOUTH->1-x;case WEST->1-z;};
  double w=16*switch(f){case NORTH->z;case EAST->1-x;case SOUTH->1-z;case WEST->x;};
  double v=y*16;
  if(d==D.KEYBOARD){if(!"UP".equals(face)||Math.abs(v-3)>.02||w<9||w>12)return null;
    return u>=2&&u<=5?K.LINK:u>=5.75&&u<=8.5?K.CHECK:null;}
  if(!f.name().equals(face)||Math.abs(w-(d==D.SCREEN?7.5:7))>.02||u<.55||u>3.75||v<.35||v>2.25)return null;
  return d==D.WALL?K.INFO:K.GRID;
 }
 private static boolean inside(double v){return Double.isFinite(v)&&v>=0&&v<=1;}
 public static boolean on(long now,long deadline){return now>=0&&deadline>now&&deadline-now<=200;}
 public static long toggle(long now,long deadline){return on(now,deadline)||now<0||now>Long.MAX_VALUE-200?0:now+200;}
 public static double span(long now,long deadline,double partial){if(!on(now,deadline))return 0;
  double t=Math.min(1,(200-(deadline-now)+(Double.isFinite(partial)?Math.max(0,Math.min(1,partial)):0))/6d);
  return t*t*(3-2*t);}
}
