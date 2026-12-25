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
import java.util.function.Consumer;
import ru.custommusic.media.PublishedMediaStore;

@EventBusSubscriber(modid = CustomMusic.ID)
public final class Storage {
    private static final LegacyRecordingGate<MusicEntity> gate=new LegacyRecordingGate<>(PublishedMediaStore.MAX_MP3_FILE,30_000,15*60_000L);
    private static final class Upload {
        final String id,title; final Path path; final MusicEntity entity; final ItemStack disc; final OutputStream out;
        final ServerPlayer actor; final MusicMenu menu; final LegacyRecordingGate.Lease<MusicEntity> lease;
        volatile boolean cancelled; Future<?> worker;
        Upload(String id,Path path,MusicEntity entity,ItemStack disc,String title,OutputStream out,ServerPlayer actor,LegacyRecordingGate.Lease<MusicEntity> lease){
            this.id=id;this.path=path;this.entity=entity;this.disc=disc;this.title=title;this.out=out;this.actor=actor;
            menu=(MusicMenu)actor.containerMenu;this.lease=lease;
        }
    }
    private static final Map<UUID, Upload> UPLOADS = new HashMap<>();
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CustomMusic verification"); t.setDaemon(true); return t;
    });
    public static Path root(ServerPlayer player) throws IOException {
        Path root = player.server.getWorldPath(LevelResource.ROOT).resolve("custommusic");
        Files.createDirectories(root); return root;
    }
    private static void reply(ServerPlayer player, Network.Packet p) { PacketDistributor.sendToPlayer(player, p); }
    private static void error(ServerPlayer p,String message){error(packet->reply(p,packet),message);}
    private static void error(Consumer<Network.Packet> send, String message) {
        send.accept(Network.packet(13, net.minecraft.core.BlockPos.ZERO, "", message.substring(0, Math.min(256, message.length())), 0, new byte[0]));
    }
    private static boolean origin(Upload u,ServerPlayer player){
        return !u.cancelled&&u.actor==player&&player.isAlive()&&!player.isSpectator()&&!player.hasDisconnected()
            &&player.containerMenu==u.menu&&player.level()==u.entity.getLevel()&&player.level().hasChunkAt(u.entity.getBlockPos())
            &&!u.entity.isRemoved()&&u.entity.stillValid(player)&&u.entity.getItem(0)==u.disc&&u.disc.is(CustomMusic.DISC.get());
    }
    private static boolean current(UUID user,Upload u){return UPLOADS.get(user)==u&&gate.live(u.lease,SharedPlayback.now());}
    private static void deletePart(Upload u){try{Files.deleteIfExists(u.path);}catch(IOException ignored){}}

    private static MusicEntity accessible(ServerPlayer player, Network.Packet p, boolean menu) {
        if (!player.level().hasChunkAt(p.pos()))return null;
        double distance=ru.custommusic.compat.MovingAudio.worldPosition(player.level(),player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(player.level(),p.pos()));
        if(distance>(menu?64:1024))return null;
        if (!(player.level().getBlockEntity(p.pos()) instanceof MusicEntity e)) return null;
        if (menu && (!(player.containerMenu instanceof MusicMenu m) || m.entity != e || !e.stillValid(player))) return null;
        return e;
    }
    public static void handle(ServerPlayer player, Network.Packet p) {handle(player,p,packet->reply(player,packet));}
    // Explicit reply sink permits native GameTests to exercise the same packet handler without a client connection.
    static void handle(ServerPlayer player, Network.Packet p,Consumer<Network.Packet> send) {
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
            if(p.kind()==7)return; // Retired wireless configuration: never mutate or acknowledge as a live route.
            UUID user = player.getUUID();
            if (p.kind() == 0) {
                MusicEntity e = accessible(player, p, true);
                if (e != null) e.action((int) p.offset(), (int) p.duration());
            } else if (p.kind() == 1) {
                MusicEntity e=accessible(player,p,true);
                if(e==null||(!e.writer()&&!e.radio())||!player.isAlive()||player.isSpectator()||player.hasDisconnected()){
                    error(send,Texts.mark("legacy.custommusic.m006"));return;
                }
                Upload previous=UPLOADS.get(user);
                if(previous!=null&&(previous.actor!=player||previous.lease.verifying())){error(send,Texts.mark("legacy.custommusic.m007"));return;}
                cancel(user);
                var lease=gate.reserve(user,e,SharedPlayback.now());
                if(lease==null){error(send,Texts.mark("legacy.custommusic.m007"));return;}
                Path path=null;OutputStream stream=null;
                try{
                    if(e.radio()&&e.getItem(0).isEmpty())e.setItem(0,new ItemStack(CustomMusic.DISC.get()));
                    if(!e.getItem(0).is(CustomMusic.DISC.get())){gate.release(lease);error(send,Texts.mark("legacy.custommusic.m006"));return;}
                    String id=UUID.randomUUID().toString();path=root(player).resolve(id+".part");
                    stream=Files.newOutputStream(path,StandardOpenOption.CREATE_NEW);
                    Upload u=new Upload(id,path,e,e.getItem(0),p.text(),stream,player,lease);UPLOADS.put(user,u);
                    send.accept(Network.packet(10,p.pos(),id,"",0,new byte[0]));
                }catch(Exception ex){
                    if(UPLOADS.get(user)!=null&&UPLOADS.get(user).lease==lease)cancel(user);
                    else{gate.release(lease);if(stream!=null){try{stream.close();}finally{Files.deleteIfExists(path);}}}
                    throw ex;
                }
            } else if (p.kind() == 2 || p.kind() == 3) {
                Upload u=UPLOADS.get(user);
                if(u==null||u.actor!=player||!u.id.equals(p.id())||u.lease.verifying())return;
                if(!current(user,u)||!origin(u,player)||accessible(player,p,true)!=u.entity){
                    cancel(user);error(send,Texts.mark("legacy.custommusic.m008"));return;
                }
                if(p.offset()!=u.lease.bytes()){cancel(user);error(send,Texts.mark("legacy.custommusic.m009"));return;}
                if(p.kind()==2){
                    if(p.bytes().length>Network.CHUNK||!gate.accept(u.lease,p.offset(),p.bytes().length,SharedPlayback.now())){
                        cancel(user);error(send,Texts.mark("legacy.custommusic.m016")+"MP3 ≤ 64 MiB");return;
                    }
                    u.out.write(p.bytes());send.accept(Network.packet(10,p.pos(),u.id,"",u.lease.bytes(),new byte[0]));
                }else{
                    if(p.bytes().length!=0||!gate.beginVerification(u.lease,p.offset(),SharedPlayback.now())){cancel(user);error(send,Texts.mark("legacy.custommusic.m009"));return;}
                    u.out.close();
                    u.worker=IO.submit(()->{
                        try{
                            if(u.cancelled)return;
                            long duration=Mp3.duration(u.path);
                            if(u.cancelled)return;
                            player.server.execute(()->{
                                if(UPLOADS.get(user)!=u||u.cancelled){deletePart(u);return;}
                                if(!current(user,u)||!origin(u,player)){
                                    cancel(user);if(!player.hasDisconnected())error(send,Texts.mark("legacy.custommusic.m010"));return;
                                }
                                Path finished=u.path.resolveSibling(u.id+".mp3");boolean moved=false;
                                try{
                                    Files.move(u.path,finished);moved=true;
                                    DiscData.write(u.disc,u.id,u.title,duration);u.entity.changed();
                                    if(u.entity.radio())u.entity.action(3,0);
                                    player.containerMenu.broadcastChanges();
                                    send.accept(Network.packet(12,p.pos(),u.id,Texts.mark("legacy.custommusic.m011"),duration,new byte[0]));
                                }catch(Exception ex){
                                    if(moved&&!u.id.equals(DiscData.id(u.disc)))try{Files.deleteIfExists(finished);}catch(IOException ignored){}
                                    error(send,Texts.mark("legacy.custommusic.m012"));
                                }finally{release(user,u);}
                            });
                        }catch(Exception ex){
                            deletePart(u);
                            player.server.execute(()->{
                                if(UPLOADS.get(user)!=u||u.cancelled)return;
                                release(user,u);
                                if(!player.hasDisconnected())error(send,Texts.mark("legacy.custommusic.m013")+ex.getClass().getSimpleName());
                            });
                        }finally{if(u.cancelled)deletePart(u);}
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
                    send.accept(new Network.Packet(11, p.pos(), p.id(), "", p.offset(), in.length(), data));
                }
            } else if (p.kind() == 5) { cancel(player); }
            else if(p.kind()==6) {
                MusicEntity e=accessible(player,p,true);
                if(e==null || !e.radio()) return;
                if(p.text().isEmpty()) {e.tuneRadio("","",875);return;}
                java.net.URI uri=java.net.URI.create(p.text());String host=uri.getHost();
                if(host==null || uri.getUserInfo()!=null || !("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                    || host.equalsIgnoreCase("localhost") || host.endsWith(".local") || host.equals("127.0.0.1") || host.equals("::1")) {error(send,ru.custommusic.Texts.mark("legacy.custommusic.m014"));return;}
                if(p.bytes().length>512) {error(send,ru.custommusic.Texts.mark("legacy.custommusic.m015"));return;}
                e.tuneRadio(uri.toString(),new String(p.bytes(),java.nio.charset.StandardCharsets.UTF_8),(int)Math.clamp(p.offset(),875,1080));
            }
        } catch (Exception ex) { cancel(player); error(send, ru.custommusic.Texts.mark("legacy.custommusic.m016") + ex.getClass().getSimpleName()); }
    }
    private static void release(UUID user,Upload u){
        if(UPLOADS.remove(user,u))gate.release(u.lease);
        try{u.out.close();}catch(IOException ignored){}deletePart(u);
    }
    private static void cancel(UUID user){
        Upload u=UPLOADS.get(user);if(u==null)return;
        u.cancelled=true;if(u.worker!=null)u.worker.cancel(true);release(user,u);
    }
    private static void cancel(ServerPlayer player){
        Upload u=UPLOADS.get(player.getUUID());if(u!=null&&u.actor==player)cancel(player.getUUID());
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event){
        if(event.getEntity() instanceof ServerPlayer player)cancel(player);
    }
    @SubscribeEvent public static void playerTick(PlayerTickEvent.Post event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var user=player.getUUID();Upload u=UPLOADS.get(user);
        if(u!=null&&u.actor==player&&(!current(user,u)||!origin(u,player))){
            cancel(user);if(!player.hasDisconnected())error(player,Texts.mark("legacy.custommusic.m017"));
        }
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event){
        for(UUID user:new ArrayList<>(UPLOADS.keySet()))cancel(user);
    }
}
