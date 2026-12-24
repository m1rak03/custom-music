package ru.custommusic;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static ru.custommusic.SpeakerRedstone.Mode.*;
class SpeakerRedstoneTest {
    @Test void defaultsAreOffAndUnknownSavedValuesFailClosed() {
        var state=new SpeakerRedstone();
        assertEquals(OFF,state.mode());assertFalse(state.observe(true));assertEquals(0,state.output(true,100));
        assertEquals(OFF,SpeakerRedstone.Mode.read(-1));assertEquals(OFF,SpeakerRedstone.Mode.read(1000));
    }
    @Test void pulseUsesOnlyActualLowToHighTransitionAfterBaseline() {
        var state=new SpeakerRedstone();state.select(PULSE);
        assertFalse(state.observe(true));assertFalse(state.observe(true));assertFalse(state.observe(false));
        assertTrue(state.observe(true));assertFalse(state.observe(true));assertFalse(state.observe(false));assertTrue(state.observe(true));
        assertEquals(0,state.output(true,100),"Input mode cannot provide feedback comparator output");
    }
    @Test void modeChangesChunkReloadAndUnknownSignalNeverCreateSyntheticPulse() {
        var state=new SpeakerRedstone();state.select(PULSE);assertFalse(state.observe(false));
        assertFalse(state.observe(null));assertFalse(state.observe(true));assertFalse(state.observe(false));assertTrue(state.observe(true));
        state.select(COMPARATOR);assertFalse(state.observe(false));assertFalse(state.observe(true));
        state.select(PULSE);assertFalse(state.observe(true));assertFalse(state.observe(false));assertTrue(state.observe(true));
    }
    @Test void outputReflectsCurrentEnabledAndVolumeDoesNotRespondToInput() {
        var state=new SpeakerRedstone();state.select(COMPARATOR);
        assertEquals(0,state.output(false,100));assertEquals(0,state.output(true,0));
        assertEquals(2,state.output(true,10));assertEquals(8,state.output(true,50));assertEquals(15,state.output(true,100));
        assertEquals(0,state.output(true,-10));assertEquals(15,state.output(true,500));
        assertFalse(state.observe(false));assertFalse(state.observe(true));
    }
}
