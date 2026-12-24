package ru.custommusic;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Client presentation preference only. Never synchronized with a server/world. */
public final class ClientUiConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.IntValue SCALE;
    static {
        var b=new ModConfigSpec.Builder();
        b.push("accessibility");
        SCALE=b.comment("Requested native CustomMusic menu scale (%) relative to Minecraft GUI scale; "
            +"windows that do not fit are scaled down to keep their controls visible.")
            .defineInRange("menuScale",100,100,200);
        b.pop();SPEC=b.build();
    }
    private ClientUiConfig(){}
    public static int scale(){return SPEC.isLoaded()?SCALE.get():SCALE.getDefault();}
    public static boolean apply(int value){
        if(!SPEC.isLoaded()||value<100||value>200||value%25!=0)return false;
        int previous=SCALE.get();
        try {SCALE.set(value);SPEC.save();return true;}
        catch(RuntimeException ex){try{SCALE.set(previous);}catch(RuntimeException ignored){}return false;}
    }
}
