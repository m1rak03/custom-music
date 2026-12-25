package ru.custommusic;
import net.neoforged.neoforge.common.ModConfigSpec;
import ru.custommusic.TechnologyProgression.Mode;

/** Server choice used only when this save first initializes its progression mode. */
public final class ProgressionConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.EnumValue<Mode> ENGINEERING_PROGRESSION;
    static {
        var builder=new ModConfigSpec.Builder();
        ENGINEERING_PROGRESSION=builder.comment("LEGACY keeps existing engineering recipes available. GATED is an explicit choice before this world first initializes progression; the selected mode is thereafter saved with the world. Existing placed devices are never gated.")
                .defineEnum("engineeringProgression",Mode.LEGACY);
        SPEC=builder.build();
    }
    private ProgressionConfig(){}
    public static Mode configured(){return SPEC.isLoaded()?ENGINEERING_PROGRESSION.get():Mode.LEGACY;}
}
