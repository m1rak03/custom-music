package ru.custommusic;

/** Shared 16-unit model-space geometry, ray controls and bounded animation for cinema and ordinary TV cabinets. */
public final class PhysicalPanelLayout {
 private PhysicalPanelLayout(){}
 public enum Facing{NORTH,EAST,SOUTH,WEST}
 public enum Face{NORTH,EAST,SOUTH,WEST,UP,DOWN}
 public enum Action{GUI,INVALID,SHOW,IDLE,POWER,BRIGHTNESS,ASPECT}
 public record Point(double x,double y,double z){}
 public record Rect(double u0,double v0,double u1,double v1){
  public boolean contains(double u,double v){return u>=u0&&u<u1&&v>=v0&&v<v1;}
  public double u(){return (u0+u1)/2;}public double v(){return (v0+v1)/2;}
 }
 public static final Rect SHOW=new Rect(2.5,3.5,5.5,6.5), IDLE=new Rect(9,3.5,12,6.5);
 public static final Rect POWER=new Rect(1.7,1.3,5.3,3.55), BRIGHTNESS=new Rect(6.1,1.3,9.9,3.55), ASPECT=new Rect(10.6,1.3,14.4,3.55);
 public static final double CINEMA_KNOB_TOP=9.0;
 public static double displayDepth(boolean crt){return crt?1.5:4;}
 private static boolean unit(double x){return Double.isFinite(x)&&x>=-1e-6&&x<=1+1e-6;}
 private static boolean plane(double x,double value){return Math.abs(x-value)<.0002;}
 private static boolean valid(Facing f,Face face,double x,double y,double z){return f!=null&&face!=null&&unit(x)&&unit(y)&&unit(z);}
 private static double u(Facing f,double x,double z){return 16*switch(f){case NORTH->1-x;case EAST->1-z;case SOUTH->x;case WEST->z;};}
 private static double d(Facing f,double x,double z){return 16*switch(f){case NORTH->z;case EAST->1-x;case SOUTH->1-z;case WEST->x;};}
 public static Point top(Facing f,double u,double depth,double height){return front(f,u,height,depth);}
 public static Point front(Facing f,double u,double y,double depth){
  return switch(f){case NORTH->new Point(1-u/16,y/16,depth/16);case EAST->new Point(1-depth/16,y/16,1-u/16);case SOUTH->new Point(u/16,y/16,1-depth/16);case WEST->new Point(depth/16,y/16,u/16);};
 }
 public static Action cinema(Facing f,Face face,double x,double y,double z,boolean sneak){
  if(!valid(f,face,x,y,z))return Action.INVALID;
  if(face!=Face.UP||!plane(16*y,CINEMA_KNOB_TOP))return Action.GUI;
  // Front-view right and the depth are independent axes even when rotated.
  double u=u(f,x,z),d=d(f,x,z);
  if(SHOW.contains(u,d))return Action.SHOW;if(IDLE.contains(u,d))return Action.IDLE;return Action.GUI;
 }
 public static Action display(Facing f,Face face,double x,double y,double z,boolean crt,boolean sneak){
  if(!valid(f,face,x,y,z))return Action.INVALID;
  if(!f.name().equals(face.name())||!plane(d(f,x,z),displayDepth(crt)))return Action.GUI;
  double u=u(f,x,z),v=y*16;
  if(POWER.contains(u,v))return sneak?Action.GUI:Action.POWER;
  if(BRIGHTNESS.contains(u,v))return Action.BRIGHTNESS;if(ASPECT.contains(u,v))return Action.ASPECT;return Action.GUI;
 }
 /** Powering a dark display must not implicitly resume a distance-paused shared session. */
 public static boolean safePowerToggle(boolean enabled,boolean autoPaused){return enabled||!autoPaused;}
 public static int lightStep(int v,boolean reverse){return Math.clamp(Math.clamp(v,0,15)+(reverse?-1:1),0,15);}
 public static int brightnessStep(int v,boolean reverse){return Math.clamp(Math.clamp(v,0,100)+(reverse?-10:10),0,100);}
 public static int aspectStep(int v,boolean reverse){return Math.floorMod(Math.clamp(v,0,4)+(reverse?-1:1),5);}
 public static double approach(double old,double target,double elapsed){if(!Double.isFinite(old)||!Double.isFinite(elapsed)||elapsed<0||elapsed>20)return target;if(elapsed==0)return old;double next=target+(old-target)*Math.exp(-elapsed/2);return Math.abs(next-target)<.001?target:next;}
}
