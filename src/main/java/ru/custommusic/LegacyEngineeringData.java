package ru.custommusic;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Preserve old opaque world-player data across respawn or End return for downgrade compatibility.
 * Never decode it, create a new entry, grant permission, send a payload or update any research. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class LegacyEngineeringData {
    static final String KEY="custommusic:engineering_progression";
    private LegacyEngineeringData(){}
    static void copyExisting(CompoundTag source,CompoundTag target){
        if(!target.contains(KEY)&&source.contains(KEY))target.put(KEY,source.get(KEY).copy());
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone event){
        if(event.getOriginal() instanceof ServerPlayer from&&event.getEntity() instanceof ServerPlayer to)
            copyExisting(from.getPersistentData(),to.getPersistentData());
    }
}
