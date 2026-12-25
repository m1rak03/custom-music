package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ResearchRequestStateTest {
    private final Object level=new Object(),connection=new Object(),player=new Object(),screen=new Object(),menu=new Object();
    private ResearchRequestState.Scope scope(int menuId){return new ResearchRequestState.Scope(level,connection,player,screen,menu,menuId);}
    @Test void exactContextAndNonceRequiredAndFreshnessExpires() {
        var live=scope(8);var state=new ResearchRequestState(live);var ticket=state.begin(100);
        assertFalse(state.accept(live,9,ticket.nonce(),101));assertFalse(state.accept(live,8,ticket.nonce()+1,101));
        assertFalse(state.accept(new ResearchRequestState.Scope(level,connection,player,new Object(),menu,8),8,ticket.nonce(),101));
        assertFalse(state.accept(new ResearchRequestState.Scope(level,connection,new Object(),screen,menu,8),8,ticket.nonce(),101));
        assertFalse(state.accept(new ResearchRequestState.Scope(level,connection,player,screen,new Object(),8),8,ticket.nonce(),101));
        assertTrue(state.accept(live,8,ticket.nonce(),102));assertTrue(state.fresh(8101));assertFalse(state.fresh(8102));assertFalse(state.accept(live,8,ticket.nonce(),103));
    }
    @Test void delayedCallbackBeforeTickCannotRenewTimeout() {
        var live=scope(-1);var state=new ResearchRequestState(live);var old=state.begin(100);
        assertFalse(state.accept(live,-1,old.nonce(),6100));assertTrue(state.timedOut(6100));assertFalse(state.fresh(6100));
        state.invalidate();var fresh=state.begin(6200);assertNotEquals(old.nonce(),fresh.nonce());assertFalse(state.accept(live,-1,old.nonce(),6201));assertTrue(state.accept(live,-1,fresh.nonce(),6201));
    }
    @Test void invalidationAndNewScreenNeverReuseProgress() {
        var live=scope(-1);var state=new ResearchRequestState(live);var a=state.begin(100);assertTrue(state.accept(live,-1,a.nonce(),101));state.invalidate();assertFalse(state.fresh(102));
        var next=new ResearchRequestState(live);var b=next.begin(102);assertNotEquals(a.nonce(),b.nonce());assertFalse(next.accept(live,-1,a.nonce(),103));assertTrue(next.accept(live,-1,b.nonce(),103));
        assertFalse(next.current(new ResearchRequestState.Scope(new Object(),connection,player,screen,menu,-1)));assertFalse(next.current(new ResearchRequestState.Scope(level,new Object(),player,screen,menu,-1)));
    }
    @Test void sharedThrottleAndClockResetBoundRequests() {
        var throttle=new ResearchRequestState.Throttle();assertTrue(throttle.acquire(100));assertFalse(throttle.acquire(1199));assertTrue(throttle.acquire(1200));assertTrue(throttle.acquire(10));assertFalse(throttle.acquire(20));
    }
}
