package ru.custommusic;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.custommusic.TechnologyProgression.GateStatus;

/** Self-only view of authoritative engineering research. No packet grants evidence or unlocks. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class ProgressionNetwork {
    private ProgressionNetwork(){}
    public static final long MIN_REQUEST_MS=1000;
    public static final int MAX_STAGES=TechnologyProgression.MAX_MILESTONES,MAX_GATES=TechnologyProgression.MAX_GATES;
    public enum Mode {LEGACY,GATED,UNAVAILABLE}
    public record Request(int menuId,long nonce) implements CustomPacketPayload {
        public Request {if(menuId< -1)throw new IllegalArgumentException("Invalid progression menu");}
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"progression_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.menuId);b.writeLong(p.nonce);},b->new Request(b.readVarInt(),b.readLong()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Stage(String id,int tier,boolean completed,boolean evidenceReady,List<String> missingPrerequisites){
        public Stage {
            checkId(id);missingPrerequisites=ids(missingPrerequisites);
            if(tier<0||tier>4||completed&&!missingPrerequisites.isEmpty())throw new IllegalArgumentException("Invalid progression stage");
        }
    }
    public record Gate(String resultId,GateStatus status,List<String> missingMilestones){
        public Gate {
            checkId(resultId);Objects.requireNonNull(status);missingMilestones=ids(missingMilestones);
            if(status!=GateStatus.LOCKED&&!missingMilestones.isEmpty())throw new IllegalArgumentException("Invalid progression gate");
        }
    }
    public record Snapshot(int menuId,long nonce,Mode mode,boolean progressAvailable,boolean creative,List<Stage> stages,List<Gate> gates) implements CustomPacketPayload {
        public Snapshot {
            Objects.requireNonNull(mode);
            if(menuId< -1||stages==null||stages.size()>MAX_STAGES||gates==null||gates.size()>MAX_GATES)throw new IllegalArgumentException("Invalid progression bounds");
            stages=List.copyOf(stages);gates=List.copyOf(gates);
            if(!progressAvailable&&(!stages.isEmpty()||!gates.isEmpty())||progressAvailable&&mode==Mode.UNAVAILABLE)throw new IllegalArgumentException("Invalid progression availability");
            var stageIds=new HashSet<String>();for(var stage:stages)if(!stageIds.add(stage.id))throw new IllegalArgumentException("Duplicate progression stage");
            var gateIds=new HashSet<String>();for(var gate:gates)if(!gateIds.add(gate.resultId))throw new IllegalArgumentException("Duplicate progression gate");
            for(var stage:stages)if(!stageIds.containsAll(stage.missingPrerequisites))throw new IllegalArgumentException("Unknown progression prerequisite");
            for(var gate:gates)if(!stageIds.containsAll(gate.missingMilestones))throw new IllegalArgumentException("Unknown progression gate prerequisite");
        }
        public Gate gate(String resultId){for(var gate:gates)if(gate.resultId.equals(resultId))return gate;return null;}
        public static final Type<Snapshot> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"progression_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of((b,p)->{
            b.writeVarInt(p.menuId);b.writeLong(p.nonce);b.writeByte(p.mode.ordinal());b.writeBoolean(p.progressAvailable);b.writeBoolean(p.creative);
            b.writeVarInt(p.stages.size());for(var s:p.stages){writeId(b,s.id);b.writeByte(s.tier);b.writeBoolean(s.completed);b.writeBoolean(s.evidenceReady);writeIds(b,s.missingPrerequisites);}
            b.writeVarInt(p.gates.size());for(var g:p.gates){writeId(b,g.resultId);b.writeByte(g.status.ordinal());writeIds(b,g.missingMilestones);}
        },b->{
            int menu=b.readVarInt();long nonce=b.readLong();Mode mode=readEnum(Mode.values(),b.readUnsignedByte());boolean available=b.readBoolean(),creative=b.readBoolean();
            int n=readCount(b,MAX_STAGES);var stages=new ArrayList<Stage>(n);
            for(int i=0;i<n;i++)stages.add(new Stage(readId(b),b.readUnsignedByte(),b.readBoolean(),b.readBoolean(),readIds(b)));
            n=readCount(b,MAX_GATES);var gates=new ArrayList<Gate>(n);
            for(int i=0;i<n;i++)gates.add(new Gate(readId(b),readEnum(GateStatus.values(),b.readUnsignedByte()),readIds(b)));
            return new Snapshot(menu,nonce,mode,available,creative,stages,gates);
        });
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    private static void checkId(String id){new TechnologyProgression.Fact(TechnologyProgression.FactKind.ITEM_DISCOVERED,id);}
    private static List<String> ids(List<String> list){
        if(list==null||list.size()>TechnologyProgression.MAX_PREREQUISITES)throw new IllegalArgumentException("Invalid progression prerequisites");
        var unique=new HashSet<String>();for(String id:list){checkId(id);if(!unique.add(id))throw new IllegalArgumentException("Duplicate progression prerequisite");}return List.copyOf(list);
    }
    private static void writeId(RegistryFriendlyByteBuf b,String id){b.writeUtf(id,TechnologyProgression.MAX_ID_LENGTH);}
    private static String readId(RegistryFriendlyByteBuf b){return b.readUtf(TechnologyProgression.MAX_ID_LENGTH);}
    private static void writeIds(RegistryFriendlyByteBuf b,List<String> list){b.writeVarInt(list.size());for(String s:list)writeId(b,s);}
    private static List<String> readIds(RegistryFriendlyByteBuf b){int n=readCount(b,TechnologyProgression.MAX_PREREQUISITES);var list=new ArrayList<String>(n);for(int i=0;i<n;i++)list.add(readId(b));return list;}
    private static int readCount(RegistryFriendlyByteBuf b,int max){int n=b.readVarInt();if(n<0||n>max)throw new IllegalArgumentException("Invalid progression count");return n;}
    private static <E>E readEnum(E[] values,int ordinal){if(ordinal>=values.length)throw new IllegalArgumentException("Invalid progression enum");return values[ordinal];}
    public static Consumer<Snapshot> client=p->{};
    private static final Map<Object,Long> LAST_REQUEST=new WeakHashMap<>();
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(r,c)->{
            if(!(c.player() instanceof ServerPlayer p))return;
            var connection=p.connection;var level=p.serverLevel();var menu=p.containerMenu;
            c.enqueueWork(()->{
                if(connection==null||p.connection!=connection||p.serverLevel()!=level||p.containerMenu!=menu||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
                long now=SharedPlayback.now();Long previous=LAST_REQUEST.get(connection);
                if(previous!=null&&now-previous<MIN_REQUEST_MS)return;
                LAST_REQUEST.put(connection,now);
                var result=snapshot(p,r);
                if(result!=null&&p.connection==connection&&p.serverLevel()==level&&p.containerMenu==menu)PacketDistributor.sendToPlayer(p,result);
            });
        });
        registrar.playToClient(Snapshot.TYPE,Snapshot.CODEC,(r,c)->c.enqueueWork(()->client.accept(r)));
    }
    public static void send(Request request){PacketDistributor.sendToServer(request);}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){if(event.getEntity() instanceof ServerPlayer player)LAST_REQUEST.remove(player.connection);}
    @SubscribeEvent public static void stopped(ServerStoppedEvent event){LAST_REQUEST.clear();}

    /** Testable server entry point. The registered handler also validates the live connection and throttle. */
    public static Snapshot snapshot(ServerPlayer player,Request request){
        if(!player.isAlive()||player.isFakePlayer())return null;
        if(request.menuId>=0){
            if(!(player.containerMenu instanceof EngineeringMenu menu)||menu.containerId!=request.menuId||!menu.stillValid(player))return null;
            ProgressionService.observeTable(player,menu);
        }else ProgressionService.observeInventory(player);
        var worldMode=ProgressionWorldMode.current(player.server).mode();
        var mode=worldMode==null?Mode.UNAVAILABLE:Mode.valueOf(worldMode.name());
        var actor=ProgressionService.actor(player);boolean creative=actor==TechnologyProgression.Actor.CREATIVE;
        var graph=ProgressionService.graph();var ledger=ProgressionService.ledger(player);
        if(graph==null||ledger==null||worldMode==null)return new Snapshot(request.menuId,request.nonce,mode,false,creative,List.of(),List.of());
        try{
            var evaluated=graph.evaluate(ledger);var definitions=new HashMap<String,Integer>();
            for(var milestone:graph.milestones())definitions.put(milestone.id(),milestone.tier());
            var stages=evaluated.stages().stream().map(s->new Stage(s.id(),definitions.get(s.id()),s.completed(),s.evidenceReady(),s.missingPrerequisites())).toList();
            var gates=graph.recipeGates().stream().map(g->{var decision=graph.gate(g.resultId(),worldMode,actor,evaluated.next());return new Gate(g.resultId(),decision.status(),decision.missingMilestones());}).toList();
            return new Snapshot(request.menuId,request.nonce,mode,true,creative,stages,gates);
        }catch(IllegalArgumentException invalid){return new Snapshot(request.menuId,request.nonce,mode,false,creative,List.of(),List.of());}
    }
}
