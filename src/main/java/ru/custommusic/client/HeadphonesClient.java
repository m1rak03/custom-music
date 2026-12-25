package ru.custommusic.client;
import ru.custommusic.*;import java.nio.file.*;import java.util.concurrent.*;
import net.minecraft.client.Minecraft;import net.minecraft.client.resources.sounds.*;import net.minecraft.client.sounds.*;import net.minecraft.resources.ResourceLocation;import net.minecraft.sounds.*;import net.minecraft.util.valueproviders.ConstantFloat;
import net.neoforged.api.distmarker.Dist;import net.neoforged.bus.api.SubscribeEvent;import net.neoforged.fml.common.EventBusSubscriber;import net.neoforged.neoforge.client.event.*;
/** Explicit local file selection. Personal audio never enters a game/network upload packet. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class HeadphonesClient {
 private static Path file;private static long duration,position,anchor;private static int generation;private static Voice voice;public static int volume=80;public static volatile int bass;public static String error="";public static boolean loading;
 public static String title(){return file==null?"":file.getFileName().toString();}public static long duration(){return duration;}public static long position(){return Math.min(duration,position+(voice==null?0:Math.max(0,SharedPlayback.now()-anchor)));}public static boolean playing(){return voice!=null;}public static int outputCount(){return voice==null?0:1;}
 public static boolean carried(){var mc=Minecraft.getInstance();return mc.player!=null&&mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).is(CustomMusic.HEADPHONES.get());}
 public static String pairingId(){var mc=Minecraft.getInstance();if(!carried())return "";var id=HeadphonesItem.identifier(mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD));return id==null?"":id.toString();}
 private static java.util.UUID profileOwner;
 private static HeadphoneProfiles profileBook;
 static void applyProfile(HeadphoneProfiles.Entry row){volume=row.volume();bass=row.bass();}
 static HeadphoneProfiles profiles(){
  var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||!carried())return null;
  var owner=mc.player.getUUID();
  if(!owner.equals(profileOwner)){
   profileOwner=owner;
   profileBook=new HeadphoneProfiles(mc.gameDirectory.toPath().resolve("config/custommusic/headphone-profiles").resolve(owner+".json"));
   volume=80;bass=0;
   var last=profileBook.active();if(last!=null)applyProfile(last);
  }
  return profileBook;
 }
 private static final HeadphoneSleepTimer TIMER=new HeadphoneSleepTimer();
 static HeadphoneSleepTimer.Scope scope(){
  var mc=Minecraft.getInstance();
  if(mc.level==null||mc.player==null||!mc.player.isAlive())return null;
  var stack=mc.player.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD);
  var id=HeadphonesItem.identifier(stack);
  return id==null?null:new HeadphoneSleepTimer.Scope(mc.level,mc.player,stack,id);
 }
 private static long timerNow(){return net.minecraft.Util.getMillis();}
 static boolean outputAllowed(){return TIMER.mayPlay(scope(),timerNow());}
 static long secondsLeft(){return TIMER.remaining(scope(),timerNow());}
 static boolean asleep(){return TIMER.sleeping(scope());}
 static boolean arm(HeadphoneSleepTimer.Scope expected,int minutes){return expected!=null&&expected.equals(scope())&&TIMER.start(expected,minutes,timerNow());}
 static void cancel(HeadphoneSleepTimer.Scope expected){if(expected!=null&&expected.equals(scope()))TIMER.cancel(expected,timerNow());}
 static void wake(HeadphoneSleepTimer.Scope expected){if(expected!=null&&expected.equals(scope()))TIMER.wake(expected);}
 private static boolean hotkey;private static String worn="";
 public static void choose(){
  if(loading||!carried()||!outputAllowed())return;
  int ticket=++generation;
  String headset=pairingId();
  loading=true;
  MediaFilePicker.choose(true,path->{
   if(ticket!=generation)return;
   loading=false;
   if(path!=null&&carried()&&headset.equals(pairingId()))load(path);
  });
 }
 public static void load(Path selected){if(!outputAllowed())return;stop();int token=++generation;loading=true;error="";CompletableFuture.supplyAsync(()->{try{return Mp3.duration(selected);}catch(Exception ex){throw new CompletionException(ex);}},net.minecraft.Util.nonCriticalIoPool()).whenComplete((length,failure)->Minecraft.getInstance().execute(()->{if(token!=generation)return;loading=false;if(failure!=null){error="file_error";return;}if(!carried()){error="missing_item";return;}file=selected;duration=length;position=0;play();}));}
 public static void play(){if(voice!=null||loading||!outputAllowed())return;if(!carried()){error="missing_item";return;}if(file==null||!Files.isRegularFile(file)){error="file_error";return;}error="";if(ClientMusic.outputCount()+VideoAudio.outputCount()+DesktopAudio.count()+outputCount()>=MediaLimitsConfig.value(MediaLimitsConfig.OUTPUTS)){error="limit";return;}if(position>=duration)position=0;anchor=SharedPlayback.now();voice=new Voice(file,position);Minecraft.getInstance().getSoundManager().play(voice);}
 public static void pause(){if(loading){generation++;loading=false;}position=position();dispose();}
 public static void stop(){generation++;loading=false;dispose();position=0;}public static void seek(long delta){boolean running=voice!=null;position=Math.clamp(position()+delta,0,duration);dispose();if(running)play();}
 private static void dispose(){var old=voice;voice=null;if(old!=null)old.dispose();}
 @SubscribeEvent public static void tick(ClientTickEvent.Post e){var mc=Minecraft.getInstance();if(carried())profiles();TIMER.tick(scope(),timerNow(),()->{pause();ClientMusic.quietHeadphones();});String current=pairingId();if(!current.equals(worn)){stop();worn=current;error="";}boolean pressed=org.lwjgl.glfw.GLFW.glfwGetKey(mc.getWindow().getWindow(),org.lwjgl.glfw.GLFW.GLFW_KEY_H)==org.lwjgl.glfw.GLFW.GLFW_PRESS;
  if(pressed&&!hotkey&&carried()&&mc.screen==null&&mc.isWindowActive()&&mc.getOverlay()==null)mc.setScreen(new HeadphonesScreen());hotkey=pressed;
  if(!carried()){if(voice!=null||loading)stop();return;}if(voice!=null&&position()>=duration)stop();}
 @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e){profileBook=null;profileOwner=null;volume=80;bass=0;TIMER.reset();generation++;stop();file=null;duration=0;loading=false;error="";}
 private static final class Voice extends AbstractTickableSoundInstance {
  private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"disc_stream");private final Path path;private final long seek;private volatile boolean closed;private volatile AudioStream stream;
  Voice(Path p,long ms){super(SoundEvent.createVariableRangeEvent(ID),SoundSource.RECORDS,SoundInstance.createUnseededRandom());path=p;seek=ms;relative=true;attenuation=Attenuation.NONE;tick();}
  public WeighedSoundEvents resolve(SoundManager manager){sound=new Sound(ID,ConstantFloat.of(1),ConstantFloat.of(1),1,Sound.Type.FILE,true,false,256);var result=new WeighedSoundEvents(ID,null);result.addSound(sound);return result;}
  public boolean canStartSilent(){return true;}
  public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers,Sound sound,boolean loop){return CompletableFuture.supplyAsync(()->{try{var decoded=AudioDecoderBudget.open(()->new Mp3AudioStream(path,seek,()->bass,()->closed,true));stream=decoded;if(closed)decoded.close();return decoded;}catch(Exception ex){com.mojang.logging.LogUtils.getLogger().warn("Private MP3 open failed ({})",ex.getClass().getSimpleName());Minecraft.getInstance().execute(()->{if(!closed){error="file_error";if(voice==this)pause();}});return new AudioStream(){public javax.sound.sampled.AudioFormat getFormat(){return new javax.sound.sampled.AudioFormat(44100,16,2,true,false);}public java.nio.ByteBuffer read(int size){return null;}public void close(){}};}},net.minecraft.Util.nonCriticalIoPool());}
  public void tick(){if(closed){stop();return;}volume=HeadphonesClient.volume/100f*LocalPlaybackGain.roomGain(true);}
  void dispose(){closed=true;stop();Minecraft.getInstance().getSoundManager().stop(this);var opened=stream;if(opened!=null)try{opened.close();}catch(java.io.IOException ignored){}}
 }
}
