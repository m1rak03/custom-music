package ru.custommusic.client;

import static org.junit.jupiter.api.Assertions.*;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class HeadphoneSleepTimerTest {
    final Object level=new Object(), player=new Object(), stack=new Object();
    final UUID id=UUID.randomUUID();
    final HeadphoneSleepTimer.Scope a=new HeadphoneSleepTimer.Scope(level,player,stack,id);
    final HeadphoneSleepTimer timer=new HeadphoneSleepTimer();
    final AtomicInteger pauses=new AtomicInteger();

    @Test void optionalAndBoundedWithoutImplicitStartOrExtension() {
        assertTrue(timer.mayPlay(a,0)); assertFalse(timer.start(null,15,0));
        assertFalse(timer.start(a,0,0)); assertFalse(timer.start(a,241,0));
        assertTrue(timer.start(a,240,0)); assertEquals(14400,timer.remaining(a,0));
        assertFalse(timer.start(a,Integer.MAX_VALUE,1)); assertEquals(14400,timer.remaining(a,1));
    }
    @Test void deadlineBlocksBothBeforeAndAfterTickAndSuspendsExactlyOnce() {
        assertTrue(timer.start(a,1,10)); assertEquals(60,timer.remaining(a,10));
        assertEquals(1,timer.remaining(a,60009)); assertTrue(timer.mayPlay(a,60009));
        assertFalse(timer.mayPlay(a,60010)); timer.tick(a,60010,pauses::incrementAndGet);
        timer.tick(a,90000,pauses::incrementAndGet); assertEquals(1,pauses.get());
        assertTrue(timer.sleeping(a)); assertFalse(timer.start(a,1,90000));
        assertFalse(timer.cancel(a,90000)); assertTrue(timer.wake(a)); assertTrue(timer.mayPlay(a,90000));
    }
    @Test void cancellationBeforeDeadlineDoesNotTouchOutput() {
        assertTrue(timer.start(a,5,100)); assertTrue(timer.cancel(a,101));
        timer.tick(a,999999,pauses::incrementAndGet);
        assertEquals(0,pauses.get()); assertFalse(timer.sleeping(a)); assertEquals(0,timer.remaining(a,101));
    }
    @Test void dueCannotBeCancelledOrRearmedWithoutExplicitWake() {
        timer.start(a,1,0); assertFalse(timer.cancel(a,60000)); assertFalse(timer.start(a,10,60000));
        timer.tick(a,60001,pauses::incrementAndGet); assertEquals(1,pauses.get());
    }
    @Test void replacementEvenWithCopiedIdAndWorldOrPlayerChangesCancel() {
        for (var other:new HeadphoneSleepTimer.Scope[]{null,
            new HeadphoneSleepTimer.Scope(new Object(),player,stack,id),
            new HeadphoneSleepTimer.Scope(level,new Object(),stack,id),
            new HeadphoneSleepTimer.Scope(level,player,new Object(),id),
            new HeadphoneSleepTimer.Scope(level,player,stack,UUID.randomUUID())}) {
            assertTrue(timer.start(a,1,0)); assertTrue(timer.mayPlay(other,80000));
            timer.tick(other,80000,pauses::incrementAndGet); timer.tick(a,80001,pauses::incrementAndGet);
            assertEquals(0,pauses.get()); assertTrue(timer.mayPlay(a,80001));
        }
    }
    @Test void aDifferentPlayerCannotCancelOrWakeTheBoundHeadset() {
        var other=new HeadphoneSleepTimer.Scope(level,new Object(),stack,id);
        timer.start(a,1,0); assertFalse(timer.cancel(other,1)); timer.tick(a,60000,pauses::incrementAndGet);
        assertFalse(timer.wake(other)); assertFalse(timer.mayPlay(a,60001));
        timer.reset(); assertTrue(timer.mayPlay(a,60001));
    }
    @Test void rearmStartsCountdownFromNewPress() {
        timer.start(a,1,300); timer.start(a,2,30300);
        assertEquals(120,timer.remaining(a,30300)); assertTrue(timer.mayPlay(a,60300));
    }
}
