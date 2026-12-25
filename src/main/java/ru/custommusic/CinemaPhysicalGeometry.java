package ru.custommusic;

/** Native 16-pixel model geometry. Projector lens center is (8,8,1) for every shipped mount. */
public final class CinemaPhysicalGeometry {
 public enum Facing {NORTH,EAST,SOUTH,WEST}
 public record Point(double x,double y,double z){}
 private static final double EPS=1./4096;
 private CinemaPhysicalGeometry(){}
 public static Point front(Facing f,double x,double y,double depth){
   x/=16;y/=16;depth/=16;
   return switch(f){case NORTH->new Point(x,y,depth);case EAST->new Point(1-depth,y,x);
      case SOUTH->new Point(1-x,y,1-depth);case WEST->new Point(depth,y,1-x);};
 }
 private static boolean unit(double n){return Double.isFinite(n)&&n>=-EPS&&n<=1+EPS;}
 public static boolean lens(Facing f,String face,double x,double y,double z){
   if(f==null||!f.name().equals(face)||!unit(x)||!unit(y)||!unit(z))return false;
   double d=switch(f){case NORTH->z;case EAST->1-x;case SOUTH->1-z;case WEST->x;};
   if(Math.abs(d-1/16.)>EPS)return false;
   double localX=16*switch(f){case NORTH->x;case EAST->z;case SOUTH->1-x;case WEST->1-z;};
   double dx=localX-8,dy=y*16-8,r2=dx*dx+dy*dy;
   return r2>=1.65*1.65&&r2<=2.90*2.90;
 }
 public static boolean latch(String face,double x,double y,double z){
   if(face==null||!unit(x)||!unit(y)||!unit(z)||Math.abs(y*16-6.5)>1.30)return false;
   return switch(face){case "NORTH"->Math.abs(z)<=EPS&&Math.abs(x*16-12.5)<=1.30;
      case "SOUTH"->Math.abs(1-z)<=EPS&&Math.abs(x*16-3.5)<=1.30;default->false;};
 }
 public static int zoom(int old,boolean reverse){return(int)Math.clamp((long)old+(reverse?-5:5),25,200);}
 public static int emission(int input,boolean closed){return closed?0:Math.clamp(input,0,15);}
 public static double angle(int scale){return -135+270*(Math.clamp(scale,25,200)-25)/175.;}
 public static final class Motion{
   private double last=Double.NaN,at;
   public double update(double tick,int scale){double target=angle(scale),dt=tick-last;last=tick;
     if(!Double.isFinite(dt)||dt<0||dt>20)return at=target;
     if(dt==0)return at;
     at=target+(at-target)*Math.exp(-dt/1.6);if(Math.abs(target-at)<.02)at=target;return at;}
 }
}
