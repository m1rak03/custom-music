package ru.custommusic.client;

/** Exact RGB fixture from the real desktop fallback palette; no Minecraft or media dependencies. */
final class DesktopFallbackPaletteChecks {
    private static int checked;
    private static void equal(int expected,int actual){
        if(expected!=actual)throw new AssertionError("Expected 0x"+Integer.toHexString(expected)+" but got 0x"+Integer.toHexString(actual));
        checked++;
    }
    static void run(){
        checked=0;
        var colors=DisplayVisualPolicy.DesktopFallbackTone.values();
        int[][] expected={
            {0xff142d24,0xff050b09,0xff0a1612},
            {0xff0e211a,0xff030806,0xff07100d},
            {0xff324b40,0xff0c1210,0xff192520},
            {0xff88b78b,0xff222d22,0xff445b45},
            {0xff586f60,0xff161b18,0xff2c3730},
            {0xff1e3329,0xff070c0a,0xff0f1914},
            {0xffe4f4df,0xff393d37,0xff727a6f},
            {0xfff9ffe9,0xff3e3f3a,0xff7c7f74},
            {0xffd0ebd2,0xff343a34,0xff687569},
            {0xffc0d0c4,0xff303431,0xff606862},
            {0xff92a69a,0xff242926,0xff49534d},
            {0xffe8f3e6,0xff3a3c39,0xff747973}
        };
        equal(expected.length,colors.length);
        for(int i=0;i<colors.length;i++){
            var tone=colors[i];
            equal(expected[i][0],tone.at(100));
            equal(expected[i][0],tone.at(101));
            equal(expected[i][1],tone.at(25));
            equal(expected[i][2],tone.at(50));
            equal(0xff000000,tone.at(0));
            equal(0xff000000,tone.at(-1));
        }
    }
    public static void main(String[] args){run();System.out.println(checked+" exact fallback color assertions passed");}
}
