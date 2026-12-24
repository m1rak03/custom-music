package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class CinemaShowClockTest{
 @Test void nextOccurrenceAlwaysFuture(){assertEquals(24000,CinemaShowClock.next(0,0));assertEquals(6000,CinemaShowClock.next(5999,1));assertEquals(30000,CinemaShowClock.next(6000,1));assertEquals(24000,CinemaShowClock.next(23999,0));assertEquals(18000,CinemaShowClock.next(0,3));}
 @Test void malformedInputsAreRefused(){assertEquals(-1,CinemaShowClock.next(-1,1));assertEquals(-1,CinemaShowClock.next(Long.MAX_VALUE,0));assertEquals(-1,CinemaShowClock.next(1,4));}
 @Test void operatorRewindsWorldMoreThanOneDay(){assertEquals(2880,CinemaShowClock.remainingMinutes(48000,0));assertEquals(Integer.MAX_VALUE,CinemaShowClock.remainingMinutes(Long.MAX_VALUE,0));}
 @Test void countdownUsesWorldMinutesNotRealTime(){assertEquals(1,CinemaShowClock.remainingMinutes(6000,5999));assertEquals(60,CinemaShowClock.remainingMinutes(6000,5000));assertEquals(0,CinemaShowClock.remainingMinutes(6000,6100));assertEquals(1440,CinemaShowClock.remainingMinutes(24000,0));}
}
