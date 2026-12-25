package ru.custommusic;

/** Shared 16-pixel cabinet coordinates. u increases to the observer's right, y increases upwards. */
public final class SpeakerFaceGeometry {
 public enum Facing {NORTH,EAST,SOUTH,WEST}
 public enum Cabinet {
   SMALL(4,2.4), HOME(3,2.5), WALL(11,4.5), OUTDOOR(1,5.5), CONCERT(1,2.2),
   ARRAY(5,2.5), SUB(0,2.2), AMPLIFIER(2,3.5), CONTROLLER(1,2.5), DJ(1,2);
   private final double plane,y;
   Cabinet(double plane,double y){this.plane=plane;this.y=y;}
   public double plane(){return plane;}public double y(){return y;}
 }
 public enum Control {
   ENABLE(4.9),VOLUME(8),BASS(11.1);
   private final double u; Control(double u){this.u=u;}public double u(){return u;}
 }
 public enum Kind {CONTROL,GUI,INVALID}
 public record Point(double x,double y,double z){}
 public record Hit(Kind kind,Control control){}
 private static final Hit GUI=new Hit(Kind.GUI,null),INVALID=new Hit(Kind.INVALID,null);
 private static final double EPS=1./4096;
 private SpeakerFaceGeometry(){}
 public static Point center(Cabinet c,Facing f,Control k){return point(c,f,k.u,c.y);}
 public static Point point(Cabinet c,Facing f,double u,double y){
   double d=c.plane/16,across=u/16,h=y/16;
   return switch(f){
     case NORTH->new Point(1-across,h,d);case EAST->new Point(1-d,h,1-across);
     case SOUTH->new Point(across,h,1-d);case WEST->new Point(d,h,across);
   };
 }
 private static boolean unit(double n){return Double.isFinite(n)&&n>=-EPS&&n<=1+EPS;}
 public static Hit hit(Cabinet c,Facing f,String face,double x,double y,double z){
   if(c==null||f==null||face==null||!unit(x)||!unit(y)||!unit(z))return INVALID;
   if(!f.name().equals(face))return GUI;
   double d=switch(f){case NORTH->z;case EAST->1-x;case SOUTH->1-z;case WEST->x;};
   if(Math.abs(d-c.plane/16)>EPS)return INVALID;
   double u=16*switch(f){case NORTH->1-x;case EAST->1-z;case SOUTH->x;case WEST->z;};
   if(Math.abs(y*16-c.y)>1.12)return GUI;
   for(var control:Control.values())if(Math.abs(u-control.u)<=1.12)return new Hit(Kind.CONTROL,control);
   return GUI;
 }
 public record Values(boolean enabled,int volume,int bass){
   public Values turn(Control control,boolean reverse){
     return switch(control){
       case ENABLE->new Values(!enabled,volume,bass);
       case VOLUME->new Values(enabled,(int)Math.clamp((long)volume+(reverse?-10:10),0,100),bass);
       case BASS->new Values(enabled,volume,(int)Math.clamp((long)bass+(reverse?-2:2),-12,12));
     };
   }
 }
 public record Frame(double power,double volume,double bass){}
 /** Visual interpolation only: never predicts a player's click or sends playback state. */
 public static final class Motion{
   private double last=Double.NaN;private Frame frame;
   public Frame update(double ticks,Values state){
     var target=new Frame(state.enabled?1:0,Math.clamp(state.volume,0,100)/100.,(Math.clamp(state.bass,-12,12)+12)/24.);
     double dt=ticks-last;last=ticks;
     if(frame==null||!Double.isFinite(dt)||dt<0||dt>20)return frame=target;
     if(dt==0)return frame;
     double mix=Math.exp(-dt/1.6);
     return frame=new Frame(ease(frame.power,target.power,mix),ease(frame.volume,target.volume,mix),ease(frame.bass,target.bass,mix));
   }
   private static double ease(double a,double b,double mix){double v=b+(a-b)*mix;return Math.abs(b-v)<.001?b:v;}
 }
}
