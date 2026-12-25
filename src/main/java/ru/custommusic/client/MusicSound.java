package ru.custommusic.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.client.sounds.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.valueproviders.ConstantFloat;
import ru.custommusic.*;
import java.nio.file.Path;
import java.util.concurrent.*;

/** Each block owns a distinct sound instance and OpenAL streaming channel. */
public final class MusicSound extends AbstractTickableSoundInstance {
    private static final org.slf4j.Logger LOGGER = com.mojang.logging.LogUtils.getLogger();
    private static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(CustomMusic.ID, "disc_stream");
    private final MusicEntity entity;
    private final Path file;
    private final SpeakerEntity speaker;private final boolean personal;
    private record StreamKey(String dimension,net.minecraft.core.BlockPos source,int revision,String track){}
    private static final SharedAudioStreams<StreamKey> STREAMS=new SharedAudioStreams<>();
    private final StreamKey streamKey;
    private final LocalMixState.Key localDeck;
    private LocalMixState.Key djKey(){
        return localDeck!=null&&!cancelled&&!isStopped()&&stream!=null&&error.isEmpty()&&entity.getLevel()==Minecraft.getInstance().level&&
            !entity.isRemoved()&&entity.playing&&entity.revision==revision&&trackId.equals(DiscData.id(entity.getItem(entity.selected)))&&
            (speaker==null||!speaker.isRemoved()&&speaker.enabled&&speaker.sourceEntity()==entity)?localDeck:null;
    }
    LocalMixState.Deck djDeck(){
        var key=djKey();if(key==null)return null;
        var title=new StringBuilder();DiscData.title(entity.getItem(entity.selected)).codePoints()
            .filter(c->!Character.isISOControl(c)&&Character.getType(c)!=Character.FORMAT).limit(80).forEach(title::appendCodePoint);
        return new LocalMixState.Deck(key,title.toString());
    }
    boolean routesSpeaker(SpeakerEntity candidate){return !personal&&candidate!=null&&speaker==candidate;}
    public static void clearStreams(){STREAMS.clear();}
    private final long position;
    public final String trackId;
    public final int revision;
    private volatile boolean cancelled;
    public static volatile double mixNormalizer=1;
    private volatile EqualizedStream.Settings eqSettings=new EqualizedStream.Settings(0,0,0,false,120);
    private volatile int bass;
    private volatile AudioStream stream;
    private final String radioUrl;
    public volatile String error = "";
    public MusicSound(MusicEntity entity, Path file) { this(entity,file,null); }
    public MusicSound(MusicEntity entity, Path file, SpeakerEntity speaker){this(entity,file,speaker,false);}
    public MusicSound(MusicEntity entity, Path file, SpeakerEntity speaker,boolean personal) {
        super(SoundEvent.createVariableRangeEvent(ID), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.entity = entity; this.file = file; this.speaker=speaker;this.personal=personal; this.position = entity.position();
        this.radioUrl=entity.liveRadio()?entity.radioUrl:"";
        this.trackId = radioUrl.isEmpty()?DiscData.id(entity.getItem(entity.selected)):"radio:"+radioUrl; this.revision = entity.revision;
        localDeck=!personal&&file!=null&&radioUrl.isEmpty()&&!trackId.isEmpty()?new LocalMixState.Key(entity.remotePlacementId(),revision,trackId):null;
        streamKey=new StreamKey(entity.getLevel().dimension().location().toString(),entity.getBlockPos(),revision,trackId);
        x = entity.getBlockPos().getX() + .5; y = entity.getBlockPos().getY() + .5; z = entity.getBlockPos().getZ() + .5;
        relative = personal; attenuation = Attenuation.NONE; looping = false;
        updateMix();
    }
    @Override public WeighedSoundEvents resolve(SoundManager manager) {
        sound = new Sound(ID, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, 256);
        WeighedSoundEvents events = new WeighedSoundEvents(ID, null);
        events.addSound(sound); return events;
    }
    public void updateMix() {
        String sharedError=STREAMS.error(streamKey);if(!sharedError.isBlank())error=ru.custommusic.Texts.resolve(sharedError);
        volume = (speaker==null?entity.volumePercent:speaker.volumePercent) / 100f; bass = entity.bassDb;
                var baseSettings=new EqualizedStream.Settings(Math.clamp(bass+(speaker==null?0:speaker.bassDb),-12,12),speaker==null?0:speaker.midDb,speaker==null?0:speaker.trebleDb,speaker!=null&&speaker.equipment()==AudioEquipment.SUB,speaker==null?120:speaker.cutoff);
                eqSettings=!personal&&speaker!=null?LocalZoneAudio.apply(baseSettings,LocalZoneAudio.offsetsFor(speaker)):baseSettings;
        var position=ru.custommusic.compat.MovingAudio.worldPosition(entity.getLevel(),speaker==null?entity.getBlockPos():speaker.getBlockPos());
        x=position.x; y=position.y; z=position.z;
        var mc=Minecraft.getInstance();double distance=mc.player==null?0:ru.custommusic.compat.MovingAudio.worldPosition(entity.getLevel(),mc.player.position()).distanceTo(position);
        int radius=speaker==null?32:speaker.soundRange;volume*= (float)(personal?1:speaker==null?Math.clamp(1-distance/Math.max(1,radius),0,1):Math.pow(Math.clamp(1-distance/Math.max(1,radius),0,1),.70)*1.30)*(float)(personal?1:mixNormalizer);if(personal)volume*=HeadphonesClient.volume/100f;volume=Math.min(1f,volume);if(!personal&&speaker!=null)volume*=LocalZoneAudio.gain(speaker)*AnnouncementDuckingClient.gain(speaker,null,personal);
        volume*=LocalPlaybackGain.sourceGain(djKey(),personal);
    }
    @Override public boolean canStartSilent() { return true; }
    @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
        return CompletableFuture.<AudioStream>supplyAsync(() -> {
            try {
                AudioStream opened = STREAMS.acquire(streamKey,0,(gain,closed)->radioUrl.isEmpty()?new Mp3AudioStream(file, position, gain, closed):LiveRadioStream.open(radioUrl,gain,closed));
                opened=new EqualizedStream(opened,()->eqSettings);
                stream = opened;
                if (cancelled) opened.close();
                return opened;
            } catch (Exception | LinkageError ex) {
                LOGGER.error("Unable to open MP3 stream {}", file, ex);
                if (!cancelled) error = ru.custommusic.Texts.tr("legacy.custommusic.m173") + ex.getClass().getSimpleName();
                // Complete normally with an empty stream so the allocated channel is released.
                return new AudioStream() {
                    public javax.sound.sampled.AudioFormat getFormat() { return new javax.sound.sampled.AudioFormat(44100, 16, 1, true, false); }
                    public java.nio.ByteBuffer read(int size) { return null; }
                    public void close() {}
                };
            }
        }, net.minecraft.Util.nonCriticalIoPool());
    }
    @Override public void tick() {
        if (cancelled || personal&&!HeadphonesClient.carried() || entity.isRemoved() || !entity.playing || entity.revision != revision || speaker!=null&&(speaker.isRemoved()||!speaker.enabled||speaker.sourceEntity()!=entity)) stop();
        else updateMix();
    }
    public void dispose() {
        cancelled = true; stop();
        Minecraft.getInstance().getSoundManager().stop(this);
        // Also close an asynchronously prepared stream if its channel was removed before attachment.
        AudioStream opened = stream;
        if (opened != null) try { opened.close(); } catch (java.io.IOException ignored) {}
    }
}
