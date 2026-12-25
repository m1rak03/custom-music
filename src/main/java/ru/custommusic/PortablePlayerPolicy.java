package ru.custommusic;

/** Common policies for the portable player, not a network authorization on their own. */
public final class PortablePlayerPolicy {
    public static final int RADIUS=10, MAX_SOURCES=16, MAX_LISTENERS=64;
    public static final int CHUNK=24*1024;
    public enum Action { PRIVATE_PANEL, START_SHARED, STOP_SHARED }
    public static Action action(boolean alreadySharing, boolean hasPublishedDisc) {
        return alreadySharing ? Action.STOP_SHARED : hasPublishedDisc ? Action.START_SHARED : Action.PRIVATE_PANEL;
    }
    public static boolean muted(float master,float records,float room){
        return !(master>0&&records>0&&room>0)
                ||!Float.isFinite(master)||!Float.isFinite(records)||!Float.isFinite(room);
    }
    private PortablePlayerPolicy(){}
    public static boolean canHear(boolean self, boolean optedIn, boolean sameDimension, double squared) {
        return sameDimension && (self || optedIn) && Double.isFinite(squared) && squared>=0 && squared<RADIUS*RADIUS;
    }
    public static float gain(double squared) {
        return Double.isFinite(squared)&&squared>=0?(float)Math.max(0,1-Math.sqrt(squared)/RADIUS):0;
    }
}
