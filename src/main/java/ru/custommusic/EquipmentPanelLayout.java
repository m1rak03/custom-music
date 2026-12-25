package ru.custommusic;

/** Exact front-view button regions, in block pixels. Model and hit geometry share these regions. */
public final class EquipmentPanelLayout {
    public enum Facing { NORTH,EAST,SOUTH,WEST }
    public enum Face { NORTH,EAST,SOUTH,WEST,UP,DOWN }
    public enum Kind { TRANSMITTER,RECEIVER,STORAGE }
    public enum Action { GUI, INVALID, RANGE_DOWN,RANGE_UP,TOGGLE_PAIR,STATUS,UNLINK }
    private EquipmentPanelLayout(){}
    private static boolean unit(double d){return Double.isFinite(d)&&d>=0&&d<=1;}
    private static boolean plane(double a,double b){return Math.abs(a-b)<=1e-5;}
    public static Action hit(Kind kind,Facing facing,Face face,double x,double y,double z,boolean sneak){
        if(kind==null||facing==null||face==null||!unit(x)||!unit(y)||!unit(z))return Action.INVALID;
        if(!switch(face){case NORTH->plane(z,0);case SOUTH->plane(z,1);case WEST->plane(x,0);case EAST->plane(x,1);case UP->plane(y,1);case DOWN->plane(y,0);})return Action.INVALID;
        if(!face.name().equals(facing.name()))return Action.GUI;
        double u=16*switch(facing){case NORTH->1-x;case EAST->1-z;case SOUTH->x;case WEST->z;};
        double v=16*(1-y);
        if(v<10||v>=14)return Action.GUI;
        int button=u>=1&&u<5?0:u>=6&&u<10?1:u>=11&&u<15?2:-1;
        if(button<0)return Action.GUI;
        return switch(kind){
            case TRANSMITTER->sneak?Action.GUI:switch(button){case 0->Action.RANGE_DOWN;case 1->Action.TOGGLE_PAIR;default->Action.RANGE_UP;};
            case RECEIVER->switch(button){case 0->Action.STATUS;case 1->Action.GUI;default->sneak?Action.UNLINK:Action.STATUS;};
            case STORAGE->button==0?Action.STATUS:Action.GUI;
        };
    }
    public static int rangeStep(int range){return (Math.clamp(range,1,128)+15)/16;}
    public static int linkState(boolean remembered,boolean linked){return !remembered?0:linked?2:1;}
}
