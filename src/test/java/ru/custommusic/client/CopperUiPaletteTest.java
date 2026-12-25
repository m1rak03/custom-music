package ru.custommusic.client;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Numeric contrast and geometry; deliberately independent of any OpenGL/client process. */
class CopperUiPaletteTest {
    private static double linear(int n){double v=n/255d;return v<=.04045?v/12.92:Math.pow((v+.055)/1.055,2.4);}
    private static double luminance(int rgb){return .2126*linear(rgb>>16&255)+.7152*linear(rgb>>8&255)+.0722*linear(rgb&255);}
    private static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    private static void atLeast(int fg,int bg,double ratio){assertTrue(contrast(fg,bg)>=ratio,()->String.format("%06x on %06x: %.2f",fg&0xffffff,bg&0xffffff,contrast(fg,bg)));}

    @Test void readableNormalHoverSelectedPrimaryAndDisabledRoles(){
        atLeast(CopperUiPalette.INK,CopperUiPalette.PANEL,4.5);
        atLeast(CopperUiPalette.MUTED,CopperUiPalette.PANEL,4.5);
        atLeast(CopperUiPalette.INK,CopperUiPalette.BUTTON,4.5);
        atLeast(CopperUiPalette.INK,CopperUiPalette.HOVER,4.5);
        atLeast(CopperUiPalette.INK,CopperUiPalette.SELECTED,4.5);
        atLeast(CopperUiPalette.FRAME,CopperUiPalette.COPPER,4.5);
        atLeast(CopperUiPalette.FRAME,CopperUiPalette.COPPER_HOVER,4.5);
        atLeast(CopperUiPalette.DISABLED_INK,CopperUiPalette.DISABLED,3);
        atLeast(CopperUiPalette.BUTTON_BORDER,CopperUiPalette.BUTTON,3);
        atLeast(CopperUiPalette.HOVER_BORDER,CopperUiPalette.HOVER,3);
        atLeast(CopperUiPalette.FOCUS,CopperUiPalette.HOVER,3);
        atLeast(CopperUiPalette.COPPER,CopperUiPalette.SELECTED,3);
        for(int fg:new int[]{CopperUiPalette.GREEN,CopperUiPalette.AMBER,CopperUiPalette.RED})
            atLeast(fg,CopperUiPalette.PANEL,4.5);
    }

    @Test void lightDesktopChromePreservesDarkReadableText(){
        for(int fg:new int[]{CopperUiPalette.LIGHT_INK,CopperUiPalette.LIGHT_MUTED,CopperUiPalette.LIGHT_COPPER})
            atLeast(fg,CopperUiPalette.LIGHT_SURFACE,4.5);
        assertNotEquals(CopperUiPalette.COPPER,CopperUiPalette.LIGHT_COPPER);
    }

    @Test void nativePanelAndSlotCoordinatesRoundTripAtSixGuiSizesAndAllFiveScales(){
        for(int[] size:new int[][]{{1600,900},{854,480},{640,360},{427,240},{320,180},{176,112}})
            for(int pct:new int[]{100,125,150,175,200}){
                var layout=ControlPanelGeometry.fitNative(size[0],size[1],310,240,pct);
                assertTrue(layout.left()*layout.scale()>=0&&layout.top()*layout.scale()>=0);
                assertTrue((layout.left()+310)*layout.scale()<=size[0]+.001);
                assertTrue((layout.top()+240)*layout.scale()<=size[1]+.001);
                // The actual EngineeringMenu first slot is (90,137); a clickable
                // native pixel inside its 16x16 rectangle maps right back to it.
                double slotX=layout.left()+90,slotY=layout.top()+137;
                for(int delta:new int[]{0,8,15}){
                    assertEquals(slotX+delta,layout.logical((slotX+delta)*layout.scale()),.0001);
                    assertEquals(slotY+delta,layout.logical((slotY+delta)*layout.scale()),.0001);
                }
            }
    }
}
