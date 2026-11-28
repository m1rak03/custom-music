package ru.custommusic;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;

@EventBusSubscriber(modid = CustomMusic.ID)
public final class Storage {
    private record Upload(String id, Path path, MusicEntity entity, ItemStack disc, String title, OutputStream out) {}
    private static final Map<UUID, Upload> UPLOADS = new HashMap<>();
    private static final Map<UUID, Long> OFFSETS = new HashMap<>();
    private static final Set<UUID> VERIFYING = new HashSet<>();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CustomMusic verification"); t.setDaemon(true); return t;
    });
    public static Path root(ServerPlayer player) throws IOException {
        Path root = player.server.getWorldPath(LevelResource.ROOT).resolve("custommusic");
        Files.createDirectories(root); return root;
    }
    private static void reply(ServerPlayer player, Network.Packet p) { PacketDistributor.sendToPlayer(player, p); }
    private static void error(ServerPlayer p, String message) {
        reply(p, Network.packet(13, net.minecraft.core.BlockPos.ZERO, "", message.substring(0, Math.min(256, message.length())), 0, new byte[0]));
    }
    private static MusicEntity accessible(ServerPlayer player, Network.Packet p, boolean menu) {
        if (!player.level().hasChunkAt(p.pos()))return null;
        double distance=ru.custommusic.compat.MovingAudio.worldPosition(player.level(),player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(player.level(),p.pos()));
        if(distance>(menu?64:1024)&&!( !menu && wirelessHeadphonesAuthorized(player,p.pos())))return null;
        if (!(player.level().getBlockEntity(p.pos()) instanceof MusicEntity e)) return null;
        if (menu && (!(player.containerMenu instanceof MusicMenu m) || m.entity != e || !e.stillValid(player))) return null;
        return e;
    }
    /** Grant only already-playing public disc downloads routed to the equipped headset. */
    private static boolean wirelessHeadphonesAuthorized(ServerPlayer player,net.minecraft.core.BlockPos source){
        var item=player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
        if(!item.is(CustomMusic.HEADPHONES.get()))return false;
        var headset=HeadphonesItem.identifier(item);
        if(headset==null || !(player.level() instanceof net.minecraft.server.level.ServerLevel l))return false;
        for(var tx:ru.custommusic.network.AudioNetworks.transmitters(l)){
            if(tx.headphones.contains(headset)&&source.equals(tx.headphonesSource)&&
                l.hasChunkAt(source)&&l.getBlockEntity(source) instanceof MusicEntity music&&music.playing&&!music.writer()&&
                ru.custommusic.compat.MovingAudio.worldPosition(l,player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(l,tx.getBlockPos()))<=tx.range*tx.range)return true;
        }
        return false;
    }
    public static void handle(ServerPlayer player, Network.Packet p) {
        try {
            if(p.kind()==17){
             if(p.bytes().length==0&&player.containerMenu instanceof ComputerMenu menu
                 &&menu.pos.equals(p.pos())&&menu.stillValid(player)&&menu.computer().powered
                 &&menu.computer().allowed(player)&&p.text().length()<=192)
                 menu.computer().setDesktopLayout(p.text());
             return;
            }
            if(p.kind()==16){if(player.containerMenu instanceof DisplayMenu menu&&menu.pos.equals(p.pos())&&menu.stillValid(player)&&menu.display().canSettings(player)&&DisplayType.of(menu.display().getBlockState())==DisplayType.CHANNELS)menu.display().selectOfficialChannel(p.text(),(int)p.offset());return;}
            if(p.kind()==9){if(player.containerMenu instanceof DisplayMenu menu&&menu.pos.equals(p.pos())&&menu.stillValid(player)&&menu.display().canSettings(player)&&DisplayType.of(menu.display().getBlockState())==DisplayType.CHANNELS&&p.bytes().length<=8192)menu.display().setChannels(new String(p.bytes(),java.nio.charset.StandardCharsets.UTF_8));return;}
            if(p.kind()==8){if(player.containerMenu instanceof ComputerMenu menu&&menu.pos.equals(p.pos())&&menu.canSettings(player)&&menu.computer().powered)menu.computer().setHome(p.text());return;}
            if(p.kind()==7){if(player.containerMenu instanceof WirelessMenu menu&&menu.pos.equals(p.pos()))menu.configure(player,p.text(),(int)p.offset());return;}
            UUID user = player.getUUID();
            if (p.kind() == 0) {
                MusicEntity e = accessible(player, p, true);
                if (e != null) e.action((int) p.offset(), (int) p.duration());
            } else if (p.kind() == 1) {
                MusicEntity e = accessible(player, p, true);
                if (e != null && e.radio() && e.getItem(0).isEmpty()) e.setItem(0, new ItemStack(CustomMusic.DISC.get()));
                if (e == null || (!e.writer() && !e.radio()) || !e.getItem(0).is(CustomMusic.DISC.get())) { error(player, ru.custommusic.Texts.mark("legacy.custommusic.m006")); return; }
                if (VERIFYING.contains(user)) { error(player, ru.custommusic.Texts.mark("legacy.custommusic.m007")); return; }
                cancel(user);
                String id = UUID.randomUUID().toString();
                Path path = root(player).resolve(id + ".part");
                Upload u = new Upload(id, path, e, e.getItem(0), p.text(), Files.newOutputStream(path, StandardOpenOption.CREATE_NEW));
                UPLOADS.put(user, u); OFFSETS.put(user, 0L);
                reply(player, Network.packet(10, p.pos(), id, "", 0, new byte[0]));
            } else if (p.kind() == 2 || p.kind() == 3) {
                Upload u = UPLOADS.get(user);
                if (u == null || !u.id.equals(p.id())) return;
                if (accessible(player, p, true) != u.entity || u.entity.getItem(0) != u.disc) {
                    cancel(user); error(player, ru.custommusic.Texts.mark("legacy.custommusic.m008")); return;
                }
                if (p.offset() != OFFSETS.get(user)) { cancel(user); error(player, ru.custommusic.Texts.mark("legacy.custommusic.m009")); return; }
                if (p.kind() == 2) {
                    u.out.write(p.bytes()); OFFSETS.put(user, p.offset() + p.bytes().length);
                    reply(player, Network.packet(10, p.pos(), u.id, "", OFFSETS.get(user), new byte[0]));
                } else {
                    u.out.close(); UPLOADS.remove(user); OFFSETS.remove(user); VERIFYING.add(user);
                    IO.execute(() -> {
                        try {
                            long duration = Mp3.duration(u.path);
                            player.server.execute(() -> {
                                VERIFYING.remove(user);
                                try {
                                    if (accessible(player, p, true) != u.entity || u.entity.getItem(0) != u.disc) {
                                        Files.deleteIfExists(u.path); error(player, ru.custommusic.Texts.mark("legacy.custommusic.m010")); return;
                                    }
                                    Files.move(u.path, u.path.resolveSibling(u.id + ".mp3"), StandardCopyOption.REPLACE_EXISTING);
                                    DiscData.write(u.disc, u.id, u.title, duration); u.entity.changed();
                                    if (u.entity.radio()) u.entity.action(3, 0);
                                    player.containerMenu.broadcastChanges();
                                    reply(player, Network.packet(12, p.pos(), u.id, ru.custommusic.Texts.mark("legacy.custommusic.m011"), duration, new byte[0]));
                                } catch (Exception ex) { error(player, ru.custommusic.Texts.mark("legacy.custommusic.m012")); }
                            });
                        } catch (Exception ex) {
                            try { Files.deleteIfExists(u.path); } catch (IOException ignored) {}
                            player.server.execute(() -> { VERIFYING.remove(user); error(player, ru.custommusic.Texts.mark("legacy.custommusic.m013") + ex.getClass().getSimpleName()); });
                        }
                    });
                }
            } else if (p.kind() == 4) {
                MusicEntity e = accessible(player, p, false);
                if(e==null && player.level().hasChunkAt(p.pos()) && player.level().getBlockEntity(p.pos()) instanceof SpeakerEntity speaker && speaker.enabled && speaker.volumePercent>0
                    && ru.custommusic.compat.MovingAudio.worldPosition(player.level(),player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(player.level(),p.pos()))<=speaker.soundRange*speaker.soundRange)e=speaker.sourceEntity();
                if (e == null || e.writer() || p.offset() < 0) return;
                boolean present = false;
                for (int slot = 0; slot < e.getContainerSize(); slot++) if (DiscData.id(e.getItem(slot)).equals(p.id()) && !p.id().isEmpty()) present = true;
                if (!present) return;
                // The requested identifier must come from the current disc, which validates UUID syntax.
                Path file = root(player).resolve(p.id() + ".mp3");
                if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)){
                    var service=ru.custommusic.media.ServerMediaLibrary.service(player.server);
                    try { var asset=UUID.fromString(p.id());file=service==null?null:service.audioFile(asset); }
                    catch(IllegalArgumentException ignored){file=null;}
                }
                if(file==null||!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(file))return;
                try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
                    if (p.offset() > in.length()) return;
                    in.seek(p.offset()); byte[] data = new byte[(int)Math.min(Network.CHUNK, in.length() - p.offset())];
                    in.readFully(data);
                    reply(player, new Network.Packet(11, p.pos(), p.id(), "", p.offset(), in.length(), data));
                }
            } else if (p.kind() == 5) { cancel(user); }
            else if(p.kind()==6) {
                MusicEntity e=accessible(player,p,true);
                if(e==null || !e.radio()) return;
                if(p.text().isEmpty()) {e.tuneRadio("","",875);return;}
                java.net.URI uri=java.net.URI.create(p.text());String host=uri.getHost();
                if(host==null || uri.getUserInfo()!=null || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    || host.equalsIgnoreCase("localhost") || host.endsWith(".local") || host.equals("127.0.0.1") || host.equals("::1")) {error(player,ru.custommusic.Texts.mark("legacy.custommusic.m014"));return;}
                if(p.bytes().length>512) {error(player,ru.custommusic.Texts.mark("legacy.custommusic.m015"));return;}
                e.tuneRadio(uri.toString(),new String(p.bytes(),java.nio.charset.StandardCharsets.UTF_8),(int)Math.clamp(p.offset(),875,1080));
            }
        } catch (Exception ex) { cancel(player.getUUID()); error(player, ru.custommusic.Texts.mark("legacy.custommusic.m016") + ex.getClass().getSimpleName()); }
    }
    private static void cancel(UUID user) {
        Upload u = UPLOADS.remove(user); OFFSETS.remove(user);
        if (u != null) try { u.out.close(); Files.deleteIfExists(u.path); } catch (IOException ignored) {}
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { cancel(event.getEntity().getUUID()); }
    @SubscribeEvent public static void playerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        HeadphonesItem.ensureId(player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
        Upload upload = UPLOADS.get(player.getUUID());
        if (upload != null && (!(player.containerMenu instanceof MusicMenu m)
                || m.entity != upload.entity || !upload.entity.stillValid(player)
                || upload.entity.getItem(0) != upload.disc)) {
            cancel(player.getUUID()); error(player, ru.custommusic.Texts.mark("legacy.custommusic.m017"));
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        for (UUID user : new ArrayList<>(UPLOADS.keySet())) cancel(user);
        VERIFYING.clear();
    }
}
