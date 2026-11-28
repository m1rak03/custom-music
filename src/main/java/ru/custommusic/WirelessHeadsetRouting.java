package ru.custommusic;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server-authoritative headset tuning; clients never need the music block's chunk. */
@EventBusSubscriber(modid = CustomMusic.ID)
public final class WirelessHeadsetRouting {
    private static final Map<UUID, UUID> PREVIOUS_TRANSMITTER = new HashMap<>();
    private static final Set<UUID> ACTIVE = new HashSet<>();
    private WirelessHeadsetRouting() {}

    @SubscribeEvent public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0) return;
        var headsetStack = player.getItemBySlot(EquipmentSlot.HEAD);
        UUID headset = headsetStack.is(CustomMusic.HEADPHONES.get()) ? HeadphonesItem.identifier(headsetStack) : null;
        UUID playerId = player.getUUID();
        if (headset == null) { clear(player, playerId); return; }
        ServerLevel level = player.serverLevel();
        var listener = ru.custommusic.compat.MovingAudio.worldPosition(level, player.position());
        WirelessEntity selected = null;
        MusicEntity music = null;
        double bestScore = Double.POSITIVE_INFINITY;
        UUID previous = PREVIOUS_TRANSMITTER.get(playerId);
        // Only LOADED server devices: never issue a synchronous chunk load or a forced ticket.
        for (WirelessEntity tx : ru.custommusic.network.AudioNetworks.transmitters(level)) {
            if (!tx.transmitter() || tx.isRemoved() || !tx.headphones.contains(headset)
                    || tx.headphonesSource == null || !level.hasChunkAt(tx.headphonesSource)) continue;
            if (!(level.getBlockEntity(tx.headphonesSource) instanceof MusicEntity source)
                    || source.isRemoved() || source.writer() || !source.playing || source.volumePercent <= 0) continue;
            double distance = listener.distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level, tx.getBlockPos()));
            if (distance > (double) tx.range * tx.range) continue;
            double score = distance - (tx.network.equals(previous) ? 64 : 0);
            if (score < bestScore) { bestScore = score; selected = tx; music = source; }
        }
        if (selected == null) { clear(player, playerId); return; }
        String url = music.liveRadio() ? music.radioUrl : "";
        String id = url.isEmpty() ? DiscData.id(music.getItem(music.selected)) : "";
        if (id.isEmpty() && url.isEmpty() || url.length() > 256 || id.length() > 36) {
            clear(player, playerId); return;
        }
        PREVIOUS_TRANSMITTER.put(playerId, selected.network);
        ACTIVE.add(playerId);
        // Existing data payload; offset=playhead ms, duration=track revision, bytes=route metadata.
        PacketDistributor.sendToPlayer(player, new Network.Packet(17, music.getBlockPos(), id, url,
                Math.max(0, music.position()), music.revision,
                WirelessSignalCodec.encode(selected.getBlockPos().asLong(), selected.network, headset,
                        music.volumePercent, music.bassDb)));
    }

    private static void clear(ServerPlayer player, UUID id) {
        PREVIOUS_TRANSMITTER.remove(id);
        if (ACTIVE.remove(id)) PacketDistributor.sendToPlayer(player,
                Network.packet(18, BlockPos.ZERO, "", "", 0, new byte[0]));
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        PREVIOUS_TRANSMITTER.remove(event.getEntity().getUUID());
        ACTIVE.remove(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        PREVIOUS_TRANSMITTER.clear(); ACTIVE.clear();
    }
}
