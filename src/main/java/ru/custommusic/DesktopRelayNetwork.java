package ru.custommusic;

import io.netty.channel.Channel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import ru.custommusic.desktop.RawMediaTransport;
import ru.custommusic.desktop.RelayPacket;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Small game-packet control plane. Actual media uses authenticated raw Netty subchannels. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class DesktopRelayNetwork {
    public static final UUID ZERO=new UUID(0,0);
    public static Consumer<Lease> client=l->{};
    public record Request(UUID computer,BlockPos computerPos,UUID display,BlockPos displayPos,boolean publishing,boolean leave) implements CustomPacketPayload {
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"desktop_relay_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of(
            (b,p)->{b.writeUUID(p.computer);b.writeBlockPos(p.computerPos);b.writeUUID(p.display);b.writeBlockPos(p.displayPos);b.writeBoolean(p.publishing);b.writeBoolean(p.leave);},
            b->new Request(b.readUUID(),b.readBlockPos(),b.readUUID(),b.readBlockPos(),b.readBoolean(),b.readBoolean()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    /** Legacy endpoint fields are retained for callers; zero port means the existing game connection. */
    public record Lease(UUID computer,UUID token,int port,boolean publishing,String error,String fingerprint,String host) implements CustomPacketPayload {
        public Lease(UUID computer,UUID token,int port,boolean publishing,String error){this(computer,token,port,publishing,error,"","");}
        public static final Type<Lease> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"desktop_relay_lease"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Lease> CODEC=StreamCodec.of(
            (b,p)->{b.writeUUID(p.computer);b.writeUUID(p.token);b.writeVarInt(p.port);b.writeBoolean(p.publishing);b.writeUtf(p.error,32);b.writeUtf(p.fingerprint,64);b.writeUtf(p.host,255);},
            b->new Lease(b.readUUID(),b.readUUID(),b.readVarInt(),b.readBoolean(),b.readUtf(32),b.readUtf(64),b.readUtf(255)));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }

    private record Permission(Request request,long time,ServerStream stream) {}
    // These maps are accessed only by Minecraft's server thread.
    private static final Map<UUID,Map<UUID,Permission>> subscriptions=new HashMap<>(),broadcasters=new HashMap<>();
    private static final Map<UUID,long[]> rate=new HashMap<>();
    // The I/O callback sees only immutable identities/channels and concurrent routing collections.
    private static final Set<ServerStream> ACTIVE=ConcurrentHashMap.newKeySet();
    private static final Map<UUID,ServerStream> SOURCES=new ConcurrentHashMap<>();
    private static final Map<UUID,Set<ServerStream>> VIEWERS=new ConcurrentHashMap<>();
    private static MinecraftServer minecraft;
    private static final int MAX_STREAMS=24;

    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("5");
        registrar.playToServer(Request.TYPE,Request.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer sp)request(sp,p);}));
        registrar.playToClient(Lease.TYPE,Lease.CODEC,(p,c)->c.enqueueWork(()->client.accept(p)));
    }
    public static void send(Request request){PacketDistributor.sendToServer(request);}

    private static boolean authorized(ServerPlayer player,Request r){
        if(!player.isAlive()||!player.connection.getConnection().isConnected()
                ||!player.serverLevel().hasChunkAt(r.computerPos)
                ||!(player.serverLevel().getBlockEntity(r.computerPos) instanceof ComputerEntity computer)
                ||!computer.id.equals(r.computer)||!computer.powered||!computer.presenting)return false;
        if(r.publishing){var previous=broadcasters.getOrDefault(player.getUUID(),Map.of()).get(r.computer);if(previous!=null&&previous.stream.active.get()&&System.currentTimeMillis()-previous.time<12000)return computer.allowed(player);}
        if(r.publishing)return player.containerMenu instanceof ComputerMenu menu&&menu.pos.equals(r.computerPos)
                &&menu.computer()==computer&&menu.stillValid(player)&&computer.allowed(player);
        if(!player.serverLevel().hasChunkAt(r.displayPos)
                ||!(player.serverLevel().getBlockEntity(r.displayPos) instanceof DisplayEntity display))return false;
        return display.id.equals(r.display)&&display.enabled&&display.canView(player)&&"connected".equals(display.route)
                &&r.computer.equals(display.computerId)&&r.computerPos.equals(display.computer)
                &&player.distanceToSqr(r.displayPos.getCenter())<=128*128;
    }
    private static void error(ServerPlayer player,Request request,String key){
        PacketDistributor.sendToPlayer(player,new Lease(request.computer,ZERO,0,request.publishing,key));
    }
    private static void request(ServerPlayer player,Request request){
        long now=System.currentTimeMillis();
        var window=rate.computeIfAbsent(player.getUUID(),id->new long[]{now,0});
        if(now-window[0]>=1000){window[0]=now;window[1]=0;}
        if(++window[1]>10)return;
        var selected=request.publishing?broadcasters:subscriptions;
        var own=selected.computeIfAbsent(player.getUUID(),id->new HashMap<>());
        if(request.leave){var old=own.remove(request.computer);if(old!=null)old.stream.close();return;}
        if(!authorized(player,request)){
            var old=own.remove(request.computer);if(old!=null)old.stream.close();error(player,request,"permission");return;
        }
        Channel channel=player.connection.getConnection().channel();
        if(!RawMediaTransport.available(channel)){error(player,request,"server_error");return;}
        if(request.publishing){
            ServerStream source=SOURCES.get(request.computer);
            if(source!=null&&!source.player.equals(player.getUUID())&&source.active.get()
                    &&permitted(source.player,request.computer,true)){error(player,request,"busy");return;}
        }
        Permission old=own.get(request.computer);
        if(old==null&&(own.size()>=(request.publishing?1:4)||ACTIVE.size()>=MAX_STREAMS)){error(player,request,"busy");return;}
        ServerStream stream=old==null?null:old.stream;
        if(stream==null||!stream.active.get()||stream.channel!=channel){
            if(stream!=null)stream.close();
            stream=new ServerStream(player.getUUID(),request.computer,channel,request.publishing);
        }
        own.put(request.computer,new Permission(request,now,stream));
        // Stable, channel-bound tickets also renew permissions after the computer GUI closes.
        PacketDistributor.sendToPlayer(player,new Lease(request.computer,stream.token,0,request.publishing,""));
    }
    private static boolean permitted(UUID user,UUID computer,boolean publishing){
        if(minecraft==null)return false;
        ServerPlayer player=minecraft.getPlayerList().getPlayer(user);
        if(player==null)return false;
        var own=(publishing?broadcasters:subscriptions).get(user);
        Permission p=own==null?null:own.get(computer);
        return p!=null&&p.stream.active.get()&&System.currentTimeMillis()-p.time<12000&&authorized(player,p.request);
    }

    private static final class ServerStream {
        final UUID player,computer,token=UUID.randomUUID();
        final Channel channel;final boolean publishing;final AtomicBoolean active=new AtomicBoolean(true);
        long rateWindow=System.nanoTime();int audioBytes,images;
        ServerStream(UUID player,UUID computer,Channel channel,boolean publishing){
            this.player=player;this.computer=computer;this.channel=channel;this.publishing=publishing;
            ACTIVE.add(this);
            if(publishing){var old=SOURCES.put(computer,this);if(old!=null)old.close();}
            else VIEWERS.computeIfAbsent(computer,k->ConcurrentHashMap.newKeySet()).add(this);
            RawMediaTransport.bind(channel,computer,token,publishing,this::receive);
        }
        // Invoked on the authenticated source's Netty I/O thread; never touches a level/player/menu.
        void receive(RelayPacket packet){
            if(!publishing||!active.get()||SOURCES.get(computer)!=this)return;
            long now=System.nanoTime();if(now-rateWindow>1_000_000_000L){rateWindow=now;audioBytes=0;images=0;}
            if(packet.kind()==RelayPacket.IMAGE){if(++images>65)return;}
            else{audioBytes+=packet.data().length;if(audioBytes>420000)return;}
            for(var viewer:VIEWERS.getOrDefault(computer,Set.of()))
                if(viewer.active.get()&&viewer.channel.isActive())RawMediaTransport.send(viewer.channel,viewer.token,packet);
        }
        void close(){
            if(!active.compareAndSet(true,false))return;
            ACTIVE.remove(this);SOURCES.remove(computer,this);
            var viewers=VIEWERS.get(computer);if(viewers!=null){viewers.remove(this);if(viewers.isEmpty())VIEWERS.remove(computer,viewers);}
            RawMediaTransport.revoke(channel,token);
        }
    }

    @SubscribeEvent public static void started(net.neoforged.neoforge.event.server.ServerStartedEvent event){
        minecraft=event.getServer();
        com.mojang.logging.LogUtils.getLogger().info("CustomMusic media transport uses the existing Minecraft connection; no additional port or server is started.");
    }
    @SubscribeEvent public static void tick(net.neoforged.neoforge.event.tick.ServerTickEvent.Post event){
        if(event.getServer().getTickCount()%20!=0)return;
        for(var pair:List.of(Map.entry(subscriptions,false),Map.entry(broadcasters,true))){
            var selected=pair.getKey();
            for(var user:List.copyOf(selected.keySet())){
                var own=selected.get(user);
                for(var computer:List.copyOf(own.keySet()))if(!permitted(user,computer,pair.getValue())){var old=own.remove(computer);old.stream.close();}
                if(own.isEmpty())selected.remove(user);
            }
        }
    }
    @SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event){
        UUID user=event.getEntity().getUUID();
        for(var map:List.of(subscriptions,broadcasters)){var own=map.remove(user);if(own!=null)own.values().forEach(p->p.stream.close());}
        rate.remove(user);
    }
    @SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event){
        for(var stream:List.copyOf(ACTIVE))stream.close();
        subscriptions.clear();broadcasters.clear();rate.clear();SOURCES.clear();VIEWERS.clear();minecraft=null;
    }
}
