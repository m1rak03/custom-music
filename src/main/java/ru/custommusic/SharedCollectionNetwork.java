package ru.custommusic;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.custommusic.SharedCollectionLedger.*;
import static ru.custommusic.SharedCollectionLedger.*;
import ru.custommusic.UnifiedMediaSearch.*;
import ru.custommusic.media.ServerMediaLibrary;

@net.neoforged.fml.common.EventBusSubscriber(modid=CustomMusic.ID)
public final class SharedCollectionNetwork {
    public static final UUID ZERO=new UUID(0,0);
    public enum Action{QUERY,CREATE,ADD,REMOVE,RENAME,DELETE,GRANT_VIEWER,GRANT_EDITOR,REVOKE}
    public record Request(BlockPos pos,UUID device,int menu,long nonce,Action action,UUID group,long revision,String name,String targetName,UUID target,List<Ref> refs) implements CustomPacketPayload {
        public Request{refs=List.copyOf(refs);if(menu<0||revision<0||name==null||name.length()>MAX_NAME||targetName==null||targetName.length()>16||group==null||target==null||refs.size()>MAX_MEMBERS)throw new IllegalArgumentException("Invalid request");}
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"shared_media_collections"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,v)->{
            b.writeBlockPos(v.pos);b.writeUUID(v.device);b.writeVarInt(v.menu);b.writeLong(v.nonce);b.writeEnum(v.action);b.writeUUID(v.group);b.writeVarLong(v.revision);
            b.writeUtf(v.name,MAX_NAME);b.writeUtf(v.targetName,16);b.writeUUID(v.target);b.writeVarInt(v.refs.size());for(var ref:v.refs)UnifiedMediaSearchNetwork.writeRef(b,ref);
        },b->{var pos=b.readBlockPos();var device=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong();var action=b.readEnum(Action.class);var group=b.readUUID();long revision=b.readVarLong();String name=b.readUtf(MAX_NAME),targetName=b.readUtf(16);var target=b.readUUID();int n=b.readVarInt();
            if(n<0||n>MAX_MEMBERS)throw new IllegalArgumentException("Too many media references");var refs=new ArrayList<Ref>();for(int i=0;i<n;i++)refs.add(UnifiedMediaSearchNetwork.readRef(b));
            return new Request(pos,device,menu,nonce,action,group,revision,name,targetName,target,refs);});
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Result(BlockPos pos,UUID device,int menu,long nonce,boolean success,View view) implements CustomPacketPayload{
        public static final Type<Result> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"shared_media_collections_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Result> CODEC=StreamCodec.of((b,v)->{
            b.writeBlockPos(v.pos);b.writeUUID(v.device);b.writeVarInt(v.menu);b.writeLong(v.nonce);b.writeBoolean(v.success);
            b.writeVarInt(v.view.groups().size());for(var group:v.view.groups())writeSummary(b,group);
            b.writeBoolean(v.view.selected()!=null);if(v.view.selected()!=null)writeSummary(b,v.view.selected());b.writeVarLong(v.view.revision());
            b.writeVarInt(v.view.rows().size());for(var row:v.view.rows())UnifiedMediaSearchNetwork.writeRow(b,row);
            b.writeVarInt(v.view.grants().size());for(var grant:v.view.grants()){b.writeUUID(grant.player());b.writeUtf(grant.name(),16);b.writeEnum(grant.role());}
        },b->{var pos=b.readBlockPos();var device=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong();boolean ok=b.readBoolean();
            int n=count(b,MAX_VISIBLE);var groups=new ArrayList<Summary>();var ids=new HashSet<UUID>();for(int i=0;i<n;i++){var g=readSummary(b);if(!ids.add(g.id()))throw new IllegalArgumentException("Duplicate group");groups.add(g);}
            var selected=b.readBoolean()?readSummary(b):null;long revision=b.readVarLong();
            n=count(b,MAX_MEMBERS);var rows=new ArrayList<Row>();var refs=new HashSet<Ref>();for(int i=0;i<n;i++){var row=UnifiedMediaSearchNetwork.readRow(b);if(!refs.add(row.ref()))throw new IllegalArgumentException("Duplicate media");rows.add(row);}
            n=count(b,MAX_GRANTS);var grants=new ArrayList<Grant>();ids.clear();for(int i=0;i<n;i++){var g=new Grant(b.readUUID(),b.readUtf(16),b.readEnum(Role.class));if(!ids.add(g.player()))throw new IllegalArgumentException("Duplicate grant");grants.add(g);}
            return new Result(pos,device,menu,nonce,ok,new View(groups,selected,revision,rows,grants));});
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    private static int count(RegistryFriendlyByteBuf b,int cap){int n=b.readVarInt();if(n<0||n>cap)throw new IllegalArgumentException("Invalid count");return n;}
    private static Summary readSummary(RegistryFriendlyByteBuf b){return new Summary(b.readUUID(),b.readUtf(MAX_NAME),b.readEnum(Role.class));}
    private static void writeSummary(RegistryFriendlyByteBuf b,Summary g){b.writeUUID(g.id());b.writeUtf(g.name(),MAX_NAME);b.writeEnum(g.role());}
    public static Consumer<Result> client=r->{};
    private static final Map<UUID,Long> LAST=new HashMap<>();
    public static void register(RegisterPayloadHandlersEvent e){
        var r=e.registrar("1");r.playToServer(Request.TYPE,Request.CODEC,(q,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer p)handle(p,q);}));
        r.playToClient(Result.TYPE,Result.CODEC,(v,c)->c.enqueueWork(()->client.accept(v)));
    }
    public static void send(Request r){PacketDistributor.sendToServer(r);}
    public static boolean authorized(ServerPlayer p,Request r){
        return UnifiedMediaSearchNetwork.authorized(p,new UnifiedMediaSearchNetwork.Request(r.pos,r.device,r.menu,r.nonce,0,new Query("",List.of())));
    }
    private static Map<Ref,Row> permitted(ServerPlayer p){
        var svc=ServerMediaLibrary.service(p.server);
        if(svc==null)return Map.of();
        try{return UnifiedMediaSearch.visibleRows(svc.catalog().values(),svc.owned(p.getUUID()),p.getUUID(),p.hasPermissions(2));}
        catch(IllegalArgumentException unavailable){return Map.of();}
    }
    private static void handle(ServerPlayer p,Request r){
        if(!authorized(p,r))return;UUID actor=p.getUUID();long now=System.nanoTime();var last=LAST.get(actor);
        if(last!=null&&now-last<200_000_000L)return;LAST.put(actor,now);
        var data=SharedCollectionData.current(p.server);var ledger=data.ledger();var visible=permitted(p);
        UUID selected=r.group;boolean ok=r.action==Action.QUERY&&data.writable();
        if(data.writable()&&!ok){
            switch(r.action){
                case CREATE->{UUID id=ledger.create(actor,r.name,r.refs,visible);ok=id!=null;if(ok)selected=id;}
                case ADD->{ok=r.refs.size()==1&&ledger.add(actor,r.group,r.revision,r.refs.getFirst(),visible);}
                case REMOVE->{ok=r.refs.size()==1&&ledger.remove(actor,r.group,r.revision,r.refs.getFirst(),visible);}
                case RENAME->{ok=ledger.rename(actor,r.group,r.revision,r.name);}
                case DELETE->{ok=ledger.delete(actor,r.group,r.revision);if(ok)selected=ZERO;}
                case REVOKE->{ok=ledger.revoke(actor,r.group,r.revision,r.target);}
                case GRANT_EDITOR,GRANT_VIEWER->{
                    // Resolve an online in-game nick only for a currently authorized owner intent.
                    if(ledger.ownsCurrent(actor,r.group,r.revision)&&r.targetName.matches("[A-Za-z0-9_]{1,16}")){
                        var target=p.server.getPlayerList().getPlayerByName(r.targetName);
                        if(target!=null)try{ok=ledger.grant(actor,r.group,r.revision,new Grant(target.getUUID(),target.getGameProfile().getName(),r.action==Action.GRANT_EDITOR?Role.EDITOR:Role.VIEWER));}catch(IllegalArgumentException invalid){ok=false;}
                    }
                }
                default->{}
            }
            if(ok)data.setDirty();
        }
        PacketDistributor.sendToPlayer(p,new Result(r.pos,r.device,r.menu,r.nonce,ok,ledger.view(actor,selected,visible)));
    }
    @SubscribeEvent public static void leave(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){LAST.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent e){LAST.clear();}
    private SharedCollectionNetwork(){}
}
