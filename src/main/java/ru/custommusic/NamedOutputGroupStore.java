package ru.custommusic;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import ru.custommusic.NamedOutputGroups.*;

/** Server-player owned groups. Never goes into block tracking tags or a dropped item. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class NamedOutputGroupStore {
    public static final String KEY="custommusic:named_output_groups";
    private NamedOutputGroupStore(){}
    public static Ledger read(ServerPlayer player){
        var data=player.getPersistentData();
        if(!data.contains(KEY))return Ledger.empty();
        return data.get(KEY) instanceof CompoundTag tag?decode(tag):null;
    }
    static void write(ServerPlayer player,Ledger ledger){
        player.getPersistentData().put(KEY,encode(ledger));
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone e){
        if(e.getEntity() instanceof ServerPlayer to&&e.getOriginal() instanceof ServerPlayer from){
            var old=from.getPersistentData();var current=to.getPersistentData();
            if(!current.contains(KEY)&&old.contains(KEY))current.put(KEY,old.get(KEY).copy());
        }
    }
    public static Ledger decode(CompoundTag root){
        try{
            if(!root.contains("schema",Tag.TAG_INT)||root.getInt("schema")!=NamedOutputGroups.SCHEMA||!root.contains("revision",Tag.TAG_LONG))return null;
            var groups=new ArrayList<Group>();var rows=list(root,"groups",NamedOutputGroups.MAX_GROUPS);
            for(int i=0;i<rows.size();i++){
                var row=rows.getCompound(i);
                if(!row.hasUUID("id")||!row.contains("name",Tag.TAG_STRING))return null;
                var members=new ArrayList<Member>();var entries=list(row,"members",NamedOutputGroups.MAX_MEMBERS);
                for(int j=0;j<entries.size();j++){
                    var item=entries.getCompound(j);
                    if(!item.hasUUID("id")||!item.contains("dimension",Tag.TAG_STRING)||!item.contains("pos",Tag.TAG_LONG)||!item.contains("kind",Tag.TAG_STRING))return null;
                    members.add(new Member(item.getString("dimension"),item.getLong("pos"),item.getUUID("id"),Kind.valueOf(item.getString("kind"))));
                }
                groups.add(new Group(row.getUUID("id"),row.getString("name"),members));
            }
            return new Ledger(root.getLong("revision"),groups);
        }catch(IllegalArgumentException|NullPointerException invalid){return null;}
    }
    private static ListTag list(CompoundTag root,String key,int limit){
        if(!(root.get(key) instanceof ListTag list)||list.size()>limit||!list.isEmpty()&&list.getElementType()!=Tag.TAG_COMPOUND)
            throw new IllegalArgumentException("Invalid group list");
        return list;
    }
    public static CompoundTag encode(Ledger ledger){
        var tag=new CompoundTag();tag.putInt("schema",NamedOutputGroups.SCHEMA);tag.putLong("revision",ledger.revision());
        var rows=new ListTag();
        for(var g:ledger.groups()){
            var row=new CompoundTag();row.putUUID("id",g.id());row.putString("name",g.name());
            var entries=new ListTag();
            for(var m:g.members()){
                var item=new CompoundTag();item.putUUID("id",m.id());item.putString("dimension",m.dimension());
                item.putLong("pos",m.pos());item.putString("kind",m.kind().name());entries.add(item);
            }
            row.put("members",entries);rows.add(row);
        }
        tag.put("groups",rows);return tag;
    }
}
