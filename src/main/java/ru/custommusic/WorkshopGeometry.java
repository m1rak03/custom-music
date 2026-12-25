package ru.custommusic;

/** Cabinet face pixels: u increases toward viewer-right; table coordinates follow world X and Z. */
public final class WorkshopGeometry {
 private static final double EPS=1./4096;
 public enum Device{WRITER,PLAYER}
 public enum Facing{NORTH,EAST,SOUTH,WEST}
 public enum Table{CRAFT,COVER,RESEARCH}
 public enum Key{
   INSPECT(Device.WRITER,8,4),VOLUME(Device.PLAYER,3,3.8),PAUSE(Device.PLAYER,6.35,3.8),
   STOP(Device.PLAYER,9.65,3.8),SLOT(Device.PLAYER,13,3.8);
   private final Device d;private final double u,y;
   Key(Device d,double u,double y){this.d=d;this.u=u;this.y=y;}
   public double u(){return u;}public double y(){return y;}public boolean on(Device device){return d==device;}
 }
 public record Point(double x,double y,double z){}
 private static boolean unit(double v){return Double.isFinite(v)&&v>=-EPS&&v<=1+EPS;}
 private WorkshopGeometry(){}
 public static Table table(boolean open,String face,double x,double y,double z){
   if(!"UP".equals(face)||!unit(x)||!unit(y)||!unit(z)||Math.abs(y-1)>EPS)return Table.CRAFT;
   x*=16;z*=16;
   if(x<8.5||x>14.1||z<2.1||z>6.4)return Table.CRAFT;
   if(!open||z>=5.3&&x>=11.5)return Table.COVER;
   return Table.RESEARCH;
 }
 public static Point front(Facing f,double u,double y){
   double a=u/16,h=y/16;return switch(f){case NORTH->new Point(1-a,h,0);case EAST->new Point(1,h,1-a);case SOUTH->new Point(a,h,1);case WEST->new Point(0,h,a);};
 }
 public static Key key(Device device,Facing facing,String face,double x,double y,double z){
   if(device==null||facing==null||!facing.name().equals(face)||!unit(x)||!unit(y)||!unit(z))return null;
   double d=switch(facing){case NORTH->z;case EAST->1-x;case SOUTH->1-z;case WEST->x;};
   if(Math.abs(d)>EPS)return null;
   double u=16*switch(facing){case NORTH->1-x;case EAST->1-z;case SOUTH->x;case WEST->z;};
   for(var k:Key.values())if(k.on(device)&&Math.abs(u-k.u)<=1.2&&Math.abs(y*16-k.y)<=1.2)return k;
   return null;
 }
 public static int volume(int old,boolean reverse){return(int)Math.clamp((long)old+(reverse?-5:5),0,100);}
 public static int slot(int current,boolean playing,boolean reverse){return playing?current:Math.floorMod(current+(reverse?-1:1),20);}
 public record Frame(double tray,double activity,double volume,double slot){}
 public static final class Motion{
   private double last=Double.NaN;private Frame at;
   public Frame update(double ticks,boolean hasDisc,boolean playing,int volume,int selected){
     var next=new Frame(hasDisc?1:0,playing?1:0,Math.clamp(volume,0,100)/100.,Math.clamp(selected,0,19)/19.);
     double dt=ticks-last;last=ticks;if(at==null||!Double.isFinite(dt)||dt<0||dt>20)return at=next;if(dt==0)return at;
     double m=Math.exp(-dt/1.6);return at=new Frame(blend(at.tray,next.tray,m),blend(at.activity,next.activity,m),blend(at.volume,next.volume,m),blend(at.slot,next.slot,m));}
   private static double blend(double a,double b,double m){double n=b+(a-b)*m;return Math.abs(b-n)<.001?b:n;}
 }
}
