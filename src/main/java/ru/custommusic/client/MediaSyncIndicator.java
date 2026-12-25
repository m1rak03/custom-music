package ru.custommusic.client;

import java.util.UUID;

/** One immutable observation of the local decoder and its actual applied shared-timeline target.
 * This is not remote playback, packet latency, estimated jitter or a cross-machine clock offset. */
final class MediaSyncIndicator {
    record Sample(MediaResumeTracker.DecoderSample decoder,double targetSeconds){}
    record Reading(long decoderMillis,long targetMillis,long differenceMillis){}
    private static final double LIMIT_SECONDS=PersonalMediaCollections.MAX_POSITION/1000d;
    private static final long FRESH_SAMPLE=1_500;
    private MediaSyncIndicator(){}
    private static boolean position(double v,double duration){
        return Double.isFinite(v)&&v>=0&&v<=LIMIT_SECONDS&&v<=duration+.25;
    }
    static Reading measure(UUID generation,long revision,int mode,long received,long now,boolean live,Sample sample){
        if(generation==null||revision<0||live||(mode!=1&&mode!=2)||!SharedVideoLeasePolicy.fresh(received,now)||sample==null||sample.decoder()==null)return null;
        var d=sample.decoder();long age=now-d.observedAt();
        if(age<0||age>FRESH_SAMPLE||d.observedAt()<received||d.appliedRevision()!=revision||!generation.toString().equals(d.generation())
            ||d.ready()<2||d.ready()>4||d.error()!=0||d.seeking()||d.ended()||d.paused()!=(mode==2))return null;
        double duration=d.duration(),actual=d.seconds(),target=sample.targetSeconds();
        // An unbounded/live/unknown duration has no comparable shared seek timeline.
        if(!Double.isFinite(duration)||duration<=0||duration>LIMIT_SECONDS||!position(actual,duration)||!position(target,duration))return null;
        long local=Math.round(actual*1000),reference=Math.round(target*1000);
        return new Reading(local,reference,local-reference);
    }
}
