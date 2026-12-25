package ru.custommusic.client;

import java.io.IOException;
import java.nio.*;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.*;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.*;
import net.minecraft.client.sounds.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.*;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.world.entity.player.Player;
import ru.custommusic.*;

/** One positional voice. Decoding/seeking waits off both Minecraft's game and audio threads. */
final class PortablePlayerSound extends AbstractTickableSoundInstance {
    private static final ResourceLocation ID=ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"disc_stream");
    private static final ThreadPoolExecutor WORKERS=new ThreadPoolExecutor(0,2,30,TimeUnit.SECONDS,new SynchronousQueue<>(),r->{
        var t=new Thread(r,"CustomMusic portable decoder");t.setDaemon(true);return t;
    },new ThreadPoolExecutor.AbortPolicy());
    private final PortableAudioPipe pipe;
    private final PortablePlayerNetwork.Cue cue;
    private final Path privateFile;
    private final UUID privateDevice;
    private volatile boolean cancelled,failed,temporaryBusy,hasPcm;
    boolean prepared(){return hasPcm;}
    boolean drained(){var p=audio;return p!=null&&p.eof;}
    boolean transientLimit(){return temporaryBusy;}
    boolean decoderFailed(){return failed;}
    boolean ended(){return cancelled||failed;}
    private volatile Prefetched audio;
    PortablePlayerSound(PortablePlayerNetwork.Cue cue,PortableAudioPipe pipe){
        super(SoundEvent.createVariableRangeEvent(ID),SoundSource.RECORDS,SoundInstance.createUnseededRandom());
        this.cue=cue;this.pipe=pipe;privateFile=null;privateDevice=null;relative=false;attenuation=Attenuation.NONE;looping=false;tick();
    }
    PortablePlayerSound(Path chosen,UUID device){
        super(SoundEvent.createVariableRangeEvent(ID),SoundSource.RECORDS,SoundInstance.createUnseededRandom());
        this.privateFile=chosen;this.privateDevice=device;cue=null;pipe=null;relative=true;attenuation=Attenuation.NONE;looping=false;tick();
    }
    @Override public boolean canStartSilent(){return true;}
    @Override public WeighedSoundEvents resolve(SoundManager manager){
        sound=new Sound(ID,ConstantFloat.of(1),ConstantFloat.of(1),1,Sound.Type.FILE,true,false,16);
        var ev=new WeighedSoundEvents(ID,null);ev.addSound(sound);return ev;
    }
    @Override public void tick(){
        if(privateDevice!=null){
            if(cancelled||!PortablePlayerClient.carries(privateDevice)){stop();return;}
            volume=LocalPlaybackGain.roomGain(true);return;
        }
        var mc=Minecraft.getInstance();Player carrier=mc.level==null?null:mc.level.getPlayerByUUID(cue.carrier());
        if(cancelled||carrier==null||mc.player==null||!PortablePlayerClient.allowed(cue)){stop();return;}
        relative=carrier==mc.player;
        var point=ru.custommusic.compat.MovingAudio.worldPosition(carrier.level(),carrier.getEyePosition());
        x=relative?0:point.x;y=relative?0:point.y;z=relative?0:point.z;
        volume=(relative?1:PortablePlayerPolicy.gain(PortablePlayerClient.distance(mc.player,carrier)))*LocalPlaybackGain.roomGain(relative);
    }
    @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library,Sound sound,boolean looping){
        var future=new CompletableFuture<AudioStream>();
        try{WORKERS.execute(()->{
            try{
            if(privateFile!=null&&!java.nio.file.Files.isRegularFile(privateFile))throw new IOException("Not a regular file");
            try(var stream=AudioDecoderBudget.open(()->privateFile==null?new Mp3AudioStream(pipe,cue.skip(),()->0,()->cancelled,false):new Mp3AudioStream(privateFile,0,()->0,()->cancelled,true))){
                var ready=new Prefetched(stream.getFormat(),this::quiesce);
                audio=ready;
                if(cancelled){ready.close();future.complete(ready);return;}
                // Prefill one real chunk before allocating OpenAL buffers.
                var first=stream.read(8192);if(first==null)throw new IOException("No audio frames");
                ready.queue.offer(first);hasPcm=true;
                future.complete(ready);
                while(!cancelled&&!ready.closed&&first!=null){
                    if(ready.queue.remainingCapacity()==0){Thread.sleep(8);continue;}
                    first=stream.read(8192);if(first!=null)ready.queue.offer(first);
                }
            }}catch(AudioDecoderBudget.Full busy){temporaryBusy=true;}catch(Exception|LinkageError ex){
                failed=true;
                if(!cancelled)com.mojang.logging.LogUtils.getLogger().debug("Portable audio stopped: {}",ex.getClass().getSimpleName());
            }finally{
                var active=audio;if(active!=null)active.finished=true;
                if(!future.isDone())future.complete(Prefetched.empty());
            }
        });}catch(RejectedExecutionException busy){temporaryBusy=true;future.complete(Prefetched.empty());}
        return future;
    }
    private void quiesce(){cancelled=true;if(pipe!=null)pipe.close();}
    void dispose(){
        quiesce();var active=audio;if(active!=null)active.close();stop();Minecraft.getInstance().getSoundManager().stop(this);
    }
    /** Bounded predecoded queue; starvation yields short silence rather than blocking the shared OpenAL executor. */
    private static final class Prefetched implements AudioStream{
        final ArrayBlockingQueue<ByteBuffer> queue=new ArrayBlockingQueue<>(6);final AudioFormat format;final Runnable closePipe;
        ByteBuffer pending;volatile boolean finished,closed,eof;
        Prefetched(AudioFormat format,Runnable closePipe){this.format=format;this.closePipe=closePipe;}
        static Prefetched empty(){var v=new Prefetched(new AudioFormat(44100,16,1,true,false),()->{});v.finished=true;return v;}
        public AudioFormat getFormat(){return format;}
        public synchronized ByteBuffer read(int size){
            if(closed)return null;int frame=format.getFrameSize();int n=Math.min(8192,Math.max(frame,size-size%frame));
            if(pending==null||!pending.hasRemaining())pending=queue.poll();
            if(pending==null){
                if(finished){eof=true;return null;}
                return ByteBuffer.allocateDirect(Math.min(n,2048)).order(ByteOrder.nativeOrder());
            }
            if(pending.remaining()<=n){var chunk=pending;pending=null;return chunk;}
            var result=pending.slice().order(pending.order());result.limit(n);pending.position(pending.position()+n);return result;
        }
        public synchronized void close(){closed=true;queue.clear();pending=null;closePipe.run();}
    }
}
