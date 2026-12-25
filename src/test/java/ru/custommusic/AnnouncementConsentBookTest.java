package ru.custommusic;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
class AnnouncementConsentBookTest {
 record Actor(String name){}
 @Test void noAudienceBeforePersonalConfirmationAndTokensNotTransferable(){
  var host=new Actor("Host");var alice=new Actor("Alice");var bob=new Actor("Bob");var b=new AnnouncementConsentBook<Actor,String,String>();
  var event=b.open(host,"exact route",100,500);assertNotNull(event);assertTrue(b.listeners().isEmpty());
  var offers=b.offer(alice,101,e->"local two speakers");var token=offers.getFirst().token();
  assertNull(b.join(bob,token,102,e->"local two speakers"));assertTrue(b.listeners().isEmpty());
  var joined=b.join(alice,token,102,e->"local two speakers");assertNotNull(joined);assertEquals(1,b.listeners().size());
  assertNull(b.join(alice,token,103,e->"local two speakers"));
  var bobOffer=b.offer(bob,103,e->"only local second speaker");assertNotNull(b.join(bob,bobOffer.getFirst().token(),104,e->"only local second speaker"));
  assertEquals(2,b.listeners().size());
 }
 @Test void changedProjectionRejectsAndConsumesReceipt(){
  var a=new Actor("host");var b=new Actor("listener");var book=new AnnouncementConsentBook<Actor,String,String>();book.open(a,"routeA",10,600);
  var old=book.offer(b,11,e->"old scope").getFirst();assertNull(book.join(b,old.token(),12,e->"changed scope"));assertNull(book.join(b,old.token(),13,e->"old scope"));
  var fresh=book.offer(b,13,e->"new scope").getFirst();assertNotNull(book.join(b,fresh.token(),14,e->"new scope"));
 }
 @Test void sameUuidEquivalentActorDoesNotInheritConsentAfterReconnect(){
  var h=new Actor("host");var a=new Actor("listener");var book=new AnnouncementConsentBook<Actor,String,String>();book.open(h,"route",50,200);
  var token=book.offer(a,50,e->"speaker").getFirst().token();assertNotNull(book.join(a,token,51,e->"speaker"));var replacement=new Actor("listener");
  assertNull(book.listener(replacement));assertNull(book.join(replacement,token,52,e->"speaker"));book.forget(a);assertTrue(book.listeners().isEmpty());
 }
 @Test void ownerStopExpiryNoRefreshAndCapacity(){
  var host=new Actor("H");var book=new AnnouncementConsentBook<Actor,String,String>();var e=book.open(host,"route",100,600);
  for(int i=0;i<AnnouncementConsentBook.MAX_LISTENERS;i++){var r=new Actor("guest"+i);var token=book.offer(r,102,v->"visible").getFirst().token();assertNotNull(book.join(r,token,103,v->"visible"));}
  var outside=new Actor("extra");var offer=book.offer(outside,110,v->"visible");assertTrue(offer.isEmpty()||book.join(outside,offer.getFirst().token(),111,v->"visible")==null);
  assertEquals(AnnouncementConsentBook.MAX_LISTENERS,book.listeners().size());assertEquals(700,e.end());assertEquals(AnnouncementConsentBook.MAX_LISTENERS,book.close(host).size());assertTrue(book.listeners().isEmpty());assertTrue(book.events().isEmpty());
  var next=book.open(host,"new",900,40);assertTrue(next.live(939));assertFalse(next.live(940));assertFalse(next.live(899));
 }
 @Test void expiredOfferNeverWorksAndHostCannotJoinOwnEvent(){
  var h=new Actor("host");var a=new Actor("anon");var b=new AnnouncementConsentBook<Actor,String,String>();b.open(h,"scope",10,600);assertTrue(b.offer(h,11,e->"view").isEmpty());
  var old=b.offer(a,11,e->"scope").getFirst();assertNull(b.join(a,old.token(),111,e->"scope"));
  var latest=b.offer(a,12,e->"scope").getFirst();b.close(h);b.open(h,"scope",13,600);assertNull(b.join(a,latest.token(),14,e->"scope"));
 }
 @Test void boundedEventsAndReentrantRevocationDuringRealAclResolve(){
  var host=new Actor("one");var guest=new Actor("guest");var b=new AnnouncementConsentBook<Actor,String,String>();b.open(host,"source",10,50);
  for(int i=1;i<AnnouncementConsentBook.MAX_EVENTS;i++)assertNotNull(b.open(new Actor("h"+i),"x",10,50));
  assertNull(b.open(new Actor("overflow"),"x",10,50));
  var invites=b.offer(guest,11,e->{if(e.host()==host){b.close(host);return "stale";}return "visible";});
  assertEquals(AnnouncementConsentBook.MAX_EVENTS-1,invites.size());
  var chosen=invites.getFirst();assertNull(b.join(guest,chosen.token(),12,e->{b.close(e.host());return "visible";}));assertTrue(b.listeners().isEmpty());
 }
}
