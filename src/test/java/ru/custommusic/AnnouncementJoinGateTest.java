package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class AnnouncementJoinGateTest {
 @Test void noStateUntilExplicitClickAndOneUseOnly(){
  var g=new AnnouncementJoinGate();assertFalse(g.accept(10,4));g.arm(10,5);assertFalse(g.accept(11,6));assertTrue(g.accept(10,6));assertFalse(g.accept(10,7));
 }
 @Test void expiryClockRegressionAndWithdrawalCannotGrant(){
  var g=new AnnouncementJoinGate();g.arm(3,10);assertFalse(g.accept(3,9));assertFalse(g.accept(3,11));g.arm(5,20);assertFalse(g.accept(5,120));g.arm(6,130);g.clear();assertFalse(g.accept(6,131));
 }
 @Test void newExplicitChoiceReplacesEarlierReceipt(){
  var g=new AnnouncementJoinGate();g.arm(7,150);g.arm(8,151);assertFalse(g.accept(7,152));assertTrue(g.accept(8,153));g.arm(9,Long.MAX_VALUE);assertFalse(g.accept(9,Long.MAX_VALUE));
 }
}
