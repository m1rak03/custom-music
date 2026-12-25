package ru.custommusic;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import ru.custommusic.AdaptiveQualityPolicy.Profile;
import static org.junit.jupiter.api.Assertions.*;

class WebWallQualityPostTest {
    @Test void changedOrRetiredTicketCannotPostAndAnotherLeaseCannotReuseIt(){
        var controller=new WebWallQualityController();
        var ceiling=new Profile(1280,720,30,82);
        var previous=controller.capture(ceiling,false,0,1_000_000,false);
        assertNotNull(previous);
        var other=new WebWallQualityController();
        var anotherLease=other.capture(ceiling,false,0,1_000_000,false);
        var posted=new AtomicInteger();
        assertFalse(controller.post(anotherLease,()->{posted.incrementAndGet();return true;}));
        var current=controller.capture(new Profile(854,480,20,78),false,1_000_000_000L,1_000_000,false);
        assertNotNull(current);assertFalse(controller.current(previous));
        assertFalse(controller.post(previous,()->{posted.incrementAndGet();return true;}));
        assertEquals(0,posted.get());
        assertTrue(controller.post(current,()->{posted.incrementAndGet();return true;}));
        assertEquals(1,posted.get());
        controller.close();
        assertFalse(controller.post(current,()->{posted.incrementAndGet();return true;}));
        assertEquals(1,posted.get());
        other.close();
    }

    @Test void automaticSkipsNonWritableChannelAtCadenceAndNeverPostsImageWhileBlocked(){
        var ceiling=new Profile(1280,720,30,82);
        var manual=new WebWallQualityController();var automatic=new WebWallQualityController();
        long interval=ceiling.intervalNanos(),budget=1_000_000L;
        var manualTicket=manual.capture(ceiling,false,0,budget,false,false);
        assertNotNull(manualTicket,"Manual still captures under the existing scheduler");
        var posted=new AtomicInteger();
        assertTrue(manual.post(manualTicket,()->{fail("Manual must not inspect channel writability");return false;},()->{posted.incrementAndGet();return true;}));
        assertNull(automatic.capture(ceiling,true,0,budget,false,false),"Auto records only the due blocked attempt");
        assertNull(automatic.capture(ceiling,true,1,budget,false,true),"Writability recovery cannot bypass cadence");
        var ticket=automatic.capture(ceiling,true,interval,budget,false,true);
        assertNotNull(ticket);
        assertFalse(automatic.post(ticket,()->false,()->{posted.incrementAndGet();return true;}),"In-flight encode cannot enqueue while outbound buffer is non-writable");
        assertEquals(1,posted.get());
        assertTrue(automatic.post(ticket,()->true,()->{posted.incrementAndGet();return true;}));
        assertEquals(2,posted.get());
        manual.close();automatic.close();
    }

    @Test void persistentLocalNonWritabilityProducesPressureButManualStillUsesExactProfile(){
        var ceiling=new Profile(1280,720,30,82);
        var automatic=new WebWallQualityController();var manual=new WebWallQualityController();
        long budget=2_000_000L;
        for(long t=0;t<=3*AdaptiveQualityPolicy.SECOND;t+=10_000_000L){
            assertNull(automatic.capture(ceiling,true,t,budget,false,false));
            manual.capture(ceiling,false,t,budget,false,false);
        }
        assertNotEquals(ceiling,automatic.effective(),"Two consecutive blocked windows can downshift");
        assertEquals(ceiling,manual.effective(),"Nonwritability does not change manual settings");
    }
}
