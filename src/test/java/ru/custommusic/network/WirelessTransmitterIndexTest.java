package ru.custommusic.network;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
final class WirelessTransmitterIndexTest {
 private record Device(int serial,boolean transmitter,UUID network,UUID bound,int x,int range){}
 private record Edge(int receiver,int transmitter){}
 private static boolean inRange(Device rx,Device tx){long dx=(long)rx.x-tx.x();return dx*dx<=tx.range()*(long)tx.range();}
 @Test void matchingVisitsAreLinearAcross1000IndependentNetworksAndPreserveDuplicates(){
  List<Device> devices=new ArrayList<>();int serial=0;
  for(int n=0;n<1000;n++){
   UUID net=new UUID(0,n+1);
   devices.add(new Device(serial++,true,net,null,n*20,12));
   devices.add(new Device(serial++,false,null,net,n*20+3,0));
   // Same UUID may legitimately identify more than one loaded transmitter.
   if(n%10==0){
    devices.add(new Device(serial++,true,net,null,n*20+5,4)); // second in range
    devices.add(new Device(serial++,true,net,null,n*20+30,4)); // third out of range
   }
  }
  devices.add(new Device(serial++,true,null,null,0,20));
  devices.add(new Device(serial++,false,null,null,0,0));
  devices.add(new Device(serial++,false,null,new UUID(0,2000),0,0)); // unmatched binding
  devices.add(null);
  var baseline=new HashSet<Edge>();var optimized=new HashSet<Edge>();int baselineVisits=0;
  for(Device rx:devices)if(rx!=null&&!rx.transmitter&&rx.bound!=null)for(Device tx:devices){
   baselineVisits++;
   if(tx!=null&&tx.transmitter&&rx.bound.equals(tx.network)&&inRange(rx,tx))baseline.add(new Edge(rx.serial,tx.serial));
  }
  AtomicInteger classification=new AtomicInteger(),keys=new AtomicInteger();
  var index=WirelessTransmitterIndex.build(devices,d->{classification.incrementAndGet();return d.transmitter;},d->{keys.incrementAndGet();return d.network;});
  int groupedVisits=0;
  for(Device rx:devices)if(rx!=null&&!rx.transmitter&&rx.bound!=null)for(Device tx:index.matching(rx.bound)){
   groupedVisits++;if(inRange(rx,tx))optimized.add(new Edge(rx.serial,tx.serial));
  }
  assertEquals(baseline,optimized);assertEquals(1100,optimized.size());
  assertEquals(1000,index.networkCount());assertEquals(1200,groupedVisits);
  assertEquals(devices.size()-1,classification.get());assertEquals(1201,keys.get());
  assertEquals(1001*devices.size(),baselineVisits);
  assertTrue(baselineVisits>500*(classification.get()+groupedVisits),"Candidate work scales with loaded devices plus matching pairs, not all receivers times all devices");
 }
 @Test void exactMatchingOrderAndNullMissingBindingsDoNotDropSameNetworkMembers(){
  var shared=new UUID(1,1);var different=new UUID(2,2);
  var a=new Device(0,true,shared,null,8,2);var b=new Device(1,true,shared,null,16,5);
  var index=WirelessTransmitterIndex.build(Arrays.asList(null,a,new Device(2,false,shared,shared,8,0),b,new Device(3,true,null,null,0,0)),Device::transmitter,Device::network);
  assertEquals(List.of(a,b),index.matching(shared));assertTrue(index.matching(null).isEmpty());assertTrue(index.matching(different).isEmpty());
 }
}
