package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.function.Consumer;

public final class Network {
    // Stay below Minecraft's 32 KiB serverbound payload limit, including headers.
    public static final int CHUNK = 24 * 1024;
    public static Consumer<Packet> client = p -> {};
    public record Packet(int kind, BlockPos pos, String id, String text, long offset, long duration, byte[] bytes) implements CustomPacketPayload {
        public static final Type<Packet> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID, "data"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Packet> CODEC = StreamCodec.of(
            (b,p) -> { b.writeVarInt(p.kind); b.writeBlockPos(p.pos); b.writeUtf(p.id, 36); b.writeUtf(p.text, 256);
                b.writeLong(p.offset); b.writeLong(p.duration); b.writeByteArray(p.bytes); },
            b -> new Packet(b.readVarInt(), b.readBlockPos(), b.readUtf(36), b.readUtf(256), b.readLong(), b.readLong(), b.readByteArray(CHUNK)));
        @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
    public static Packet packet(int kind, BlockPos pos, String id, String text, long offset, byte[] data) {
        return new Packet(kind, pos, id, text, offset, 0, data);
    }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3").playBidirectional(Packet.TYPE, Packet.CODEC, Network::handle);
    }
    private static void handle(Packet packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) Storage.handle(player, packet);
            else client.accept(packet);
        });
    }
    public static void send(Packet packet) { PacketDistributor.sendToServer(packet); }
}
