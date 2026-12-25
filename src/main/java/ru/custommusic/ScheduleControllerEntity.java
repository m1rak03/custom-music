package ru.custommusic;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Former schedule controller: old block entity IDs and fields are compatibility data only.
 * No player lookup, target resolution, timed action, packet or menu consumes retained data. */
public final class ScheduleControllerEntity extends BlockEntity {
    private static final List<String> LEGACY_KEYS=List.of("Owner","Link","DayTick","Armed","LastAttempt","CapMode","Cap","Result");
    private final CompoundTag legacy=new CompoundTag();
    public ScheduleControllerEntity(BlockPos pos,BlockState state){super(CustomMusic.SCHEDULE_ENTITY.get(),pos,state);}
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.saveAdditional(t,lookup);
        for(String key:LEGACY_KEYS)if(legacy.contains(key))t.put(key,legacy.get(key).copy());
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.loadAdditional(t,lookup);
        for(String key:LEGACY_KEYS){legacy.remove(key);if(t.contains(key))legacy.put(key,t.get(key).copy());}
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return new CompoundTag();}
    @Override public void removeComponentsFromTag(CompoundTag t){
        super.removeComponentsFromTag(t);for(String key:LEGACY_KEYS)t.remove(key);
    }
    @Override public void onLoad(){
        super.onLoad();
        if(level instanceof ServerLevel server&&getBlockState().getBlock() instanceof ScheduleControllerBlock block&&getBlockState().getValue(ScheduleControllerBlock.ARMED))
            server.scheduleTick(worldPosition,block,1);
    }
}
