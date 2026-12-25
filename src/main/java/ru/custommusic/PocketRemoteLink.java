package ru.custommusic;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/** One explicit, local-world binding. UUIDs are identities, not authorization credentials. */
public record PocketRemoteLink(UUID holder, ResourceLocation dimension, BlockPos pos, UUID device, Kind kind) {
    public enum Kind { SPEAKER, RADIO, PLAYER, COMPUTER }

    public PocketRemoteLink {
        Objects.requireNonNull(holder);Objects.requireNonNull(dimension);Objects.requireNonNull(device);Objects.requireNonNull(kind);
        pos=Objects.requireNonNull(pos).immutable();
        if(dimension.toString().length()>256)throw new IllegalArgumentException("Dimension identifier exceeds limit");
    }

    public CompoundTag save(){
        var tag=new CompoundTag();
        tag.putUUID("Holder",holder);tag.putString("Dimension",dimension.toString());tag.putLong("Pos",pos.asLong());
        tag.putUUID("Device",device);tag.putString("Kind",kind.name());return tag;
    }

    public static PocketRemoteLink read(CompoundTag tag){
        if(tag==null||!tag.hasUUID("Holder")||!tag.hasUUID("Device")||!tag.contains("Dimension",Tag.TAG_STRING)
            ||!tag.contains("Pos",Tag.TAG_LONG)||!tag.contains("Kind",Tag.TAG_STRING))return null;
        try{
            String id=tag.getString("Dimension"),type=tag.getString("Kind");
            if(id.length()>256||type.length()>24)return null;
            var dimension=ResourceLocation.tryParse(id);
            if(dimension==null||!dimension.toString().equals(id))return null;
            return new PocketRemoteLink(tag.getUUID("Holder"),dimension,BlockPos.of(tag.getLong("Pos")),
                tag.getUUID("Device"),Kind.valueOf(type));
        }catch(IllegalArgumentException ex){return null;}
    }
}
