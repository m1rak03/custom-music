package ru.custommusic;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Compatibility storage for old block entities. Historical pairing values are opaque,
 * never consumed as credentials, sent to a client or used to discover an audio source. */
public final class WirelessEntity extends BlockEntity {
    private static final List<String> LEGACY_KEYS=List.of("Network","Owner","Bound","HeadphonesId","HeadphonesIds","HeadphonesSource","Name","Range","PairingUntil");
    private final CompoundTag legacy=new CompoundTag();
    public WirelessEntity(BlockPos p,BlockState s){super(CustomMusic.WIRELESS_ENTITY.get(),p,s);}
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.saveAdditional(t,lookup);
        for(String key:LEGACY_KEYS)if(legacy.contains(key))t.put(key,legacy.get(key).copy());
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.loadAdditional(t,lookup);
        for(String key:LEGACY_KEYS){
            legacy.remove(key);
            if(t.contains(key))legacy.put(key,t.get(key).copy());
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){return new CompoundTag();}
    @Override public void onLoad(){
        super.onLoad();
        if(level instanceof ServerLevel server&&getBlockState().getBlock() instanceof WirelessBlock block)server.scheduleTick(worldPosition,block,1);
    }
}
