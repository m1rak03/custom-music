package ru.custommusic;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
final class MediaPriorityDuckingTest {
 @Test void boundedRanksDoNotFallThroughToUnlistedSource(){
  assertTrue(PriorityOrder.valid(List.of(4,3,2,1)));
  assertFalse(PriorityOrder.valid(List.of(4,4)));
  assertFalse(PriorityOrder.valid(List.of(5,4,3,2,1)));
  var available=Set.of("other","second");assertEquals("second",PriorityOrder.first(List.of("first","second"),available::contains));
  assertNull(PriorityOrder.first(List.of("first"),available::contains));
 }
 @Test void numericalGainGlidesAndRestoresWithoutOvershoot(){
  var envelope=new DuckingEnvelope();assertEquals(1f,envelope.gain(0));envelope.target(true,10);
  assertEquals(1f,envelope.gain(10));assertEquals(.675f,envelope.gain(12.5),1e-5);assertEquals(.35f,envelope.gain(15));
  envelope.target(false,15);assertEquals(.675f,envelope.gain(20),1e-5);assertEquals(1f,envelope.gain(25));
  envelope.target(true,30);float middle=envelope.gain(32);envelope.target(false,32);assertEquals(middle,envelope.gain(32));assertEquals(1f,envelope.gain(42));
 }
}
