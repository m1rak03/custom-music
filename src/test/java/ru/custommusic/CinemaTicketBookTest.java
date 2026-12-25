package ru.custommusic;
import org.junit.jupiter.api.Test;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
class CinemaTicketBookTest{
 @Test void fullBookBoundedAndNoDuplicateRequest(){var b=new CinemaTicketBook();var first=UUID.randomUUID();var e=b.request(first);assertSame(e,b.request(first));for(int i=1;i<16;i++)assertNotNull(b.request(UUID.randomUUID()));assertNull(b.request(UUID.randomUUID()));assertEquals(16,b.entries().size());}
 @Test void grantChangesReceiptAndRevocationCannotBeReplayed(){var b=new CinemaTicketBook();var who=UUID.randomUUID();var e=b.request(who);var g=b.change(e,2);assertNotNull(g.token());assertEquals(2,g.state());assertNull(b.change(e,3));assertTrue(b.revoke(g));assertFalse(b.revoke(g));var again=b.request(who);assertNotNull(again);assertFalse(b.revoke(e));}
 @Test void cannotChangeGrantWithoutNewInvitation(){var b=new CinemaTicketBook();var e=b.change(b.request(UUID.randomUUID()),3);assertNull(b.change(e,2));assertEquals(3,b.entries().getFirst().state());assertNotNull(e.token());}
}
