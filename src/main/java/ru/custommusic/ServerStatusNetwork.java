package ru.custommusic;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Bounded scalar status of the logical server, available only from an authorized open computer menu.
 * No filesystem, network interfaces, player list contents, telemetry upload or device enumeration. */
@EventBusSubscriber(modid=CustomMusic.ID)
public final class ServerStatusNetwork {
    private ServerStatusNetwork(){}
    public static Consumer<Snapshot> client=p->{};
    public record Request(BlockPos pos,UUID device,int menuId,long nonce) implements CustomPacketPayload {
        public Request{
            pos=Objects.requireNonNull(pos).immutable();Objects.requireNonNull(device);
            if(menuId<0)throw new IllegalArgumentException("Invalid status menu");
        }
        public static final Type<Request> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"server_status_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC=StreamCodec.of(
            (b,p)->{b.writeBlockPos(p.pos);b.writeUUID(p.device);b.writeVarInt(p.menuId);b.writeLong(p.nonce);},
            b->new Request(b.readBlockPos(),b.readUUID(),b.readVarInt(),b.readLong()));
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Snapshot(Request request,ServerTickReading reading) implements CustomPacketPayload {
        public Snapshot{Objects.requireNonNull(request);Objects.requireNonNull(reading);}
        public static final Type<Snapshot> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"server_status_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Snapshot> CODEC=StreamCodec.of(
            (b,p)->{Request.CODEC.encode(b,p.request);var r=p.reading;b.writeVarInt(r.processedTicks());b.writeVarLong(r.averageMicros());b.writeVarLong(r.budgetMicros());b.writeByte(r.mode().ordinal());},
            b->{var r=Request.CODEC.decode(b);int ticks=b.readVarInt();long average=b.readVarLong(),budget=b.readVarLong();
                int mode=b.readUnsignedByte();if(mode>=ServerTickReading.Mode.values().length)throw new IllegalArgumentException("Invalid tick mode");
                return new Snapshot(r,new ServerTickReading(ticks,average,budget,ServerTickReading.Mode.values()[mode]));});
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    // Only the logical server thread touches this weak connection throttle.
    private static final Map<Object,Long> LAST=new WeakHashMap<>();
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(r,c)->{
            if(!(c.player() instanceof ServerPlayer p))return;
            var connection=p.connection;var level=p.serverLevel();var menu=p.containerMenu;
            c.enqueueWork(()->{
                if(connection==null||p.connection!=connection||p.serverLevel()!=level||p.containerMenu!=menu||p.server.getPlayerList().getPlayer(p.getUUID())!=p)return;
                long now=System.nanoTime()/1_000_000L;Long last=LAST.get(connection);
                if(last!=null&&now-last<1000)return;LAST.put(connection,now);
                var reply=snapshot(p,r);
                if(reply!=null&&p.connection==connection&&p.serverLevel()==level&&p.containerMenu==menu)PacketDistributor.sendToPlayer(p,reply);
            });
        });
        registrar.playToClient(Snapshot.TYPE,Snapshot.CODEC,(r,c)->c.enqueueWork(()->client.accept(r)));
    }
    public static void send(Request r){PacketDistributor.sendToServer(r);}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer p)LAST.remove(p.connection);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event){LAST.clear();}

    /** Gate before reading server metrics, sharing the map's existing current-menu and VIEW policy.
     * This method neither refreshes a computer nor loads a chunk. */
    public static Snapshot snapshot(ServerPlayer p,Request r){
        var level=p.serverLevel();var pos=r.pos;
        if(!p.isAlive()||!(p.containerMenu instanceof ComputerMenu m)||m.containerId!=r.menuId||!m.pos.equals(pos)||!level.hasChunkAt(pos))return null;
        if(!(level.getBlockEntity(pos) instanceof ComputerEntity computer)||computer.isRemoved()||!computer.powered||
            computer.getLevel()!=level||!computer.id.equals(r.device)||!computer.canView(p)||m.computer()!=computer||!m.stillValid(p))return null;
        return new Snapshot(r,reading(p.server));
    }
    public static ServerTickReading reading(MinecraftServer server){
        var rate=server.tickRateManager();
        var mode=rate.isSprinting()?ServerTickReading.Mode.SPRINTING:
            rate.isSteppingForward()?ServerTickReading.Mode.STEPPING:
            rate.isFrozen()?ServerTickReading.Mode.FROZEN:ServerTickReading.Mode.NORMAL;
        return ServerTickReading.measured(server.getTickCount(),server.getAverageTickTimeNanos(),rate.nanosecondsPerTick(),mode);
    }
}
