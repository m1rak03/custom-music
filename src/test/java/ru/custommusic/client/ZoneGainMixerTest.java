package ru.custommusic.client;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

final class ZoneGainMixerTest {
    private static final float EPS=.0001f;
    @Test void optInTransitionIsContinuousAndBounded(){
        Object a=new Object(),b=new Object(),unrelated=new Object();
        var m=new ZoneGainMixer<Object>();
        assertEquals(1,m.gain(a,0),EPS);
        assertTrue(m.select(List.of(a,b),List.of(a),.25f,600,0));
        assertEquals(1,m.gain(a,0),EPS);assertEquals(1,m.gain(b,0),EPS);
        assertEquals(.625f,m.gain(b,300),EPS);assertEquals(.25f,m.gain(b,600),EPS);
        assertTrue(m.select(List.of(a,b),List.of(b),.25f,600,600));
        assertEquals(1,m.gain(a,600),EPS);assertEquals(.25f,m.gain(b,600),EPS);
        assertEquals(.625f,m.gain(a,900),EPS);assertEquals(.625f,m.gain(b,900),EPS);
        assertEquals(.25f,m.gain(a,1200),EPS);assertEquals(1,m.gain(b,1200),EPS);
        assertEquals(1,m.gain(unrelated,900),EPS);
    }
    @Test void interruptedTransitionStartsAtCurrentGainAndClearRampsToNormal(){
        Object a=new Object(),b=new Object();
        var m=new ZoneGainMixer<Object>();m.select(List.of(a,b),List.of(a),0,600,1000);
        float halfway=m.gain(b,1300);
        m.select(List.of(a,b),List.of(b),0,600,1300);
        assertEquals(halfway,m.gain(b,1300),EPS);
        assertEquals(.75f,m.gain(b,1600),EPS);
        float before=m.gain(a,1600);m.clear(600,1600);
        assertFalse(m.active());assertEquals(before,m.gain(a,1600),EPS);
        assertEquals(1,m.gain(a,2200),EPS);assertEquals(1,m.gain(b,2200),EPS);
        m.prune(k->true,2200);assertTrue(m.empty());
    }
    @Test void repeatSameTargetDoesNotRestartAndChangeFloorRetargets(){
        Object a=new Object(),b=new Object();
        var m=new ZoneGainMixer<Object>();m.select(List.of(a,b),List.of(a),0,600,0);
        m.select(List.of(a,b),List.of(a),0,600,300);
        assertEquals(0,m.gain(b,600),EPS);
        m.retarget(.5f,600,600);assertEquals(0,m.gain(b,600),EPS);
        assertEquals(.25f,m.gain(b,900),EPS);assertEquals(.5f,m.gain(b,1200),EPS);
    }
    @Test void scopeAndIdentityResetCannotTransferToReplacement(){
        record Device(int id){}
        var old=new Device(1);var replacement=new Device(1);var a=new Device(2);
        var m=new ZoneGainMixer<Device>();
        m.select(List.of(old,a),List.of(a),0,600,0);
        assertEquals(0,m.gain(old,600),EPS);assertEquals(1,m.gain(replacement,600),EPS);
        m.prune(k->k!=old,700);assertEquals(1,m.gain(old,700),EPS);
        m.prune(k->k!=a,700);assertFalse(m.active());assertTrue(m.empty());
        assertFalse(m.select(List.of(old),List.of(replacement),.25f,600,800));
        assertTrue(m.empty());m.reset();assertEquals(1,m.gain(old,100),EPS);
    }
    @Test void invalidEmptyOrUnboundedScopeCannotMutateSelection(){
        Object a=new Object(),b=new Object();
        var m=new ZoneGainMixer<Object>();m.select(List.of(a,b),List.of(a),.25f,600,0);
        assertFalse(m.select(List.of(a,b),List.of(),0,600,100));
        assertFalse(m.select(List.of(a),List.of(b),0,600,100));
        assertFalse(m.select(List.of(a,b),List.of(a),Float.NaN,600,100));
        assertFalse(m.select(List.of(a,b),List.of(a),1.1f,600,100));
        assertFalse(m.select(List.of(a,b),List.of(a),0,99999,100));
        assertFalse(m.select(java.util.stream.IntStream.range(0,257).mapToObj(i->new Object()).toList(),List.of(a),0,600,100));
        assertTrue(m.active());assertEquals(.25f,m.gain(b,600),EPS);
    }
}
