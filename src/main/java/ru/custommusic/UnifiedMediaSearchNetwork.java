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
import ru.custommusic.UnifiedMediaSearch.*;
import ru.custommusic.media.ServerMediaLibrary;

/** Read-only metadata search from the active powered computer menu. No file or playback endpoints. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CustomMusic.ID)
public final class UnifiedMediaSearchNetwork {
    public record Request(BlockPos pos,UUID device,int menuId,long nonce,int offset,Query query) implements CustomPacketPayload {
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"unified_media_search"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of((b,v)->{
            b.writeBlockPos(v.pos);b.writeUUID(v.device);b.writeVarInt(v.menuId);b.writeLong(v.nonce);b.writeVarInt(v.offset);
            b.writeUtf(v.query.search(),UnifiedMediaSearch.MAX_SEARCH);b.writeBoolean(v.query.kind()!=null);if(v.query.kind()!=null)b.writeEnum(v.query.kind());
            var refs=v.query.refs();b.writeBoolean(refs!=null);if(refs!=null){b.writeVarInt(refs.size());for(var r:refs)writeRef(b,r);}
        },b->{var pos=b.readBlockPos();var device=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong();int offset=b.readVarInt();
            if(menu<0||offset<0||offset>UnifiedMediaSearch.MAX_TOTAL)throw new IllegalArgumentException("Invalid query context");
            String search=b.readUtf(UnifiedMediaSearch.MAX_SEARCH);Kind kind=b.readBoolean()?b.readEnum(Kind.class):null;
            List<Ref> refs=null;if(b.readBoolean()){int n=b.readVarInt();if(n<0||n>UnifiedMediaSearch.MAX_FILTER)throw new IllegalArgumentException("Too many references");refs=new ArrayList<>();for(int i=0;i<n;i++)refs.add(readRef(b));}
            return new Request(pos,device,menu,nonce,offset,new Query(search,refs,kind));});
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Result(BlockPos pos,UUID device,int menuId,long nonce,boolean available,Page page) implements CustomPacketPayload {
        public static final Type<Result> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"unified_media_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Result> CODEC=StreamCodec.of((b,v)->{
            b.writeBlockPos(v.pos);b.writeUUID(v.device);b.writeVarInt(v.menuId);b.writeLong(v.nonce);b.writeBoolean(v.available);b.writeVarInt(v.page.offset());b.writeVarInt(v.page.total());
            b.writeVarInt(v.page.rows().size());for(var r:v.page.rows()){writeRow(b,r);}
        },b->{var pos=b.readBlockPos();var device=b.readUUID();int menu=b.readVarInt();long nonce=b.readLong();boolean available=b.readBoolean();
            int offset=b.readVarInt(),total=b.readVarInt(),n=b.readVarInt();
            if(menu<0||offset<0||total<offset||total>UnifiedMediaSearch.MAX_TOTAL||n<0||n>UnifiedMediaSearch.PAGE_SIZE||n>total-offset||!available&&total!=0)throw new IllegalArgumentException("Invalid catalogue page");
            var rows=new ArrayList<Row>();var seen=new HashSet<Ref>();for(int i=0;i<n;i++){var row=readRow(b);if(!seen.add(row.ref()))throw new IllegalArgumentException("Repeated reference");rows.add(row);}
            return new Result(pos,device,menu,nonce,available,new Page(offset,total,rows));});
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    static Row readRow(RegistryFriendlyByteBuf b){return new Row(readRef(b),b.readUtf(128),b.readBoolean(),b.readVarLong());}
    static void writeRow(RegistryFriendlyByteBuf b,Row r){writeRef(b,r.ref());b.writeUtf(r.title(),128);b.writeBoolean(r.ownPublication());b.writeVarLong(r.durationMs());}
    static Ref readRef(RegistryFriendlyByteBuf b){return new Ref(b.readUUID(),b.readEnum(Kind.class));}
    static void writeRef(RegistryFriendlyByteBuf b,Ref r){b.writeUUID(r.id());b.writeEnum(r.kind());}
    public static Consumer<Result> client=r->{};
    private static final Map<UUID,Long> LAST=new HashMap<>();
    public static void register(RegisterPayloadHandlersEvent e){
        var r=e.registrar("2");r.playToServer(Request.TYPE,Request.CODEC,(q,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer p)handle(p,q);}));
        r.playToClient(Result.TYPE,Result.CODEC,(v,c)->c.enqueueWork(()->client.accept(v)));
    }
    public static void send(Request r){PacketDistributor.sendToServer(r);}
    public static boolean authorized(ServerPlayer p,Request r){
        if(!p.isAlive()||p.isSpectator()||!(p.containerMenu instanceof ComputerMenu m)||m.containerId!=r.menuId||!m.pos.equals(r.pos)||!p.serverLevel().hasChunkAt(r.pos)||!m.stillValid(p)||!m.canControl(p))return false;
        var c=m.computer();return c!=null&&c.powered&&c.id.equals(r.device);
    }
    private static void handle(ServerPlayer p,Request r){
        if(!authorized(p,r))return;
        UUID player=p.getUUID();long now=System.nanoTime();Long last=LAST.get(player);if(last!=null&&now-last<200_000_000L)return;LAST.put(player,now);
        var svc=ServerMediaLibrary.service(p.server);
        Page page=new Page(0,0,List.of());boolean available=svc!=null;
        if(available)try{page=r.query.page(svc.catalog().values(),svc.owned(player),player,p.hasPermissions(2),r.offset);}
        catch(IllegalArgumentException unavailable){available=false;}
        PacketDistributor.sendToPlayer(p,new Result(r.pos,r.device,r.menuId,r.nonce,available,page));
    }
    @SubscribeEvent public static void leave(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){LAST.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stop(net.neoforged.neoforge.event.server.ServerStoppedEvent e){LAST.clear();}
    private UnifiedMediaSearchNetwork(){}
}
