package ru.custommusic.client;
import ru.custommusic.*;import java.util.*;import java.util.concurrent.*;import net.minecraft.client.Minecraft;import net.minecraft.client.resources.sounds.*;import net.minecraft.client.sounds.*;import net.minecraft.core.BlockPos;import net.minecraft.resources.ResourceLocation;import net.minecraft.sounds.*;import net.minecraft.util.valueproviders.ConstantFloat;
/** Shared PCM outputs; no MP3/video decoder per speaker. */
public final class DesktopAudio {
 private static final Map<UUID,Map<BlockPos,Voice>> voices=new HashMap<>();public static int count(){return voices.values().stream().mapToInt(Map::size).sum();}
 public static int voices(UUID id){return voices.getOrDefault(id,java.util.Map.of()).size();}
 public static void close(UUID id){var old=voices.remove(id);if(old!=null)old.values().forEach(Voice::dispose);}
 public static void update(UUID id,BlockPos computer,BlockPos screen,UUID screenId,VideoPcm pcm){
  mix(id,pcm,false);
 }
 public static void wall(UUID id,BlockPos at,VideoPcm pcm){
  mix(id,pcm,true);
 }
 private static void mix(UUID id, VideoPcm pcm, boolean wall){
  var mc=Minecraft.getInstance();
  if(mc.level==null||mc.player==null||!pcm.active()){close(id);pcm.reclaimIdle();return;}
  var displays=new HashSet<UUID>();
  if(!wall)for(var d:MediaClientIndex.displays()){
   if(d.enabled&&d.presentedApp>=0&&id.equals(d.computerId)&&"connected".equals(d.route)
       &&!d.hasSharedVideo()&&d.canView(mc.player))displays.add(d.id);
  }
  var wanted=new HashMap<BlockPos,SpeakerEntity>();
  for(var s:MediaClientIndex.speakers()){
   if(s.isRemoved()||!s.enabled||!s.equipment().emits()||s.volumePercent<=0)continue;
   if(!id.equals(s.mediaComputerId)&&!displays.contains(s.mediaComputerId))continue;
   if(wall&&!"connected".equals(s.mediaState))continue;
   var other=s.prefersMediaRoute()?null:s.sourceEntity();
   if(other!=null&&other.playing)continue;
   var at=s.getBlockPos();
   var pos=ru.custommusic.compat.MovingAudio.worldPosition(mc.level,at);
   if(mc.player.position().distanceToSqr(pos)<s.soundRange*(double)s.soundRange)wanted.put(at,s);
  }
  var map=voices.computeIfAbsent(id,k->new HashMap<>());
  for(var pos:List.copyOf(map.keySet())){
   var voice=map.get(pos);
   if(wanted.get(pos)!=voice.speaker||voice.pcm!=pcm||!mc.getSoundManager().isActive(voice))
    map.remove(pos).dispose();
  }
  for(var row:wanted.entrySet()){
   if(map.containsKey(row.getKey()))continue;
   if(count()+ClientMusic.outputCount()+VideoAudio.outputCount()+HeadphonesClient.outputCount()>=MediaLimitsConfig.value(MediaLimitsConfig.OUTPUTS))break;
   var voice=new Voice(id,row.getKey(),row.getValue(),pcm);
   map.put(row.getKey(),voice);
   mc.getSoundManager().play(voice);
  }
  double total=0;
  for(var voice:map.values())total+=voice.gain();
  float scale=SpeakerMix.scale(total);
  for(var voice:map.values())voice.mixScale=scale;
 }
 private static final class Voice extends AbstractTickableSoundInstance {final UUID sourceId;final BlockPos at;final SpeakerEntity speaker;final VideoPcm pcm;boolean closed;float mixScale=1;private volatile AcousticZoneProfile.Offsets acousticOffsets=AcousticZoneProfile.ZERO;static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"disc_stream");Voice(UUID sourceId,BlockPos p,SpeakerEntity s,VideoPcm pcm){super(SoundEvent.createVariableRangeEvent(ID),SoundSource.RECORDS,SoundInstance.createUnseededRandom());this.sourceId=sourceId;at=p;speaker=s;this.pcm=pcm;attenuation=Attenuation.NONE;tick();}public boolean canStartSilent(){return true;}public WeighedSoundEvents resolve(SoundManager m){sound=new Sound(ID,ConstantFloat.of(1),ConstantFloat.of(1),1,Sound.Type.FILE,true,false,256);var result=new WeighedSoundEvents(ID,null);result.addSound(sound);return result;}public CompletableFuture<AudioStream> getStream(SoundBufferLibrary b,Sound s,boolean loop){return CompletableFuture.completedFuture(new EqualizedStream(pcm.reader(()->speaker==null?AudioChannelRole.MIX:speaker.mediaRole),()->LocalZoneAudio.apply(new EqualizedStream.Settings(speaker==null?0:speaker.bassDb,speaker==null?0:speaker.midDb,speaker==null?0:speaker.trebleDb,speaker!=null&&speaker.equipment()==AudioEquipment.SUB,speaker==null?120:speaker.cutoff),acousticOffsets)));}public void tick(){var mc=Minecraft.getInstance();if(closed||!pcm.active()||speaker!=null&&(speaker.isRemoved()||!speaker.enabled)){stop();return;}var pos=ru.custommusic.compat.MovingAudio.worldPosition(mc.level,at);x=pos.x;y=pos.y;z=pos.z;acousticOffsets=speaker==null?AcousticZoneProfile.ZERO:LocalZoneAudio.offsetsFor(speaker);volume=mixScale*gain()*(speaker==null?1:LocalZoneAudio.gain(speaker))*AnnouncementDuckingClient.gain(speaker,sourceId,false)*LocalPlaybackGain.roomGain(false);}
  float gain(){
   var mc=Minecraft.getInstance();
   return mc.player==null?0:SpeakerMix.gain(Math.sqrt(mc.player.distanceToSqr(x,y,z)),speaker.soundRange,speaker.volumePercent);
  }
  void dispose(){closed=true;stop();Minecraft.getInstance().getSoundManager().stop(this);}}
}
