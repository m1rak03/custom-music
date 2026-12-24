package ru.custommusic;

/** Bounded, additive offsets for the existing three-band output EQ.
 * Not a room model, simulated acoustics, compression, or network feature. */
public final class AcousticZoneProfile {
    public record Offsets(int bass,int mid,int treble){
        public Offsets{bass=Math.clamp(bass,-6,6);mid=Math.clamp(mid,-6,6);treble=Math.clamp(treble,-6,6);}
    }
    public record Settings(int bass,int mid,int treble,boolean sub,int cutoff){}
    public static final Offsets ZERO=new Offsets(0,0,0);
    private static final Offsets WARM=new Offsets(3,0,-2),VOICE=new Offsets(-4,3,1),CLEAR=new Offsets(-2,0,3);
    public enum Preset {
        LEGACY,WARM,VOICE,CLEAR,CUSTOM;
        public Offsets offsets(Offsets custom){
            return switch(this){
                case LEGACY -> ZERO;
                case WARM -> AcousticZoneProfile.WARM;
                case VOICE -> AcousticZoneProfile.VOICE;
                case CLEAR -> AcousticZoneProfile.CLEAR;
                case CUSTOM -> custom==null?ZERO:custom;
            };
        }
    }
    private AcousticZoneProfile(){}
    private static int band(int base,int offset){return (int)Math.clamp((long)base+offset,-12,12);}
    public static Settings apply(Settings base,Offsets offsets,boolean focused){
        if(!focused||offsets==null||ZERO.equals(offsets))return base;
        return new Settings(band(base.bass(),offsets.bass()),band(base.mid(),offsets.mid()),band(base.treble(),offsets.treble()),base.sub(),base.cutoff());
    }
}
