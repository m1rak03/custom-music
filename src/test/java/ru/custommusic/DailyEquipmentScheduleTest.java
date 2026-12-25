package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DailyEquipmentScheduleTest {
    @Test void skippedTimeAndRollbackNeverReplayAttempt(){
        var s=new DailyEquipmentSchedule();s.setTick(14000);s.arm();assertFalse(s.take(13999));assertTrue(s.take(14000));assertFalse(s.take(14000));
        var persisted=DailyEquipmentSchedule.restore(s.tick(),s.armed(),s.lastAttempt());assertFalse(persisted.take(14000));assertFalse(persisted.take(38001));
        assertTrue(persisted.take(62000));assertFalse(persisted.take(38000));persisted.setTick(2400);assertFalse(persisted.armed());
    }
    @Test void invalidScheduleDefaultsOff(){
        assertFalse(DailyEquipmentSchedule.restore(24000,true,0).armed());
        assertFalse(DailyEquipmentSchedule.restore(10,true,-99).armed());
        var s=new DailyEquipmentSchedule();assertThrows(IllegalArgumentException.class,()->s.setTick(-1));assertFalse(s.take(-1));
    }
}
