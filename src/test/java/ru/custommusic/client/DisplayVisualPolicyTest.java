package ru.custommusic.client;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class DisplayVisualPolicyTest{
 @Test void darkOrUnauthorizedNeverObservesOrDrawsContent(){for(boolean enabled:new boolean[]{false,true})for(boolean allowed:new boolean[]{false,true})for(int level:new int[]{0,35,100})assertEquals(enabled&&allowed&&level>0,DisplayVisualPolicy.content(enabled,level,allowed));}
 @Test void textBackgroundAndGameColorsObeyBrightnessWithoutChangingAlpha(){assertEquals(0x7f000000,DisplayVisualPolicy.dim(0x7faa7733,0));assertEquals(0xff553b19,DisplayVisualPolicy.dim(0xffaa7733,50));assertEquals(0xff123456,DisplayVisualPolicy.dim(0xff123456,1000));}
 @Test void gameKeepsOriginalPixelsWithExplicitAspectBox(){var auto=DisplayVisualPolicy.consoleFit(2,1,0);var portrait=DisplayVisualPolicy.consoleFit(2,1,4);assertEquals(16d/9,portrait.width()/portrait.height(),1e-8);assertTrue(portrait.width()<auto.width()&&portrait.height()<auto.height());}
 @Test void allDormantDesktopGeometryAndLabelsDimToExactPalette(){DesktopFallbackPaletteChecks.run();}
}
