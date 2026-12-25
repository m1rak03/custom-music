package ru.custommusic;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import ru.custommusic.TechnologyProgression.Mode;

/** One explicit immutable mode per world save, not per dimension or game session. */
public final class ProgressionWorldMode extends SavedData {
    public static final String DATA_NAME="custommusic_progression_mode";
    private final Mode mode;
    private final CompoundTag original;
    private ProgressionWorldMode(Mode mode,CompoundTag original){this.mode=mode;this.original=original;}
    public Mode mode(){return mode;} // null: unrecognized/unreadable file; compatibility fallback
    public static ProgressionWorldMode create(Mode mode){
        var state=new ProgressionWorldMode(java.util.Objects.requireNonNull(mode),null);state.setDirty();return state;
    }
    public static ProgressionWorldMode load(CompoundTag tag,HolderLookup.Provider lookup){
        if(tag.contains("schema",Tag.TAG_INT)&&tag.getInt("schema")==1&&tag.contains("mode",Tag.TAG_STRING)){
            try{return new ProgressionWorldMode(Mode.valueOf(tag.getString("mode")),tag.copy());}
            catch(IllegalArgumentException ignored){}
        }
        // Never setDirty on an unknown format or infer a new world from it.
        return new ProgressionWorldMode(null,tag.copy());
    }
    public static ProgressionWorldMode current(MinecraftServer server){
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(()->{
            // A read failure may cause vanilla to invoke the constructor even
            // when its file exists. Do not silently replace such a saved mode.
            var path=server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(DATA_NAME+".dat");
            return Files.notExists(path,LinkOption.NOFOLLOW_LINKS)?create(ProgressionConfig.configured()):new ProgressionWorldMode(null,null);
        },ProgressionWorldMode::load),DATA_NAME);
    }
    @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
        if(mode==null)return original==null?tag:original.copy();
        var result=original==null?tag:original.copy();result.putInt("schema",1);result.putString("mode",mode.name());return result;
    }
}
