package ru.custommusic;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MediaFallbackStateTest{
    private final UUID a=UUID.randomUUID(),b=UUID.randomUUID();
    @Test void backupRequiresTenStableTicksAndDropsInvalidActiveRouteImmediately(){
        var f=new MediaFallbackState();
        assertEquals(new MediaFallbackState.Decision(a,-1),f.evaluate(0,a,a,b,true,true));
        assertEquals(new MediaFallbackState.Decision(null,11),f.evaluate(1,a,a,b,false,true));
        assertEquals(new MediaFallbackState.Decision(null,11),f.evaluate(10,null,a,b,false,true));
        assertEquals(new MediaFallbackState.Decision(b,-1),f.evaluate(11,null,a,b,false,true));
        assertEquals(new MediaFallbackState.Decision(null,-1),f.evaluate(12,b,a,b,false,false));
    }
    @Test void primaryMustRemainStableFortyTicksBeforeReturningFromBackup(){
        var f=new MediaFallbackState();
        assertEquals(new MediaFallbackState.Decision(b,50),f.evaluate(10,b,a,b,true,true));
        assertEquals(new MediaFallbackState.Decision(b,-1),f.evaluate(20,b,a,b,false,true));
        assertEquals(new MediaFallbackState.Decision(b,61),f.evaluate(21,b,a,b,true,true));
        assertEquals(new MediaFallbackState.Decision(b,61),f.evaluate(60,b,a,b,true,true));
        assertEquals(new MediaFallbackState.Decision(a,-1),f.evaluate(61,b,a,b,true,true));
    }
    @Test void noUsableBackupCannotSwitchAndPrimaryRecoversWithoutDelay(){
        var f=new MediaFallbackState();
        assertNull(f.evaluate(1,a,a,b,false,false).selected());
        assertEquals(a,f.evaluate(2,null,a,b,true,false).selected());
        assertEquals(a,f.evaluate(3,b,a,b,true,false).selected());
        f.clear();
        assertNull(f.evaluate(4,null,a,a,false,true).selected());
        assertNull(f.evaluate(5,null,a,null,false,true).selected());
    }
    @Test void changingBackupIdentityOrGoingBackwardsRestartsDelay(){
        var f=new MediaFallbackState();var c=UUID.randomUUID();
        assertEquals(110,f.evaluate(100,a,a,b,false,true).recheckAt());
        assertEquals(115,f.evaluate(105,null,a,c,false,true).recheckAt());
        assertEquals(60,f.evaluate(50,null,a,c,false,true).recheckAt());
        assertEquals(c,f.evaluate(60,null,a,c,false,true).selected());
    }
}
