package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

final class MediaSyncIndicatorTest {
    private final UUID session=UUID.randomUUID();
    private MediaResumeTracker.DecoderSample sample(double position,double duration,boolean paused,boolean ended,boolean seeking,int ready,int error,long at){
        return new MediaResumeTracker.DecoderSample(session.toString(),7,position,duration,paused,ended,seeking,ready,error,at);
    }
    private MediaSyncIndicator.Reading read(MediaResumeTracker.DecoderSample d,double target,long now){
        return MediaSyncIndicator.measure(session,7,1,1000,now,false,new MediaSyncIndicator.Sample(d,target));
    }
    @Test void signedDifferenceComparesRealPositionsAtOneObservation(){
        var ahead=read(sample(4.125,20,false,false,false,4,0,1500),4.0,1520);
        assertEquals(new MediaSyncIndicator.Reading(4125,4000,125),ahead);
        var behind=read(sample(3.75,20,false,false,false,4,0,1500),4.0,1520);
        assertEquals(new MediaSyncIndicator.Reading(3750,4000,-250),behind);
        // A later render does NOT advance the previously measured decoder position.
        assertEquals(ahead,read(sample(4.125,20,false,false,false,4,0,1500),4.0,2300));
    }
    @Test void unavailableOrIncomparableIsNotZero(){
        var good=sample(4.0,20,false,false,false,4,0,1500);
        assertNull(read(good,Double.NaN,1550));
        assertNull(read(good,4,3600));
        assertNull(read(good,4,1499));
        assertNull(read(sample(4,0,false,false,false,4,0,1500),4,1550));
        assertNull(read(sample(4,20,false,false,true,4,0,1500),4,1550));
        assertNull(read(sample(4,20,false,true,false,4,0,1500),4,1550));
        assertNull(read(sample(4,20,false,false,false,1,0,1500),4,1550));
        assertNull(read(sample(4,20,false,false,false,4,2,1500),4,1550));
        assertNull(read(sample(Double.POSITIVE_INFINITY,20,false,false,false,4,0,1500),4,1550));
        assertNull(read(good,21,1550));
        assertNull(MediaSyncIndicator.measure(session,7,1,1000,1550,true,new MediaSyncIndicator.Sample(good,4)));
    }
    @Test void staleRevisionGenerationAndModeAreRejected(){
        var playing=sample(4,20,false,false,false,4,0,1500);
        var paused=sample(4,20,true,false,false,4,0,1500);
        var s=new MediaSyncIndicator.Sample(playing,4);
        assertNull(MediaSyncIndicator.measure(UUID.randomUUID(),7,1,1000,1510,false,s));
        assertNull(MediaSyncIndicator.measure(session,8,1,1000,1510,false,s));
        assertNull(MediaSyncIndicator.measure(session,7,2,1000,1510,false,s));
        assertNull(MediaSyncIndicator.measure(session,7,0,1000,1510,false,s));
        assertNull(MediaSyncIndicator.measure(session,7,1,1600,1650,false,s));
        assertNull(MediaSyncIndicator.measure(session,7,1,-5000,1510,false,s));
        assertEquals(new MediaSyncIndicator.Reading(4000,4000,0),
            MediaSyncIndicator.measure(session,7,2,1000,1510,false,new MediaSyncIndicator.Sample(paused,4)));
    }
}
