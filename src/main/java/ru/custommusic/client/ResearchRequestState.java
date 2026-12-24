package ru.custommusic.client;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/** Read-only request identity and absolute deadlines. No client-owned research authorization. */
final class ResearchRequestState {
    static final long REFRESH_MS=8000, TIMEOUT_MS=6000, THROTTLE_MS=1100;
    private static final AtomicLong NONCES=new AtomicLong();
    record Scope(Object level,Object connection,Object player,Object screen,Object menu,int menuId) {
        boolean matches(Scope other) {
            return other!=null&&level!=null&&connection!=null&&player!=null&&screen!=null&&menu!=null
                    &&level==other.level&&connection==other.connection&&player==other.player
                    &&screen==other.screen&&menu==other.menu&&menuId==other.menuId;
        }
    }
    static final class Throttle {
        private Long last;
        boolean acquire(long now) {
            if(last!=null&&now>=last&&now-last<THROTTLE_MS)return false;
            last=now;return true;
        }
    }
    record Ticket(long nonce,long sentAt) {}
    private final Scope initial;
    private Ticket pending;
    private Long received;
    ResearchRequestState(Scope initial){this.initial=Objects.requireNonNull(initial);}
    boolean current(Scope live){return initial.matches(live);}
    Ticket begin(long now){received=null;return pending=new Ticket(NONCES.incrementAndGet(),now);}
    boolean accept(Scope live,int menuId,long nonce,long now) {
        if(!current(live)||menuId!=initial.menuId()||pending==null||pending.nonce()!=nonce||timedOut(now))return false;
        pending=null;received=now;return true;
    }
    boolean waiting(){return pending!=null;}
    boolean timedOut(long now){return pending!=null&&(now<pending.sentAt()||now-pending.sentAt()>=TIMEOUT_MS);}
    boolean fresh(long now){return received!=null&&now>=received&&now-received<REFRESH_MS;}
    void invalidate(){pending=null;received=null;}
}
