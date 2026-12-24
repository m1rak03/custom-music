package ru.custommusic;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import ru.custommusic.NetworkTemplates.*;
import ru.custommusic.NamedOutputGroups.Kind;
import ru.custommusic.NamedOutputGroups.Member;

/** Server-player private persistent NBT; never a generated block tracking tag or dropped item. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class NetworkTemplateStore {
    public static final String KEY="custommusic:network_templates";
    private NetworkTemplateStore(){}
    public static Ledger read(ServerPlayer player){
        var data=player.getPersistentData();
        if(!data.contains(KEY))return Ledger.empty();
        return data.get(KEY) instanceof CompoundTag t?decode(t):null;
    }
    static void write(ServerPlayer player,Ledger ledger){player.getPersistentData().put(KEY,encode(ledger));}
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone e){
        if(e.getOriginal() instanceof ServerPlayer from&&e.getEntity() instanceof ServerPlayer to){
            var old=from.getPersistentData();var current=to.getPersistentData();
            if(!current.contains(KEY)&&old.contains(KEY))current.put(KEY,old.get(KEY).copy());
        }
    }
    private static void keys(CompoundTag tag,String...keys){
        if(!tag.getAllKeys().equals(Set.of(keys)))throw new IllegalArgumentException("Unexpected template data");
    }
    private static ListTag list(CompoundTag tag,String key,int max){
        if(!(tag.get(key) instanceof ListTag rows)||rows.size()>max||!rows.isEmpty()&&rows.getElementType()!=Tag.TAG_COMPOUND)
            throw new IllegalArgumentException("Invalid template list");
        return rows;
    }
    private static CompoundTag template(Template t){
        var tag=new CompoundTag();tag.putUUID("id",t.id());tag.putString("name",t.name());
        tag.putString("dimension",t.anchor().dimension());tag.putLong("origin",t.anchor().pos());tag.putUUID("anchor",t.anchor().id());
        var entries=new ListTag();
        for(var e:t.entries()){
            var row=new CompoundTag();row.putLong("pos",e.identity().pos());row.putUUID("id",e.identity().id());
            row.putString("kind",e.identity().kind().name());row.putIntArray("values",e.values().values());entries.add(row);
        }
        tag.put("entries",entries);return tag;
    }
    private static Template template(CompoundTag t){
        keys(t,"id","name","dimension","origin","anchor","entries");
        if(!t.hasUUID("id")||!t.hasUUID("anchor")||!t.contains("name",Tag.TAG_STRING)
                ||!t.contains("dimension",Tag.TAG_STRING)||!t.contains("origin",Tag.TAG_LONG))throw new IllegalArgumentException("Invalid template");
        var anchor=new Anchor(t.getString("dimension"),t.getLong("origin"),t.getUUID("anchor"));
        var entries=new ArrayList<Entry>();var rows=list(t,"entries",NetworkTemplates.MAX_MEMBERS);
        for(int i=0;i<rows.size();i++){
            var row=rows.getCompound(i);keys(row,"pos","id","kind","values");
            if(!row.hasUUID("id")||!row.contains("pos",Tag.TAG_LONG)||!row.contains("kind",Tag.TAG_STRING)
                    ||!row.contains("values",Tag.TAG_INT_ARRAY))throw new IllegalArgumentException("Invalid member");
            Kind kind=Kind.valueOf(row.getString("kind"));int[] values=row.getIntArray("values");
            if(values.length>6)throw new IllegalArgumentException("Oversized settings");
            entries.add(new Entry(new Member(anchor.dimension(),row.getLong("pos"),row.getUUID("id"),kind),
                new Values(kind,Arrays.stream(values).boxed().toList())));
        }
        return new Template(t.getUUID("id"),anchor,t.getString("name"),entries);
    }
    public static CompoundTag encode(Ledger ledger){
        var root=new CompoundTag();root.putInt("schema",NetworkTemplates.SCHEMA);root.putLong("revision",ledger.revision());
        var rows=new ListTag();for(var t:ledger.templates())rows.add(template(t));root.put("templates",rows);
        if(ledger.previous()!=null)root.put("previous",template(ledger.previous()));return root;
    }
    public static Ledger decode(CompoundTag root){
        try{
            if(root.contains("previous"))keys(root,"schema","revision","templates","previous");else keys(root,"schema","revision","templates");
            if(!root.contains("schema",Tag.TAG_INT)||root.getInt("schema")!=NetworkTemplates.SCHEMA||!root.contains("revision",Tag.TAG_LONG))return null;
            var rows=list(root,"templates",NetworkTemplates.MAX_TEMPLATES);var templates=new ArrayList<Template>();
            for(int i=0;i<rows.size();i++)templates.add(template(rows.getCompound(i)));
            Template previous=null;
            if(root.contains("previous")){if(!root.contains("previous",Tag.TAG_COMPOUND))return null;previous=template(root.getCompound("previous"));}
            return new Ledger(root.getLong("revision"),templates,previous);
        }catch(RuntimeException invalid){return null;}
    }
}
