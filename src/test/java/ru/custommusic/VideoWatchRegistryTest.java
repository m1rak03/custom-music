package ru.custommusic;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class VideoWatchRegistryTest {
 record Removed(Object level,UUID device,UUID viewer){}
 final List<Removed> revoked=new ArrayList<>();
 final Object world=new Object(),otherWorld=new Object();
 final VideoWatchRegistry<Object,String> leases=new VideoWatchRegistry<>((l,d,u)->revoked.add(new Removed(l,d,u)));
 final UUID a=UUID.randomUUID(),b=UUID.randomUUID(),viewer=UUID.randomUUID(),guest=UUID.randomUUID();

 @Test void noUnadmittedOrExpiredLeaseAndLimitRecovery(){
  assertFalse(leases.authorized(world,a,viewer,"first",100));
  assertTrue(leases.admit(world,a,viewer,"first",100,1));
  assertTrue(leases.authorized(world,a,viewer,"first",100));
  assertTrue(leases.admit(world,a,guest,"first",100,1));
  assertFalse(leases.admit(world,b,viewer,"second",101,1));
  assertFalse(leases.authorized(world,b,viewer,"second",101));
  assertFalse(leases.authorized(world,a,viewer,"different",101));
  assertTrue(leases.authorized(world,a,viewer,"first",101));
  assertTrue(leases.admit(world,b,viewer,"second",10_101,1),"Expired watch cannot block a new one");
  assertFalse(leases.authorized(world,a,viewer,"first",10_101));
  assertEquals(List.of(new Removed(world,a,viewer)),revoked);
  assertTrue(leases.viewers(world,a).containsKey(guest),"Another viewer remains independent");
 }

 @Test void leaveUsesOriginalPositionAndRevokesOnlyThatViewer(){
  leases.admit(world,a,viewer,"first",100,1);leases.admit(world,a,guest,"first",100,1);
  assertFalse(leases.leave(world,a,viewer,"different"));
  assertTrue(leases.leave(world,a,viewer,"first"));
  assertEquals(List.of(new Removed(world,a,viewer)),revoked);
  assertFalse(leases.authorized(world,a,viewer,"first",101));
  assertTrue(leases.authorized(world,a,guest,"first",101));
  assertFalse(leases.leave(world,a,viewer,"first"),"Duplicate LEAVE is harmless");
  leases.removeDevice(world,a);
  assertEquals(List.of(new Removed(world,a,viewer),new Removed(world,a,guest)),revoked);
  assertTrue(leases.devices(world).isEmpty());
 }

 @Test void dimensionChangeExpiryAndLifecycleRevokeAllMatchingLeases(){
  leases.admit(world,a,viewer,"first",100,2);leases.admit(world,b,guest,"second",100,2);
  assertTrue(leases.admit(otherWorld,a,viewer,"first",200,2));
  assertFalse(leases.authorized(world,a,viewer,"first",200));
  assertTrue(leases.authorized(otherWorld,a,viewer,"first",200));
  assertEquals(List.of(new Removed(world,a,viewer)),revoked);
  assertFalse(leases.authorized(otherWorld,a,viewer,"first",10201));
  assertEquals(List.of(new Removed(world,a,viewer),new Removed(otherWorld,a,viewer)),revoked);
  leases.removeLevel(world);
  assertEquals(3,revoked.size());assertEquals(new Removed(world,b,guest),revoked.get(2));
  leases.admit(world,a,viewer,"first",100,2);leases.admit(world,b,viewer,"second",100,2);
  leases.removeUser(viewer);assertTrue(leases.devices(world).isEmpty());assertEquals(5,revoked.size());
  leases.admit(otherWorld,b,guest,"second",100,1);leases.clear();assertEquals(6,revoked.size());
 }

 @Test void renewedWatchExtendsButCommandsDoNotRefreshLease(){
  leases.admit(world,a,viewer,"first",100,1);
  assertTrue(leases.authorized(world,a,viewer,"first",10_100),"Inclusive TTL");
  assertTrue(leases.admit(world,a,viewer,"first",10_100,1));
  assertTrue(leases.authorized(world,a,viewer,"first",20_100));
  assertFalse(leases.authorized(world,a,viewer,"first",20_101));
  assertEquals(List.of(new Removed(world,a,viewer)),revoked);
 }
}
