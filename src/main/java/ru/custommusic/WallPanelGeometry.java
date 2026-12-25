package ru.custommusic;

/** Native model-space physical controls; no browser, network or media dependencies. */
public final class WallPanelGeometry {
 public enum F {NORTH,EAST,SOUTH,WEST}
 public enum D {SCREEN,WALL,KEYBOARD}
 public enum K {GRID,INFO,LINK,CHECK}
 public static final double KEYBOARD_BASE_Y=3, KEYBOARD_CAP_Y=3.38;
 public record Point(double x,double z){}
 public record Keycap(K key,double x0,double z0,double x1,double z1){}
 public static final java.util.List<Keycap> KEYCAPS=java.util.List.of(
   new Keycap(K.LINK,2,9,5,12),new Keycap(K.CHECK,5.75,9,8.5,12));
 /** Rotate authored Minecraft model pixel coordinates about the block centre. */
 public static Point world(F f,double x,double z){return switch(f){
   case NORTH->new Point(x,z);case EAST->new Point(16-z,x);
   case SOUTH->new Point(16-x,16-z);case WEST->new Point(z,16-x);
 };}
 private WallPanelGeometry(){}
 public static K key(D d,F f,String face,double x,double y,double z){
  if(d==null||f==null||!inside(x)||!inside(y)||!inside(z))return null;
  double u=16*switch(f){case NORTH->x;case EAST->z;case SOUTH->1-x;case WEST->1-z;};
  double w=16*switch(f){case NORTH->z;case EAST->1-x;case SOUTH->1-z;case WEST->x;};
  double v=y*16;
  if(d==D.KEYBOARD){
   // The existing model has two raised 0.38-pixel keys. A ray must hit
   // their real top or raised side, never the imaginary plane beneath them.
   for(var cap:KEYCAPS) {
    if(u<cap.x0()||u>cap.x1()||w<cap.z0()||w>cap.z1())continue;
    if("UP".equals(face)&&Math.abs(v-KEYBOARD_CAP_Y)<.02)return cap.key();
    if(v<=KEYBOARD_BASE_Y||v>KEYBOARD_CAP_Y+.02)continue;
    for(F side:F.values())if(side.name().equals(face)){
     F local=F.values()[Math.floorMod(side.ordinal()-f.ordinal(),4)];
     double offset=switch(local){
      case NORTH->w-cap.z0();case SOUTH->w-cap.z1();
      case EAST->u-cap.x1();case WEST->u-cap.x0();
     };
     if(Math.abs(offset)<.02)return cap.key();
    }
   }
   return null;
  }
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
