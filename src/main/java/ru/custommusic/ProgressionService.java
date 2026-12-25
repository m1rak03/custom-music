package ru.custommusic;

import java.io.IOException;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import ru.custommusic.TechnologyProgression.*;

/** Authoritative, per-player facts stored in the player's data of the current world.
 * No global history map, client-supplied evidence, world scan, or media access. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class ProgressionService {
    public static final String LEDGER_KEY="custommusic:engineering_progression";
    private static final String TABLE="custommusic:engineering_table";
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static final TechnologyProgression GRAPH=loadGraph();
    private ProgressionService(){}
    private static TechnologyProgression loadGraph(){
        try{return TechnologyProgression.bundled();}
        catch(IOException|RuntimeException invalid){LOG.error("Engineering progression manifest unavailable; compatibility crafting retained",invalid);return null;}
    }
    public static TechnologyProgression graph(){return GRAPH;}
    @SubscribeEvent public static void started(ServerStartedEvent event){
        var mode=ProgressionWorldMode.current(event.getServer()).mode();
        if(mode==null)LOG.warn("Engineering progression world mode unavailable; saved data retained and compatibility crafting enabled");
        else LOG.info("Engineering progression world mode: {}",mode);
    }
    @SubscribeEvent public static void clonePlayer(PlayerEvent.Clone event){
        if(!(event.getEntity() instanceof ServerPlayer to)||!(event.getOriginal() instanceof ServerPlayer from))return;
        if(!to.getPersistentData().contains(LEDGER_KEY)&&from.getPersistentData().contains(LEDGER_KEY)){
            // End return may already have the persisted data. Never overwrite it.
            to.getPersistentData().put(LEDGER_KEY,from.getPersistentData().get(LEDGER_KEY).copy());
        }
    }
    public static Actor actor(ServerPlayer player){
        // NeoForge supports fake actors outside its concrete FakePlayer class.
        if(player.isFakePlayer())return Actor.AUTOMATION;
        if(!player.isAlive()||player.isSpectator())return Actor.SPECTATOR;
        return player.isCreative()?Actor.CREATIVE:Actor.SURVIVAL;
    }
    public static String itemId(ItemStack stack){return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();}

    /** Missing data is a fresh empty ledger; malformed data is unavailable, not reset. */
    public static Ledger ledger(ServerPlayer player){
        var data=player.getPersistentData();
        if(!data.contains(LEDGER_KEY))return Ledger.empty();
        if(!(data.get(LEDGER_KEY) instanceof CompoundTag tag))return null;
        return decodeLedger(tag);
    }
    /** Public codec policy for native persistence regressions, independent of player load. */
    public static Ledger decodeLedger(CompoundTag tag){
        try{
            if(!tag.contains("schema",Tag.TAG_INT)||tag.getInt("schema")!=TechnologyProgression.SCHEMA)return null;
            var rawFacts=list(tag,"facts",Tag.TAG_COMPOUND,TechnologyProgression.MAX_FACTS);
            var completed=strings(list(tag,"completed",Tag.TAG_STRING,TechnologyProgression.MAX_COMPLETED));
            var unlocked=strings(list(tag,"unlocked",Tag.TAG_STRING,TechnologyProgression.MAX_UNLOCKED));
            Set<Fact> facts=new HashSet<>();
            for(int i=0;i<rawFacts.size();i++){
                var row=rawFacts.getCompound(i);
                if(!row.contains("kind",Tag.TAG_STRING)||!row.contains("subject",Tag.TAG_STRING)
                        ||!facts.add(new Fact(FactKind.valueOf(row.getString("kind")),row.getString("subject"))))return null;
            }
            return new Ledger(tag.getInt("schema"),facts,completed,unlocked);
        }catch(IllegalArgumentException|NullPointerException invalid){return null;}
    }
    private static ListTag list(CompoundTag tag,String key,int type,int cap){
        if(!(tag.get(key) instanceof ListTag list)||list.size()>cap||!list.isEmpty()&&list.getElementType()!=type)throw new IllegalArgumentException("Invalid progression list");
        return list;
    }
    private static Set<String> strings(ListTag list){
        var values=new HashSet<String>();
        for(int i=0;i<list.size();i++)if(!values.add(list.getString(i)))throw new IllegalArgumentException("Duplicate progression ID");
        return values;
    }
    private static ListTag encodeStrings(Set<String> values){
        var list=new ListTag();values.stream().sorted().forEach(value->list.add(StringTag.valueOf(value)));return list;
    }
    public static CompoundTag encodeLedger(Ledger ledger,CompoundTag existing){
        var tag=existing==null?new CompoundTag():existing.copy();tag.putInt("schema",ledger.schema());
        var facts=new ListTag();
        ledger.facts().stream().sorted(Comparator.comparing((Fact f)->f.kind().name()).thenComparing(Fact::subjectId)).forEach(fact->{
            var row=new CompoundTag();row.putString("kind",fact.kind().name());row.putString("subject",fact.subjectId());facts.add(row);
        });
        tag.put("facts",facts);tag.put("completed",encodeStrings(ledger.completed()));tag.put("unlocked",encodeStrings(ledger.unlocked()));return tag;
    }
    private static void observe(ServerPlayer player,Collection<Fact> facts){
        if(GRAPH==null||actor(player)!=Actor.SURVIVAL)return;
        var before=ledger(player);if(before==null)return;
        try{
            var after=GRAPH.evaluate(GRAPH.observeAll(before,Actor.SURVIVAL,facts)).next();
            if(!after.equals(before)){
                var data=player.getPersistentData();
                data.put(LEDGER_KEY,encodeLedger(after,data.contains(LEDGER_KEY,Tag.TAG_COMPOUND)?data.getCompound(LEDGER_KEY):null));
            }
        }catch(RuntimeException invalid){
            // Preserve prior data; a successful actual assembly must never be
            // rolled back/lost because a research history cannot be extended.
            LOG.warn("Engineering research observation unavailable; prior player data retained");
        }
    }
    private static void addFact(List<Fact> facts,FactKind kind,String id){
        // Other mods may legally register longer IDs; do not make those
        // items prevent an otherwise ordinary engineering operation.
        try{var fact=new Fact(kind,id);if(GRAPH!=null&&GRAPH.tracks(fact)&&facts.size()<TechnologyProgression.MAX_OBSERVATIONS)facts.add(fact);}
        catch(IllegalArgumentException ignored){}
    }
    private static void discover(List<Fact> facts,ItemStack stack){
        if(!stack.isEmpty())addFact(facts,FactKind.ITEM_DISCOVERED,itemId(stack));
    }
    public static void observeInventory(ServerPlayer player){
        if(actor(player)!=Actor.SURVIVAL)return;
        var facts=new ArrayList<Fact>();var inventory=player.getInventory();
        for(int i=0;i<Math.min(41,inventory.getContainerSize());i++)discover(facts,inventory.getItem(i));
        observe(player,facts);
    }
    /** Only an actual current valid engineering menu proves the workshop visit. */
    public static void observeTable(ServerPlayer player,EngineeringMenu menu){
        if(actor(player)!=Actor.SURVIVAL||player.containerMenu!=menu||!menu.stillValid(player))return;
        var facts=new ArrayList<Fact>();facts.add(new Fact(FactKind.TABLE_USED,TABLE));
        var inventory=player.getInventory();
        for(int i=0;i<Math.min(41,inventory.getContainerSize());i++)discover(facts,inventory.getItem(i));
        for(int i=0;i<6;i++)discover(facts,menu.parts.getItem(i));
        observe(player,facts);
    }
    /** Called only by successful actual server engineering output grant/drop. */
    static void crafted(ServerPlayer player,String actualResult,Collection<String> consumed){
        if(actor(player)!=Actor.SURVIVAL)return;
        var facts=new ArrayList<Fact>();addFact(facts,FactKind.ITEM_CRAFTED,actualResult);
        for(String id:consumed)addFact(facts,FactKind.ITEM_DISCOVERED,id);
        observe(player,facts);
    }
    /** Server-confirmed real assembly; merely possessing either component is insufficient evidence. */
    static void assembledStation(ServerPlayer p,ComputerEntity tower,ComputerMonitorEntity monitor){
        if(actor(p)!=Actor.SURVIVAL||!StationLinks.reach(p,tower)||!StationLinks.reach(p,monitor)||!StationLinks.reciprocal(tower,monitor))return;
        observe(p,List.of(new Fact(FactKind.STATION_ASSEMBLED,"custommusic:computer_tower")));
    }
    public static GateDecision gate(ServerPlayer player,String actualResult){
        try{
            var mode=ProgressionWorldMode.current(player.server).mode();
            if(GRAPH==null||mode==null)return new GateDecision(GateStatus.PROGRESS_UNAVAILABLE,List.of());
            var current=ledger(player);var actor=actor(player);
            if(actor==Actor.SURVIVAL&&current!=null)current=GRAPH.evaluate(current).next();
            return GRAPH.gate(actualResult,mode,actor,current);
        }catch(IllegalArgumentException invalid){
            return new GateDecision(GateStatus.PROGRESS_UNAVAILABLE,List.of());
        }
    }
}
