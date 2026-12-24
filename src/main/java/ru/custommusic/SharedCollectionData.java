package ru.custommusic;
import java.nio.file.*;
import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import ru.custommusic.SharedCollectionLedger.*;
import ru.custommusic.UnifiedMediaSearch.*;

/** Versioned bounded NBT ledger in the world save. Unknown/corrupt files cannot be overwritten. */
public final class SharedCollectionData extends SavedData{
    private static final String NAME="custommusic_shared_media_collections";
    private final SharedCollectionLedger ledger;private final boolean blocked;
    private final CompoundTag original;
    private SharedCollectionData(SharedCollectionLedger l,boolean blocked,CompoundTag original){ledger=l;this.blocked=blocked;this.original=original;}
    public static SharedCollectionData fresh(){return new SharedCollectionData(new SharedCollectionLedger(),false,null);}
    public SharedCollectionLedger ledger(){return ledger;}
    public boolean writable(){return !blocked;}
    public static SharedCollectionData current(MinecraftServer server){
        return server.overworld().getDataStorage().computeIfAbsent(new SavedData.Factory<>(()->{
            var path=server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(NAME+".dat");
            return Files.notExists(path,LinkOption.NOFOLLOW_LINKS)?fresh():new SharedCollectionData(new SharedCollectionLedger(),true,null);
        },SharedCollectionData::load),NAME);
    }
    private static ListTag list(CompoundTag n,String key,int cap){
        if(!n.contains(key,Tag.TAG_LIST))throw new IllegalArgumentException("Missing list");
        var l=n.getList(key,Tag.TAG_COMPOUND);
        if(l.size()>cap||!n.get(key).equals(l))throw new IllegalArgumentException("Invalid list");
        return l;
    }
    public static SharedCollectionData load(CompoundTag n,HolderLookup.Provider lookup){
        try{
            if(!n.contains("schema",Tag.TAG_INT)||n.getInt("schema")!=1)throw new IllegalArgumentException("Unknown schema");
            var groups=new ArrayList<Group>();
            for(var raw:list(n,"groups",SharedCollectionLedger.MAX_GROUPS)){
                var g=(CompoundTag)raw;var refs=new ArrayList<Ref>();var grants=new ArrayList<Grant>();
                for(var r:list(g,"refs",SharedCollectionLedger.MAX_MEMBERS)){
                    var v=(CompoundTag)r;refs.add(new Ref(v.getUUID("id"),Kind.valueOf(v.getString("kind"))));}
                for(var r:list(g,"grants",SharedCollectionLedger.MAX_GRANTS)){
                    var v=(CompoundTag)r;grants.add(new Grant(v.getUUID("player"),v.getString("name"),Role.valueOf(v.getString("role"))));}
                groups.add(new Group(g.getUUID("id"),g.getUUID("owner"),g.getString("name"),g.getLong("revision"),refs,grants));
            }
            return new SharedCollectionData(SharedCollectionLedger.restore(groups),false,null);
        }catch(RuntimeException invalid){return new SharedCollectionData(new SharedCollectionLedger(),true,n.copy());}
    }
    @Override public CompoundTag save(CompoundTag n,HolderLookup.Provider lookup){
        if(blocked)return original==null?n:original.copy();
        n.putInt("schema",1);var groups=new ListTag();
        for(var g:ledger.stored()){
            var row=new CompoundTag();row.putUUID("id",g.id());row.putUUID("owner",g.owner());row.putString("name",g.name());row.putLong("revision",g.revision());
            var refs=new ListTag();for(var r:g.refs()){var v=new CompoundTag();v.putUUID("id",r.id());v.putString("kind",r.kind().name());refs.add(v);}row.put("refs",refs);
            var grants=new ListTag();for(var r:g.grants()){var v=new CompoundTag();v.putUUID("player",r.player());v.putString("name",r.name());v.putString("role",r.role().name());grants.add(v);}row.put("grants",grants);groups.add(row);
        }n.put("groups",groups);return n;
    }
}
