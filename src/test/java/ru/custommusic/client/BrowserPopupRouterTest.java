package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class BrowserPopupRouterTest {
    private static final String URL="https://popup.example.test/";
    private static final class Owner {
        Object current;
        boolean disposed,visible=true;
        final List<String> opened=new ArrayList<>();
        Owner(Object surface){current=surface;}
        boolean accepts(Object source){return !disposed&&visible&&current==source;}
    }
    private static final class Fixture {
        final Object a=new Object(),b=new Object();
        final Owner owner=new Owner(a);
        final Map<Object,Owner> owners=new IdentityHashMap<>();
        final Deque<Runnable> queued=new ArrayDeque<>();
        Fixture(){owners.put(a,owner);}
        boolean popup(Object source){return BrowserPopupDispatch.queueOwnedPopup(source,URL,owners::get,Owner::accepts,(o,url)->o.opened.add(url),queued::addLast);}
        void drain(){while(!queued.isEmpty())queued.removeFirst().run();}
    }
    @Test void activeOwnedPopupIsConsumedAndOpenedOnClientThread(){
        var f=new Fixture();
        assertTrue(f.popup(f.a));assertTrue(f.owner.opened.isEmpty());
        f.drain();assertEquals(List.of(URL),f.owner.opened);
    }
    @Test void unownedPopupStillDelegatesWithoutQueueing(){
        var f=new Fixture();
        assertFalse(f.popup(f.b));assertTrue(f.queued.isEmpty());
    }
    @Test void closingOwnerBeforeDeliveryDoesNotOpenTabs(){
        var f=new Fixture();assertTrue(f.popup(f.a));
        f.owner.disposed=true;f.owner.current=null;f.owners.remove(f.a);
        f.drain();assertTrue(f.owner.opened.isEmpty());
    }
    @Test void parkedSourceCannotOpenTabsInNewlySelectedTab(){
        var f=new Fixture();assertTrue(f.popup(f.a));
        f.owner.current=f.b;f.owners.put(f.b,f.owner); // A remains registered but parked.
        f.drain();assertTrue(f.owner.opened.isEmpty());
        assertTrue(f.popup(f.b));f.drain();assertEquals(List.of(URL),f.owner.opened);
    }
    @Test void sourceReassignedToAnotherOwnerCannotMutateEither(){
        var f=new Fixture();assertTrue(f.popup(f.a));
        var replacement=new Owner(f.a);f.owners.put(f.a,replacement);
        f.drain();assertTrue(f.owner.opened.isEmpty());assertTrue(replacement.opened.isEmpty());
    }
    @Test void detachedPersonalOwnerCannotOpenBackgroundTab(){
        var f=new Fixture();assertTrue(f.popup(f.a));f.owner.visible=false;
        f.drain();assertTrue(f.owner.opened.isEmpty());
    }
}
