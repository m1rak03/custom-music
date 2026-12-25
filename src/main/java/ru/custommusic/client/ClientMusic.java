package ru.custommusic.client;

import ru.custommusic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import java.nio.file.*;
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;

@EventBusSubscriber(modid = CustomMusic.ID, value = Dist.CLIENT)
public final class ClientMusic {
    public static volatile String status = "";
    public static volatile boolean busy;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CustomMusic files"); t.setDaemon(true); return t;
    });
    private record SourceKey(String dimension, BlockPos pos,boolean personal) {}
    private static final PlaybackSessions<SourceKey, MusicSound> PLAYBACK = new PlaybackSessions<>(MusicSound::dispose);
    private static final Map<SourceKey, Long> RETRY_AFTER = new HashMap<>();
    private static final ExecutorService DOWNLOAD_IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "CustomMusic cache"); t.setDaemon(true); return t;
    });
    private static final Path CACHE = Minecraft.getInstance().gameDirectory.toPath().resolve("custommusic-cache");
    private static InputStream upload;
    private static Path temporary;
    private static long uploaded;
    private static long uploadSize;
    private static volatile int session;
    private static final Map<String, Download> DOWNLOADS = new HashMap<>();
    private static class Download {
        final String id;
        final int token = session;
        final String dimension = Minecraft.getInstance().level.dimension().location().toString();
        BlockPos pos;
        long offset, lastRequest;
        boolean writing;
        Download(String id, BlockPos pos) { this.id = id; this.pos = pos; }
    }
    private static int ticks;
    private static final List<MusicEntity> nearby = new ArrayList<>();
    private static final List<SpeakerEntity> speakers = new ArrayList<>();
    // A small handoff preference prevents rapid audio restarts when two transmitters overlap.
    // This is client-local and never changes the server's pairing or permissions.
    // Server packets describe the actual route, including sources outside the CLIENT's chunks.
    private record HeadsetSnapshot(BlockPos source, String track, String radioUrl, long position,
            int revision, WirelessSignalCodec.Route route, String dimension, long receivedAt) {
        String identity(){return source.asLong()+":"+track+":"+radioUrl+":"+revision;}
    }
    private static HeadsetSnapshot headsetSnapshot;
    private static WirelessHeadsetSound headsetVoice;
    private static String headsetVoiceKey="";
    private static long headsetRetryAfter;
    private static final long HEADSET_TIMEOUT_MS=3500;
    private static final long HEADSET_RETRY_MS=5000;

    private static void clearHeadsetVoice() {
        if (headsetVoice!=null) { headsetVoice.dispose(); headsetVoice=null; }
        headsetVoiceKey="";
    }
    // Personal output only: never stop or reconfigure the transmitter, speakers or another player.
    static void quietHeadphones() { headsetSnapshot=null; clearHeadsetVoice(); }
    private static void headsetSignal(Network.Packet packet) {
        if (packet.kind()==18) { headsetSnapshot=null; clearHeadsetVoice(); return; }
        try {
            var mc=Minecraft.getInstance();
            if(mc.level==null || mc.player==null || !HeadphonesClient.outputAllowed())return;
            var route=WirelessSignalCodec.decode(packet.bytes());
            UUID worn=HeadphonesItem.identifier(mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
            if(worn==null || !worn.equals(route.headsetId())) { headsetSnapshot=null; clearHeadsetVoice(); return; }
            if(packet.offset()<0 || packet.duration()<0 || packet.duration()>Integer.MAX_VALUE ||
                    packet.id().isEmpty() && packet.text().isEmpty() ||
                    !packet.text().isEmpty() && !LiveRadioStream.basicUrl(packet.text()))return;
            String dimension=mc.level.dimension().location().toString();
            String oldIdentity=headsetSnapshot==null?"":headsetSnapshot.identity();
            headsetSnapshot=new HeadsetSnapshot(packet.pos(),packet.id(),packet.text(),packet.offset(),
                    (int)packet.duration(),route,dimension,System.currentTimeMillis());
            if(!oldIdentity.equals(headsetSnapshot.identity()))headsetRetryAfter=0;
        } catch(IllegalArgumentException ignored) { headsetSnapshot=null; clearHeadsetVoice(); }
    }
    private static void updateHeadset(long now, String dimension) {
        var mc=Minecraft.getInstance();
        if(!HeadphonesClient.outputAllowed()){quietHeadphones();return;}
        var state=headsetSnapshot;
        UUID worn=mc.player==null?null:HeadphonesItem.identifier(mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));
        if (state==null || !state.dimension().equals(dimension) || now-state.receivedAt()>HEADSET_TIMEOUT_MS
                || !HeadphonesClient.carried() || !state.route().headsetId().equals(worn)
                || HeadphonesClient.playing() || HeadphonesClient.loading) {
            clearHeadsetVoice();
            if (state!=null && (now-state.receivedAt()>HEADSET_TIMEOUT_MS || !state.dimension().equals(dimension)
                    || !HeadphonesClient.carried() || !state.route().headsetId().equals(worn))) headsetSnapshot=null;
            return;
        }
        // The client only needs track metadata; missing remote chunks never gate playback.
        Path file=state.radioUrl().isEmpty()?CACHE.resolve(state.track()+".mp3"):null;
        if(file!=null && !Files.exists(file)) {
            clearHeadsetVoice();
            Download d=DOWNLOADS.get(state.track());
            if(d==null){d=new Download(state.track(),state.source());DOWNLOADS.put(state.track(),d);requestDownload(d);}
            else {d.pos=state.source();if(!d.writing && now-d.lastRequest>15000)requestDownload(d);}
            return;
        }
        if (mc.options.getSoundSourceVolume(SoundSource.MASTER)<=0 ||
                mc.options.getSoundSourceVolume(SoundSource.RECORDS)<=0) {clearHeadsetVoice();return;}
        String identity=state.identity();
        if (headsetVoice!=null && !identity.equals(headsetVoiceKey))clearHeadsetVoice();
        if(headsetVoice==null && now>=headsetRetryAfter &&
                outputCount()+HeadphonesClient.outputCount()+DesktopAudio.count()+VideoAudio.outputCount()<
                        MediaLimitsConfig.value(MediaLimitsConfig.OUTPUTS)) {
            headsetVoice=new WirelessHeadsetSound(file,state.radioUrl(),state.position(),
                    state.route().volume(),state.route().bass());
            headsetVoiceKey=identity;
            mc.getSoundManager().play(headsetVoice);
        }
        if(headsetVoice!=null) {
            headsetVoice.update(state.route().volume(),state.route().bass());
            if(!headsetVoice.error.isEmpty()){
                status=headsetVoice.error;clearHeadsetVoice();headsetRetryAfter=now+HEADSET_RETRY_MS;
            }else if(ticks%40==0 && !mc.getSoundManager().isActive(headsetVoice)){
                clearHeadsetVoice();headsetRetryAfter=now+1000;
            }
        }
    }
    private record Output(MusicEntity source,SpeakerEntity speaker,boolean personal) {}

    /** Only entries already playing on this client. No world scan, file lookup, playback start or remote metadata. */
    static Map<LocalMixState.Key,LocalMixState.Deck> localMixerDecks(){
        var mc=Minecraft.getInstance();var result=new LinkedHashMap<LocalMixState.Key,LocalMixState.Deck>();
        if(mc.isSameThread()&&mc.player!=null&&mc.level!=null)PLAYBACK.forEach(voice->{
            if(result.size()>=256||!mc.getSoundManager().isActive(voice))return;
            var deck=voice.djDeck();if(deck!=null)result.putIfAbsent(deck.key(),deck);
        });return result;
    }
    public static int outputCount(){return PLAYBACK.size()+PortablePlayerClient.count()+(headsetVoice==null?0:1);}
    /** Release the exact old channel before the existing preferred-media allocator attempts a replacement. */
    static void yieldSpeaker(SpeakerEntity speaker){
        var mc=Minecraft.getInstance();if(mc.level==null||speaker==null||speaker.getLevel()!=mc.level)return;
        PLAYBACK.removeIf(new SourceKey(mc.level.dimension().location().toString(),speaker.getBlockPos(),false),
            voice->voice.routesSpeaker(speaker));
    }
    public static void chooseFile(BlockPos pos) {
        if (busy) return;
        busy = true; status = ru.custommusic.Texts.tr("legacy.custommusic.m037");
        javax.swing.SwingUtilities.invokeLater(() -> {
            try {
                JFileChooser chooser = new JFileChooser();
                chooser.setDialogTitle(ru.custommusic.Texts.tr("legacy.custommusic.m038"));
                chooser.setFileFilter(new FileNameExtensionFilter("MP3", "mp3"));
                if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION)
                    prepare(pos, chooser.getSelectedFile().toPath(), false);
                else { busy = false; status = ru.custommusic.Texts.tr("legacy.custommusic.m039"); }
            } catch (Exception ex) { busy = false; status = ru.custommusic.Texts.tr("legacy.custommusic.m040"); }
        });
    }
    public static void fromText(BlockPos pos, String text) {
        fromText(pos,text,null);
    }
    public static void fromText(BlockPos pos, String text, String title) {
        if (busy) return;
        busy = true;
        int token = session;
        IO.execute(() -> {
            Path temp = null;
            try {
                String input = text.trim();
                if (input.startsWith("https://") || input.startsWith("http://")) {
                    status = ru.custommusic.Texts.tr("legacy.custommusic.m041");
                    URI uri = URI.create(input);
                    Files.createDirectories(CACHE);
                    temp = Files.createTempFile(CACHE, "import-", ".mp3");
                    HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).followRedirects(HttpClient.Redirect.NORMAL).build();
                    HttpResponse<InputStream> response = http.send(HttpRequest.newBuilder(uri).timeout(Duration.ofHours(24)).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
                    try (InputStream in = response.body(); OutputStream out = Files.newOutputStream(temp)) {
                        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
                        byte[] buffer = new byte[65536]; int n; long count = 0;
                        while ((n = in.read(buffer)) != -1) {
                            if (token != session) throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m042"));
                            out.write(buffer, 0, n); count += n; status = ru.custommusic.Texts.tr("legacy.custommusic.m043") + count / 1048576 + ru.custommusic.Texts.tr("legacy.custommusic.m044");
                        }
                    }
                    prepareNow(pos, temp, true, token, title);
                } else prepareNow(pos, Path.of(input.replaceAll("^\"|\"$", "")), false, token);
            } catch (Exception ex) {
                if (temp != null) try { Files.deleteIfExists(temp); } catch (IOException ignored) {}
                fail(ru.custommusic.Texts.tr("legacy.custommusic.m045") + ex.getMessage());
            }
        });
    }
    private static void prepare(BlockPos pos, Path path, boolean temp) {
        int token = session;
        IO.execute(() -> {
            try { prepareNow(pos, path, temp, token); }
            catch (Exception ex) { fail(ru.custommusic.Texts.tr("legacy.custommusic.m016") + ex.getMessage()); }
        });
    }
    private static void prepareNow(BlockPos pos, Path path, boolean temp, int token) throws Exception {
        prepareNow(pos,path,temp,token,null);
    }
    private static void prepareNow(BlockPos pos, Path path, boolean temp, int token, String title) throws Exception {
        status = ru.custommusic.Texts.tr("legacy.custommusic.m046");
        if (!Files.isRegularFile(path)) throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m047"));
        Mp3.duration(path);
        if (token != session) { if (temp) Files.deleteIfExists(path); return; }
        closeUpload();
        upload = new BufferedInputStream(Files.newInputStream(path)); temporary = temp ? path : null;
        uploaded = 0; uploadSize = Files.size(path);
        String name = title!=null && !title.isBlank() ? title : temp ? ru.custommusic.Texts.tr("legacy.custommusic.m048") : path.getFileName().toString();
        name = name.substring(0, Math.min(128, name.length()));
        Network.Packet packet = Network.packet(1, pos, "", name, 0, new byte[0]);
        sendOnMain(packet, token);
    }
    private static void sendOnMain(Network.Packet packet, int token) {
        Minecraft.getInstance().execute(() -> {
            if (token == session && Minecraft.getInstance().getConnection() != null) Network.send(packet);
        });
    }
    public static void receive(Network.Packet p) {
        if (p.kind()==17 || p.kind()==18) { headsetSignal(p); return; }
        int token = session;
        if (p.kind() == 10) IO.execute(() -> {
            try {
                if (token != session || upload == null) return;
                if (p.offset() != uploaded) throw new IOException(ru.custommusic.Texts.tr("legacy.custommusic.m049"));
                byte[] data = upload.readNBytes(Network.CHUNK);
                Network.Packet next = Network.packet(data.length == 0 ? 3 : 2, p.pos(), p.id(), "", uploaded, data);
                uploaded += data.length;
                status = data.length == 0 ? ru.custommusic.Texts.tr("legacy.custommusic.m050") : ru.custommusic.Texts.tr("legacy.custommusic.m051") + uploaded / 1048576 + " / " + uploadSize / 1048576 + ru.custommusic.Texts.tr("legacy.custommusic.m044");
                sendOnMain(next, token);
            } catch (Exception ex) { fail(ru.custommusic.Texts.tr("legacy.custommusic.m052") + ex.getMessage()); }
        });
        else if (p.kind() == 12 || p.kind() == 13) {
            status = ru.custommusic.Texts.resolve(p.text()); busy = false; IO.execute(ClientMusic::closeUpload);
        } else if (p.kind() == 11) {
            Download download = DOWNLOADS.get(p.id());
            if (download == null || download.writing || p.offset() != download.offset || download.token != session) return;
            download.writing = true;
            DOWNLOAD_IO.execute(() -> {
                try {
                    Files.createDirectories(CACHE);
                    Path part = CACHE.resolve(download.id + ".part");
                    if (download.token != session) return;
                    try (RandomAccessFile out = new RandomAccessFile(part.toFile(), "rw")) {
                        if (p.offset() == 0) out.setLength(0);
                        out.seek(p.offset()); out.write(p.bytes());
                    }
                    boolean complete = p.offset() + p.bytes().length >= p.duration();
                    if (complete) Files.move(part, CACHE.resolve(download.id + ".mp3"), StandardCopyOption.REPLACE_EXISTING);
                    Minecraft.getInstance().execute(() -> {
                        if (DOWNLOADS.get(download.id) != download || download.token != session) return;
                        download.offset += p.bytes().length; download.writing = false;
                        if (complete) { DOWNLOADS.remove(download.id); if (!busy) status = ""; }
                        else requestDownload(download);
                    });
                } catch (IOException ex) {
                    Minecraft.getInstance().execute(() -> { DOWNLOADS.remove(download.id, download); status = ru.custommusic.Texts.tr("legacy.custommusic.m053"); });
                }
            });
        }
    }
    private static void fail(String message) {
        status = ru.custommusic.Texts.resolve(message); busy = false; closeUpload();
        sendOnMain(Network.packet(5, BlockPos.ZERO, "", "", 0, new byte[0]), session);
    }
    private static void closeUpload() {
        try { if (upload != null) upload.close(); if (temporary != null) Files.deleteIfExists(temporary); } catch (IOException ignored) {}
        upload = null; temporary = null;
    }
    public static void cancelUpload() {
        session++; busy = false; DOWNLOADS.clear();
        IO.execute(ClientMusic::closeUpload);
        if (Minecraft.getInstance().getConnection() != null) Network.send(Network.packet(5, BlockPos.ZERO, "", "", 0, new byte[0]));
    }
    private static void requestDownload(Download d) {
        if (d.token != session || Minecraft.getInstance().level == null
                || !d.dimension.equals(Minecraft.getInstance().level.dimension().location().toString())) return;
        d.lastRequest = System.currentTimeMillis();
        Network.send(Network.packet(4, d.pos, d.id, "", d.offset, new byte[0]));
        if (!busy) status = ru.custommusic.Texts.tr("legacy.custommusic.m054") + DOWNLOADS.size();
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var listener=ru.custommusic.compat.MovingAudio.worldPosition(mc.level,mc.player.position());
        if (++ticks % 10 == 0) {
            nearby.clear(); speakers.clear();
            for(var speaker:MediaClientIndex.speakers())if(!speaker.isRemoved()&&speaker.equipment().emits())speakers.add(speaker);
            for(var source:MediaClientIndex.music())if(!source.isRemoved()&&!source.writer()&&source.playing&&listener.distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(mc.level,source.getBlockPos()))<32*32)nearby.add(source);
            for(var speaker:ru.custommusic.compat.MovingAudio.loadedSpeakers(mc.level))if(speaker.equipment().emits()&&!speakers.contains(speaker))speakers.add(speaker);
            for(var entity:ru.custommusic.compat.MovingAudio.loadedMusic(mc.level))
                if(!entity.writer() && entity.playing && !nearby.contains(entity)
                    && listener.distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(mc.level,entity.getBlockPos()))<32*32) nearby.add(entity);
        }
        if (mc.isPaused()) return; // Minecraft pauses/unpauses its own channels.
        Set<SourceKey> audible = new HashSet<>();
        String dimension = mc.level.dimension().location().toString();
        long now = System.currentTimeMillis();
        List<Output> outputs=new ArrayList<>();
        for(MusicEntity entity:nearby)if(entity.volumePercent>0)outputs.add(new Output(entity,null,false));
        for(SpeakerEntity speaker:speakers)if(!speaker.isRemoved()&&speaker.enabled&&speaker.volumePercent>0){MusicEntity source=speaker.sourceEntity();if(source!=null&&source.playing&&!SpeakerMediaClaims.mediaWins(speaker.prefersMediaRoute(),true,DesktopAudio.hasClaim(speaker)||VideoAudio.hasClaim(speaker))){
            // An unranked legacy source can resume before the next PCM worker refresh. Stop the old
            // positional media voice for this output only, not the decoder or any other listener.
            DesktopAudio.yieldSpeaker(speaker);VideoAudio.yieldSpeaker(speaker);outputs.add(new Output(source,speaker,false));
        }}
        // Server-authoritative headset playback is handled by updateHeadset below.
        // It does not need a MusicEntity or WirelessEntity loaded on the client.
        // Reserve the headset's channel before allocating positional world outputs.
        // Otherwise a busy cinema/speaker installation could starve a valid wireless route.
        var headsetRoute=headsetSnapshot;
        boolean reserveHeadset=HeadphonesClient.outputAllowed() && headsetRoute!=null && headsetRoute.dimension().equals(dimension)
                && now-headsetRoute.receivedAt()<=HEADSET_TIMEOUT_MS && HeadphonesClient.carried()
                && !HeadphonesClient.playing() && !HeadphonesClient.loading
                && (headsetRoute.radioUrl().length()>0 || Files.exists(CACHE.resolve(headsetRoute.track()+".mp3")));
        outputs.sort(java.util.Comparator.comparingDouble(o->o.personal()?-1:listener.distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(mc.level,o.speaker()==null?o.source().getBlockPos():o.speaker().getBlockPos()))));int budget=Math.max(0,MediaLimitsConfig.value(MediaLimitsConfig.OUTPUTS)-PortablePlayerClient.count()-VideoAudio.outputCount()-DesktopAudio.count()-HeadphonesClient.outputCount()-(reserveHeadset?1:0));if(outputs.size()>budget)outputs.subList(budget,outputs.size()).clear();
        MusicSound.mixNormalizer=1;
        PLAYBACK.forEach(MusicSound::updateMix);
        mc.getSoundManager().updateSourceVolume(SoundSource.RECORDS,mc.options.getSoundSourceVolume(SoundSource.RECORDS));
        for (Output output : outputs) {
            MusicEntity entity=output.source();SpeakerEntity speaker=output.speaker();boolean personal=output.personal();
            BlockPos outputPos=speaker==null?entity.getBlockPos():speaker.getBlockPos();int range=speaker==null?32:speaker.soundRange;
            if (entity.isRemoved() || entity.getLevel() != mc.level || !entity.playing
                    || (!personal&&listener.distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(mc.level,outputPos)) >= range * range)) continue;
            String id = entity.liveRadio()?"radio:"+entity.radioUrl:DiscData.id(entity.getItem(entity.selected));
            if (id.isEmpty()) continue;
            Path file = entity.liveRadio()?null:CACHE.resolve(id + ".mp3");
            if (!entity.liveRadio() && !Files.exists(file)) {
                Download d = DOWNLOADS.get(id);
                if (d == null) {
                    d = new Download(id, outputPos); DOWNLOADS.put(id, d); requestDownload(d);
                } else {
                    d.pos = outputPos;
                    if (!d.writing && now - d.lastRequest > 15000) requestDownload(d);
                }
                continue;
            }
            if (mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0
                    || mc.options.getSoundSourceVolume(SoundSource.RECORDS) <= 0) continue;
            SourceKey key = new SourceKey(dimension, outputPos,personal);
            if (now < RETRY_AFTER.getOrDefault(key, 0L)) continue;
            audible.add(key);
            MusicSound voice = PLAYBACK.ensure(key, id+"@"+entity.getBlockPos().asLong(), entity.revision, () -> {
                MusicSound sound = new MusicSound(entity, file, speaker, personal);
                mc.getSoundManager().play(sound); return sound;
            });
            voice.updateMix();
            if (!voice.error.isEmpty()) {
                status = voice.error; PLAYBACK.remove(key); RETRY_AFTER.put(key, now + 5000);
            } else if (ticks % 40 == 0 && !mc.getSoundManager().isActive(voice)) {
                // Recover after resource reload, device change, or a temporarily exhausted channel pool.
                PLAYBACK.remove(key); RETRY_AFTER.put(key, now + 1000);
            }
        }
        PLAYBACK.retain(audible);
        updateHeadset(now, dimension);
        DOWNLOADS.values().removeIf(d -> !d.dimension.equals(dimension)
            || (!d.writing && now - d.lastRequest > 30000));
        RETRY_AFTER.entrySet().removeIf(e -> now - e.getValue() > 30000);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        session++; headsetSnapshot=null; clearHeadsetVoice(); headsetRetryAfter=0; PLAYBACK.clear(); RETRY_AFTER.clear(); nearby.clear(); speakers.clear(); MusicSound.clearStreams(); DOWNLOADS.clear(); busy = false; status = "";
        IO.execute(ClientMusic::closeUpload);
    }
}
