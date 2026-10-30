package ru.custommusic.testing;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import ru.custommusic.*;
import ru.custommusic.client.*;
import ru.custommusic.network.AudioNetworks;
import java.nio.file.*;
import java.io.*;
import java.util.UUID;

/** Actual 2..10 OpenAL outputs / one decoder, remote-source download and topology edits. Silent MP3. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class SpeakerUiSmoke {
    private static int stage,ticks,total,outputs=2;
    private static BlockPos base,source;
    private static String recording;
    private static Path folder;
    private static final org.slf4j.Logger LOG=com.mojang.logging.LogUtils.getLogger();
    private static int count(Class<?> type,String field)throws Exception{var f=type.getDeclaredField(field);f.setAccessible(true);Object value=f.get(null);return (int)value.getClass().getMethod("size").invoke(value);}
    private static void checkChannels(Minecraft mc,int n)throws Exception{
        var f=ClientMusic.class.getDeclaredField("PLAYBACK");f.setAccessible(true);Object playback=f.get(null);var entries=playback.getClass().getDeclaredField("entries");entries.setAccessible(true);
        for(Object entry:((java.util.Map<?,?>)entries.get(playback)).values()){var voice=entry.getClass().getDeclaredMethod("voice");voice.setAccessible(true);check(mc.getSoundManager().isActive((MusicSound)voice.invoke(entry)),"OpenAL voice inactive");}
        f=MusicSound.class.getDeclaredField("STREAMS");f.setAccessible(true);Object pool=f.get(null);var sessions=pool.getClass().getDeclaredField("sessions");sessions.setAccessible(true);Object session=((java.util.Map<?,?>)sessions.get(pool)).values().iterator().next();var refs=session.getClass().getDeclaredField("references");refs.setAccessible(true);check(refs.getInt(session)==n,"Expected "+n+" readers on one decoder, got "+refs.getInt(session));
    }
    private static void check(boolean yes,String message){if(!yes)throw new IllegalStateException(message);}
    private static void edit(Minecraft mc,java.util.function.Consumer<net.minecraft.server.level.ServerLevel> action){mc.getSingleplayerServer().execute(()->action.accept(mc.getSingleplayerServer().overworld()));}
    private static void addSpeaker(net.minecraft.server.level.ServerLevel level,int index){BlockPos at=base.offset(index,0,2);var types=java.util.Arrays.stream(AudioEquipment.values()).filter(t->t.emits()&&t!=AudioEquipment.SMALL).toList();level.setBlockAndUpdate(at,CustomMusic.EQUIPMENT.get(types.get(index%types.size())).get().defaultBlockState());var s=(SpeakerEntity)level.getBlockEntity(at);s.enabled=true;s.autoConnect=true;s.volumePercent=100;AudioNetworks.changed(level,at);}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        if(!Boolean.getBoolean("custommusic.speakerSmoke"))return;var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null||mc.getOverlay()!=null||mc.getSingleplayerServer()==null)return;
        try{
            if(++total>1800)throw new IllegalStateException("Cable smoke timeout stage "+stage+" outputs "+outputs+" status "+ClientMusic.status);
            if(stage==0){
                ClientModelChecks.verify(mc);recording=UUID.randomUUID().toString();folder=mc.gameDirectory.toPath().resolve("cable-captures");Files.createDirectories(folder);Files.deleteIfExists(folder.resolve("result.txt"));Path file=mc.gameDirectory.toPath().resolve("cable-test.mp3");
                try(OutputStream out=Files.newOutputStream(file)){byte[] frame=new byte[417];frame[0]=(byte)0xff;frame[1]=(byte)0xfb;frame[2]=(byte)0x90;for(int i=0;i<4000;i++)out.write(frame);}
                mc.options.renderDistance().set(2);mc.options.broadcastOptions();base=mc.player.blockPosition().offset(1,0,0);source=base.offset(80,0,0);
                edit(mc,l->{try{var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());Files.copy(file,Storage.root(p).resolve(recording+".mp3"),StandardCopyOption.REPLACE_EXISTING);
                    for(int cx=base.getX()>>4;cx<=source.getX()>>4;cx++)l.setChunkForced(cx,base.getZ()>>4,true);
                    l.setBlockAndUpdate(source,CustomMusic.PLAYER.get().defaultBlockState());
                    for(int x=0;x<=80;x++)l.setBlockAndUpdate(base.offset(x,0,1),CustomMusic.AUDIO_CABLE.get().defaultBlockState());
                    for(int i=0;i<10;i++)l.removeBlock(base.offset(i,0,2),false);for(int i=0;i<2;i++)addSpeaker(l,i);
                    var music=(MusicEntity)l.getBlockEntity(source);ItemStack disc=new ItemStack(CustomMusic.DISC.get());DiscData.write(disc,recording,"Cable stereo test",104000);music.setItem(0,disc);music.action(5,0);music.action(3,0);AudioNetworks.flush(l);
                    p.openMenu((SpeakerEntity)l.getBlockEntity(base.offset(0,0,2)),base.offset(0,0,2));
                }catch(Exception ex){throw new RuntimeException(ex);}});stage=1;ticks=0;return;
            }
            if(++ticks<35)return;
            if(stage==1){
                // Initial MP3 must be downloaded through the audible endpoint, not the far-away source.
                if(outputs==2&&ticks<240){try{if(count(ClientMusic.class,"PLAYBACK")!=2||count(MusicSound.class,"STREAMS")!=1)return;checkChannels(mc,2);}catch(IllegalStateException notReady){return;}}
                if(mc.level.getChunkSource().getChunk(source.getX()>>4,source.getZ()>>4,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)!=null){mc.level.getChunkSource().drop(new net.minecraft.world.level.ChunkPos(source));return;}
                ticks=0;check(mc.screen instanceof SpeakerScreen,"Speaker GUI did not open");check(((SpeakerScreen)mc.screen).getMenu().speaker()!=null,"Client speaker entity unresolved");check(count(ClientMusic.class,"PLAYBACK")==outputs,"Expected "+outputs+" voices, got "+count(ClientMusic.class,"PLAYBACK"));check(count(MusicSound.class,"STREAMS")==1,"Expected one decoder, got "+count(MusicSound.class,"STREAMS"));checkChannels(mc,outputs);
                check(Files.exists(mc.gameDirectory.toPath().resolve("custommusic-cache/"+recording+".mp3")),"Remote MP3 was not downloaded");check(mc.level.getChunkSource().getChunk(source.getX()>>4,source.getZ()>>4,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)==null,"Remote source must be outside client loaded chunks");LOG.info("CABLE_UI_SMOKE outputs={} decoder=1 PASS",outputs);
                if(outputs<10){int next=outputs++;edit(mc,l->{addSpeaker(l,next);AudioNetworks.flush(l);});return;}
                try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(folder.resolve("ten-speakers.png"));}
                mc.screen.onClose();var aim=net.minecraft.world.phys.Vec3.atCenterOf(base.offset(4,0,1));var delta=aim.subtract(mc.player.getEyePosition());float yaw=(float)(Math.toDegrees(Math.atan2(delta.z,delta.x))-90),pitch=(float)-Math.toDegrees(Math.atan2(delta.y,Math.hypot(delta.x,delta.z)));mc.player.setYRot(yaw);mc.player.setXRot(pitch);mc.player.yRotO=yaw;mc.player.xRotO=pitch;
                edit(mc,l->{l.removeBlock(base.offset(4,0,1),false);AudioNetworks.flush(l);});stage=2;return;
            }
            ticks=0;
            if(stage==2){check(count(ClientMusic.class,"PLAYBACK")==5,"Cable break did not isolate five speakers");checkChannels(mc,5);try(var image=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())){image.writeToFile(folder.resolve("cable-world.png"));}edit(mc,l->{l.setBlockAndUpdate(base.offset(4,0,1),CustomMusic.AUDIO_CABLE.get().defaultBlockState());AudioNetworks.flush(l);});stage=3;return;}
            if(stage==3){check(count(ClientMusic.class,"PLAYBACK")==10,"Cable repair did not restore outputs");checkChannels(mc,10);edit(mc,l->((MusicEntity)l.getBlockEntity(source)).action(0,0));stage=4;return;}
            if(stage==4){check(count(ClientMusic.class,"PLAYBACK")==0&&count(MusicSound.class,"STREAMS")==0,"Pause did not release voices/decoder");Files.writeString(folder.resolve("result.txt"),"PASS: 2..10 active OpenAL speakers / one decoder, source 80 blocks away, MP3 downloaded via endpoint, split 10->5, repair 5->10, pause 10->0, GUI and cable models. Silent stereo fixture; perception remains manual.");LOG.info("CABLE_UI_SMOKE PASS");stage=5;mc.stop();}
        }catch(Exception ex){LOG.error("CABLE_UI_SMOKE FAIL",ex);try{Files.writeString(mc.gameDirectory.toPath().resolve("cable-failure.txt"),ex.toString());}catch(Exception ignored){}stage=5;mc.stop();}
    }
}
