package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import ru.custommusic.AcousticZoneProfile;
import ru.custommusic.AcousticZoneProfile.Offsets;
import ru.custommusic.AcousticZoneProfile.Preset;
import ru.custommusic.AcousticZoneProfile.Settings;
import static org.junit.jupiter.api.Assertions.*;

final class AcousticZoneProfileTest {
    @Test void legacyAndUnfocusedOutputsPreserveExactSettings(){
        var base=new Settings(7,-4,2,true,90);
        assertSame(base,AcousticZoneProfile.apply(base,Preset.LEGACY.offsets(new Offsets(6,6,6)),true));
        assertSame(base,AcousticZoneProfile.apply(base,Preset.WARM.offsets(AcousticZoneProfile.ZERO),false));
        assertSame(base,AcousticZoneProfile.apply(base,Preset.CUSTOM.offsets(AcousticZoneProfile.ZERO),true));
    }
    @Test void realThreeBandOffsetsAndCrossoverRemainBounded(){
        var base=new Settings(11,10,-11,true,67);
        var adjusted=AcousticZoneProfile.apply(base,new Offsets(99,6,-99),true);
        assertEquals(new Settings(12,12,-12,true,67),adjusted);
        var plain=new Settings(0,0,0,false,199);
        assertEquals(new Settings(3,0,-2,false,199),AcousticZoneProfile.apply(plain,Preset.WARM.offsets(AcousticZoneProfile.ZERO),true));
        assertEquals(new Settings(-4,3,1,false,199),AcousticZoneProfile.apply(plain,Preset.VOICE.offsets(AcousticZoneProfile.ZERO),true));
        assertEquals(new Settings(-2,0,3,false,199),AcousticZoneProfile.apply(plain,Preset.CLEAR.offsets(AcousticZoneProfile.ZERO),true));
        assertEquals(new Settings(-2,4,-6,false,199),AcousticZoneProfile.apply(plain,Preset.CUSTOM.offsets(new Offsets(-2,4,-6)),true));
    }
    @Test void numericParameterBoundsDoNotOverflowOrChangeSpeakerKind(){
        var huge=new Settings(Integer.MAX_VALUE,Integer.MIN_VALUE,0,true,120);
        assertEquals(new Settings(12,-12,6,true,120),AcousticZoneProfile.apply(huge,new Offsets(6,-6,6),true));
        assertEquals(new Offsets(-6,0,6),new Offsets(Integer.MIN_VALUE,0,Integer.MAX_VALUE));
        assertSame(AcousticZoneProfile.ZERO,Preset.LEGACY.offsets(new Offsets(4,4,4)));
        assertSame(AcousticZoneProfile.ZERO,Preset.CUSTOM.offsets(null));
    }
}
