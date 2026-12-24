package ru.custommusic;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Durable server-side proof of the exact source selected on a loaded, authorized wired component.
 * A coordinate or a cached route alone is never a binding. A legacy connected row may prove
 * ID+position once; it must still pass current permission and identity validation. */
public record MediaRouteBinding(UUID id,BlockPos pos,String dimension,UUID sourceOwner,boolean ownerKnown,UUID author,boolean explicit) {
    public static final MediaRouteBinding INVALID=new MediaRouteBinding(null,null,"",null,false,null,true);
    public boolean valid(){return id!=null&&pos!=null&&!dimension.isEmpty();}
    public static UUID owner(MultimediaEndpoint source){
        return source instanceof ComputerEntity c?c.owner:source instanceof DisplayEntity d?d.owner:source instanceof WebDisplayEntity w?w.owner:null;
    }
    public static boolean permits(MultimediaEndpoint source,UUID user){
        return source instanceof ComputerEntity c?c.access.permits(user,c.owner,DeviceAccess.Right.VIEW):
            source instanceof DisplayEntity d?d.access.permits(user,d.owner,DeviceAccess.Right.VIEW):
            source instanceof WebDisplayEntity w&&w.access.permits(user,w.owner,DeviceAccess.Right.VIEW);
    }
    public static MediaRouteBinding of(ServerLevel level,MultimediaEndpoint e,UUID author,boolean explicit){
        return new MediaRouteBinding(e.deviceId(),e.devicePosition().immutable(),level.dimension().location().toString(),owner(e),true,author,explicit);
    }
    public static MediaRouteBinding legacy(ServerLevel level,UUID id,BlockPos pos,UUID author,boolean explicit){
        return id!=null&&pos!=null?new MediaRouteBinding(id,pos.immutable(),level.dimension().location().toString(),null,false,author,explicit):INVALID;
    }
    public boolean matches(ServerLevel l,MultimediaEndpoint e,UUID user){
        return valid()&&e instanceof BlockEntity block&&!block.isRemoved()&&block.getLevel()==l&&l.hasChunkAt(pos)
            &&l.getBlockEntity(pos)==block&&id.equals(e.deviceId())&&pos.equals(e.devicePosition())&&dimension.equals(l.dimension().location().toString())
            &&(!ownerKnown||Objects.equals(sourceOwner,owner(e)))&&Objects.equals(author,user)&&permits(e,user);
    }
    public void save(CompoundTag parent,String key){
        var t=new CompoundTag();
        if(valid()){
            t.putUUID("Device",id);t.putLong("Pos",pos.asLong());t.putString("Dimension",dimension);t.putBoolean("OwnerKnown",ownerKnown);
            if(sourceOwner!=null)t.putUUID("SourceOwner",sourceOwner);if(author!=null)t.putUUID("Author",author);t.putBoolean("Explicit",explicit);
        }else t.putBoolean("Invalid",true);
        parent.put(key,t);
    }
    public static MediaRouteBinding read(CompoundTag parent,String key){
        if(!parent.contains(key))return null;
        if(!parent.contains(key,Tag.TAG_COMPOUND))return INVALID;
        var t=parent.getCompound(key);var dim=t.getString("Dimension");
        if(!t.hasUUID("Device")||!t.contains("Pos",Tag.TAG_LONG)||dim.length()>128||ResourceLocation.tryParse(dim)==null
            ||!t.contains("OwnerKnown",Tag.TAG_BYTE)||!t.contains("Explicit",Tag.TAG_BYTE)
            ||t.contains("SourceOwner")&&!t.hasUUID("SourceOwner")||t.contains("Author")&&!t.hasUUID("Author"))return INVALID;
        return new MediaRouteBinding(t.getUUID("Device"),BlockPos.of(t.getLong("Pos")),dim,t.hasUUID("SourceOwner")?t.getUUID("SourceOwner"):null,
            t.getBoolean("OwnerKnown"),t.hasUUID("Author")?t.getUUID("Author"):null,t.getBoolean("Explicit"));
    }
}
