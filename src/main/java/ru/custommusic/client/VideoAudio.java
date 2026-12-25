package ru.custommusic.client;
import ru.custommusic.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.client.sounds.*;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.valueproviders.ConstantFloat;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** PCM supplied by the one video element, then spatialised by independent Minecraft/OpenAL outputs. */
public final class VideoAudio {
 private static final SpeakerMediaClaims<UUID,SpeakerEntity> claims=new SpeakerMediaClaims<>();
 static boolean hasClaim(SpeakerEntity speaker){return claims.ready(speaker,DesktopAudio.route(speaker));}
 static void yieldSpeaker(SpeakerEntity s){claims.withdraw(s);for(var rows:VOICES.values()){
  var voice=rows.get(s.getBlockPos());if(voice!=null&&voice.speaker==s){rows.remove(s.getBlockPos());voice.dispose();}
 }}
 private static final Map<UUID,Map<BlockPos,Voice>> VOICES=new HashMap<>();
 public static boolean update(VideoSessions.Session session){var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null){close(session);return false;}if(DesktopRelayClient.isPublishing(session.outputId())){close(session);return true;}if(session.shared){
  var state=SharedVideoClient.state(session.id);
  if(state!=null&&state.muted()||mc.level.getBlockEntity(session.pos) instanceof DisplayEntity d&&d.isCinemaMirror()){close(session);session.pcm.reset();return false;}
 }if(session.shared&&session.sharedAudioFallback){close(session);return true;}var voices=VOICES.get(session.id);List<SpeakerEntity> speakers=new ArrayList<>();boolean desktopRouted=false;
  for(var s:MediaClientIndex.speakers())if(!s.isRemoved()&&s.equipment().emits()&&s.enabled&&s.volumePercent>0&&DesktopAudio.route(s)!=null&&session.outputId().equals(s.mediaComputerId)&&session.pos.equals(s.mediaComputer)){
   if(DesktopAudio.hasClaim(s)){desktopRouted=true;continue;}
   if(SpeakerMediaClaims.mediaWins(s.prefersMediaRoute(),s.sourceEntity()!=null&&s.sourceEntity().playing,true))speakers.add(s);
  }

  if(session.shared){var state=SharedVideoClient.state(session.id);if(state!=null&&state.mode()!=SharedPlayback.PLAYING){close(session);session.pcm.reset();return desktopRouted||session.television||session.shared||!speakers.isEmpty();}}
  if(!session.pcm.active()){close(session);session.pcm.reclaimIdle();return desktopRouted||session.television||session.shared||!speakers.isEmpty();}
  var candidates=new IdentityHashMap<SpeakerEntity,SpeakerMediaClaims.Route>();
  for(var s:speakers)if(s.getBlockPos().distToCenterSqr(mc.player.position())<s.soundRange*(double)s.soundRange)candidates.put(s,DesktopAudio.route(s));
  claims.replace(session.id,candidates,session.pcm::active);
  for(var s:candidates.keySet())if(s.prefersMediaRoute())ClientMusic.yieldSpeaker(s);
  if(voices==null)voices=VOICES.computeIfAbsent(session.id,k->new HashMap<>());
  Set<BlockPos> retained=new HashSet<>();
  
  for(var s:speakers)if(s.getBlockPos().distToCenterSqr(mc.player.position())<s.soundRange*(double)s.soundRange){var p=s.getBlockPos();retained.add(p);Voice voice=voices.get(p);if(voice==null||voice.speaker!=s||voice.session!=session||!mc.getSoundManager().isActive(voice)){if(voice!=null)voice.dispose();if(VOICES.values().stream().mapToInt(Map::size).sum()+DesktopAudio.count()+ClientMusic.outputCount()+HeadphonesClient.outputCount()>=MediaLimitsConfig.value(MediaLimitsConfig.OUTPUTS))continue;voice=new Voice(session,s);voices.put(p,voice);mc.getSoundManager().play(voice);}}
  for(var p:List.copyOf(voices.keySet()))if(!retained.contains(p))voices.remove(p).dispose();
  double total=0;
  for(var v:voices.values())total+=v.gain();
  float scale=SpeakerMix.scale(total);
  for(var v:voices.values())v.mixScale=scale;
  return desktopRouted||session.television||session.shared||!speakers.isEmpty();
 }
 public static int outputCount(){return VOICES.values().stream().mapToInt(Map::size).sum();}
 public static int voices(UUID id){return VOICES.getOrDefault(id,Map.of()).size();}
 public static void close(VideoSessions.Session s){claims.clear(s.id);var voices=VOICES.remove(s.id);if(voices!=null)voices.values().forEach(Voice::dispose);}
 private static final class Voice extends AbstractTickableSoundInstance {
  private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"disc_stream");
  final VideoSessions.Session session;final SpeakerEntity speaker;boolean closed;float mixScale=1;private volatile AcousticZoneProfile.Offsets acousticOffsets=AcousticZoneProfile.ZERO;
  Voice(VideoSessions.Session s,SpeakerEntity speaker){super(SoundEvent.createVariableRangeEvent(ID),SoundSource.RECORDS,SoundInstance.createUnseededRandom());session=s;this.speaker=speaker;attenuation=Attenuation.NONE;tick();}
  public WeighedSoundEvents resolve(SoundManager manager){sound=new Sound(ID,ConstantFloat.of(1),ConstantFloat.of(1),1,Sound.Type.FILE,true,false,256);var result=new WeighedSoundEvents(ID,null);result.addSound(sound);return result;}
  public boolean canStartSilent(){return true;}
  public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library,Sound sound,boolean looping){AudioStream stream=session.pcm.reader(()->speaker.mediaRole);return CompletableFuture.completedFuture(new EqualizedStream(stream,()->LocalZoneAudio.apply(new EqualizedStream.Settings(speaker.bassDb,speaker.midDb,speaker.trebleDb,speaker.equipment()==AudioEquipment.SUB,speaker.cutoff),acousticOffsets)));}
  public void tick(){if(closed||!claims.owns(session.id,speaker,DesktopAudio.route(speaker))){stop();return;}var mc=Minecraft.getInstance();var p=ru.custommusic.compat.MovingAudio.worldPosition(speaker.getLevel(),speaker.getBlockPos());x=p.x;y=p.y;z=p.z;acousticOffsets=LocalZoneAudio.offsetsFor(speaker);volume=session.viewerVolume*mixScale*gain()*LocalZoneAudio.gain(speaker)*AnnouncementDuckingClient.gain(speaker,session.outputId(),false)*LocalPlaybackGain.roomGain(false);}
  float gain(){
   var mc=Minecraft.getInstance();
   return mc.player==null?0:SpeakerMix.gain(Math.sqrt(mc.player.distanceToSqr(x,y,z)),speaker.soundRange,speaker.volumePercent);
  }
  void dispose(){closed=true;stop();Minecraft.getInstance().getSoundManager().stop(this);}
 }
}
