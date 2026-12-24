package ru.custommusic;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import ru.custommusic.ServerTickReading.Mode;

final class ServerTickReadingTest {
    @Test void noInventedWarmupOrUnmeasurableValues(){
        var early=ServerTickReading.measured(1,25_000_000,50_000_000,Mode.NORMAL);
        assertEquals(-1,early.averageMicros());
        assertEquals(50_000,early.budgetMicros());
        var absent=ServerTickReading.measured(-1,0,-1,null);
        assertEquals(-1,absent.processedTicks());assertEquals(-1,absent.averageMicros());assertEquals(-1,absent.budgetMicros());assertEquals(Mode.UNKNOWN,absent.mode());
    }
    @Test void measurementsUseRealConfigAndNoEstimatedTps(){
        var busy=ServerTickReading.measured(408,53_250_000,40_000_000,Mode.NORMAL);
        assertEquals(408,busy.processedTicks());
        assertEquals(53_250,busy.averageMicros());
        assertEquals(40_000,busy.budgetMicros());assertTrue(busy.overBudget());
        var frozen=ServerTickReading.measured(100,51_000_000,45_000_000,Mode.FROZEN);
        assertFalse(frozen.overBudget());assertEquals(Mode.FROZEN,frozen.mode());
        assertFalse(ServerTickReading.measured(100,0,50_000_000,Mode.NORMAL).overBudget());
        assertFalse(ServerTickReading.measured(100,50_000_001,0,Mode.NORMAL).overBudget());
        assertFalse(ServerTickReading.measured(100,20_000_000,50_000_000,Mode.SPRINTING).overBudget());
    }
    @Test void unboundedOrInconsistentWireNumbersRejected(){
        assertThrows(IllegalArgumentException.class,()->new ServerTickReading(-2,1,10,Mode.NORMAL));
        assertThrows(IllegalArgumentException.class,()->new ServerTickReading(5,1,10,Mode.NORMAL));
        assertThrows(IllegalArgumentException.class,()->new ServerTickReading(500,Long.MAX_VALUE,10,Mode.NORMAL));
        assertThrows(IllegalArgumentException.class,()->new ServerTickReading(500,50,-2,Mode.NORMAL));
        var safe=ServerTickReading.measured(100,Long.MAX_VALUE,Long.MAX_VALUE,Mode.SPRINTING);
        assertEquals(-1,safe.averageMicros());assertEquals(-1,safe.budgetMicros());
    }
}
