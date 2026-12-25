package ru.custommusic;

/** Authored cabinet: controls on the south rim. Coordinates are in 16ths of a block. */
public final class SchedulePanelGeometry {
    private SchedulePanelGeometry(){}
    public enum Facing {SOUTH,WEST,NORTH,EAST}
    public enum Control {TIME,ARM,MENU}
    public record Point(double x,double z){}
    public static Point world(Facing f,double x,double z){return switch(f){
        case SOUTH->new Point(x,z);case WEST->new Point(16-z,x);
        case NORTH->new Point(16-x,16-z);case EAST->new Point(z,16-x);
    };}
    public static Control hit(Facing f,String face,double x,double y,double z){
        if(f==null||!"UP".equals(face)||!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(z))return Control.MENU;
        Point p=world(switch(f){case EAST->Facing.WEST;case WEST->Facing.EAST;default->f;},x,z);
        if(p.z<12||p.z>14)return Control.MENU;
        if(p.x>=3&&p.x<=5&&Math.abs(y-6.5)<.004)return Control.TIME;
        if(p.x>=7&&p.x<=9&&Math.abs(y-5.75)<.004)return Control.ARM;
        return Control.MENU;
    }
    /** Minecraft tick zero is 06:00. One Minecraft hour is 1,000 game ticks. */
    public static double hourDegrees(long dayTime){return (Math.floorMod(dayTime,12000)+6000)%12000*.03;}
    public static double minuteDegrees(long dayTime){return Math.floorMod(dayTime,1000)*.36;}
    public static double yaw(Facing f){return switch(f){case SOUTH->0;case WEST->-90;case NORTH->180;case EAST->90;};}
    /** Animation responds only to server-accepted detents. No private schedule is replicated. */
    public static final class Detent {
        private double from,to,at=Double.NaN;
        public void move(double time,int direction){
            if(!Double.isFinite(time)||(direction!=-1&&direction!=1))return;
            from=angle(time);to=from+direction*36;at=time;
        }
        public double angle(double time){
            if(!Double.isFinite(at))return 0;
            double t=Math.clamp((time-at)/4.,0.,1.);return from+(to-from)*t*t*(3-2*t);
        }
    }
}
