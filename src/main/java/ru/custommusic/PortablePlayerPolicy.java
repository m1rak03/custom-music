package ru.custommusic;

/** Common policies for the portable player, not a network authorization on their own. */
public final class PortablePlayerPolicy {
    public static final int RADIUS=10, MAX_SOURCES=16, MAX_LISTENERS=64;
    public static final int CHUNK=24*1024;
    private PortablePlayerPolicy(){}
    public static boolean canHear(boolean self, boolean optedIn, boolean sameDimension, double squared) {
        return sameDimension && (self || optedIn) && Double.isFinite(squared) && squared>=0 && squared<RADIUS*RADIUS;
    }
    public static float gain(double squared) {
        return Double.isFinite(squared)&&squared>=0?(float)Math.max(0,1-Math.sqrt(squared)/RADIUS):0;
    }
}
