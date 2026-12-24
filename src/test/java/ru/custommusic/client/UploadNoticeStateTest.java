package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class UploadNoticeStateTest {
 @Test void terminalEventsOnlyOnceAndBurstsCoalesceIncludingTheirTail(){
  var state=new UploadNoticeState();var session=new Object();var player=new Object();var world=new Object();
  state.session(session,world,player);assertNull(state.take(0));
  state.add(UploadNoticeState.Outcome.CONFIRMED);assertEquals(new UploadNoticeState.Batch(1,0,0),state.take(-100));
  state.add(UploadNoticeState.Outcome.UNCONFIRMED);state.add(UploadNoticeState.Outcome.STOPPED);state.add(UploadNoticeState.Outcome.UNCONFIRMED);
  assertNull(state.take(500));assertEquals(new UploadNoticeState.Batch(0,2,1),state.take(5_000_000_000L));assertNull(state.take(6_000_000_000L));
 }
 @Test void goingOfflineOrChangingPlayerWorldOrConnectionDropsOldOutcome(){
  var s=new UploadNoticeState();Object c=new Object(),w=new Object(),p=new Object();
  s.add(UploadNoticeState.Outcome.CONFIRMED);assertNull(s.take(0));s.session(c,w,p);
  s.add(UploadNoticeState.Outcome.CONFIRMED);s.session(c,new Object(),p);assertNull(s.take(0));
  s.add(UploadNoticeState.Outcome.UNCONFIRMED);s.session(new Object(),w,p);assertNull(s.take(1));
  s.add(UploadNoticeState.Outcome.STOPPED);s.session(c,w,new Object());assertNull(s.take(2));
  s.add(UploadNoticeState.Outcome.CONFIRMED);s.session(null,null,null);s.add(UploadNoticeState.Outcome.CONFIRMED);assertNull(s.take(3));
 }
 @Test void successRequiresMatchingCommittedIdentityAndFullWriteAcknowledgement(){
  var id=java.util.UUID.randomUUID();
  assertTrue(UploadNoticeState.committed(id,id,6,6,6));
  assertFalse(UploadNoticeState.committed(id,id,6,5,6));assertFalse(UploadNoticeState.committed(id,id,6,6,5));
  assertFalse(UploadNoticeState.committed(id,java.util.UUID.randomUUID(),6,6,6));assertFalse(UploadNoticeState.committed(null,null,0,0,0));
 }
}
