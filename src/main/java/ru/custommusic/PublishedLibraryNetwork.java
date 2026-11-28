package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import ru.custommusic.media.MediaCatalog;
import ru.custommusic.media.PublishedMediaStore;
import ru.custommusic.media.ServerMediaLibrary;
import java.util.*;
import java.util.function.Consumer;

/** Private publication management. Never accepts client-controlled filesystem paths. */
@net.neoforged.fml.common.EventBusSubscriber(modid=CustomMusic.ID)
public final class PublishedLibraryNetwork {
    public static final int LIST=0, DELETE=1, PLAY=2, PLAY_AUDIO=3;
    public record Request(UUID computer, BlockPos computerPos, int action, int offset, UUID asset,
                          BlockPos display, long nonce) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"published_manage"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Request> CODEC = StreamCodec.of((b,p)->{
            b.writeUUID(p.computer());b.writeBlockPos(p.computerPos());b.writeVarInt(p.action());
            b.writeVarInt(p.offset());b.writeUUID(p.asset());b.writeBlockPos(p.display());b.writeLong(p.nonce());
        },b->new Request(b.readUUID(),b.readBlockPos(),b.readVarInt(),b.readVarInt(),b.readUUID(),b.readBlockPos(),b.readLong()));
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public record Item(UUID id,String title,boolean audio) {}
    public record Result(UUID computer,int action,int offset,int total,List<Item> entries,UUID asset,String error,long nonce) implements CustomPacketPayload {
        public static final Type<Result> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"published_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf,Result> CODEC = StreamCodec.of((b,p)->{
            b.writeUUID(p.computer());b.writeVarInt(p.action());b.writeVarInt(p.offset());b.writeVarInt(p.total());
            b.writeVarInt(p.entries().size());for(var entry:p.entries()){b.writeUUID(entry.id());b.writeUtf(entry.title(),80);b.writeBoolean(entry.audio());}
            b.writeUUID(p.asset());b.writeUtf(p.error(),64);b.writeLong(p.nonce());
        },b->{var c=b.readUUID();int a=b.readVarInt(),offset=b.readVarInt(),total=b.readVarInt(),count=b.readVarInt();
            if(a<LIST||a>PLAY_AUDIO||offset<0||total<0||total>PublishedMediaStore.MAX_OWNER_FILES||count<0||count>6)
                throw new IllegalArgumentException("Invalid publication page");
            var entries=new ArrayList<Item>();for(int i=0;i<count;i++)entries.add(new Item(b.readUUID(),b.readUtf(80),b.readBoolean()));
            return new Result(c,a,offset,total,List.copyOf(entries),b.readUUID(),b.readUtf(64),b.readLong());});
        @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    public static Consumer<Result> client=unused->{};
    private static final Map<UUID,Long> RATE=new HashMap<>();
    public static void send(Request request){PacketDistributor.sendToServer(request);}
    public static void register(RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToServer(Request.TYPE,Request.CODEC,(p,context)->context.enqueueWork(()->{
            if(context.player() instanceof ServerPlayer player)handle(player,p);
        }));
        registrar.playToClient(Result.TYPE,Result.CODEC,(p,context)->context.enqueueWork(()->client.accept(p)));
    }
    private static void handle(ServerPlayer player,Request request){
        var zero=new UUID(0,0);int offset=Math.max(0,Math.min(63,request.offset()));
        String error="";int total=0;List<Item> page=List.of();
        long now=System.currentTimeMillis();long last=RATE.getOrDefault(player.getUUID(),0L);
        if(request.action()<LIST||request.action()>PLAY_AUDIO || now-last<200){error="rate";}
        else {
            RATE.put(player.getUUID(),now);
            var service=ServerMediaLibrary.service(player.server);
            ComputerEntity computer=null;
            if(!player.isAlive()||!(player.containerMenu instanceof ComputerMenu menu)||!menu.stillValid(player)
                ||!menu.pos.equals(request.computerPos())||menu.computer()==null
                ||!request.computer().equals(menu.computer().id)||!menu.computer().powered
                ||!menu.computer().allowed(player))error="permission";
            else computer=menu.computer();
            if(error.isEmpty()&&service==null)error="disabled";
            if(error.isEmpty()){
                if(request.action()==LIST){/* Page fetched below. */}
                else if(request.action()==DELETE){
                    try{
                        if(!service.unpublish(player.getUUID(),request.asset()))error="not_owner";
                        else {
                            SharedVideoNetwork.removedPublished(player.server,request.asset());
                            // Never leave a deleted track actively playing on loaded sources.
                            for(var dimension:player.server.getAllLevels())
                                ru.custommusic.network.AudioNetworks.stopPublished(dimension,request.asset());
                        }
                    }catch(java.io.IOException exception){error="io";}
                }else if(request.action()==PLAY_AUDIO){
                    var item=service.audioItem(request.asset());
                    var source=computer.source();
                    if(item==null || !item.owner().equals(player.getUUID()))error="not_owner";
                    else if(source==null||!source.getBlockPos().equals(request.display())||source.writer()||source.radio()
                        ||!source.getBlockState().is(CustomMusic.PLAYER.get())||!source.getItem(0).is(CustomMusic.DISC.get()))error="source";
                    else if(!DiscData.id(source.getItem(0)).isEmpty()&&!DiscData.id(source.getItem(0)).equals(item.id().toString()))error="disc_occupied";
                    else {
                        try {
                            long duration=item.durationMs();
                            if(duration<=0||service.audioFile(item.id())==null)throw new java.io.IOException("MP3 is not validated");
                            DiscData.writePublished(source.getItem(0),item.id().toString(),item.title(),duration);
                            source.selected=0;source.playing=true;source.offsetMs=0;source.startedTick=player.level().getGameTime();
                            source.changed();computer.refresh();
                        }catch(Exception invalid){error="audio_invalid";}
                    }
                }else if(request.action()==PLAY){
                    var target=request.display();var level=player.serverLevel();
                    if(!service.owned(player.getUUID()).stream().anyMatch(i->i.id().equals(request.asset())&&!i.extension().equals(".mp3")))error="not_owner";
                    else if(!ru.custommusic.network.MediaNetworks.connected(level,computer.getBlockPos()).contains(target)||!level.hasChunkAt(target)
                        ||!(level.getBlockEntity(target) instanceof DisplayEntity))error="display";
                    else {
                        var display=(DisplayEntity)level.getBlockEntity(target);
                        if(!display.enabled||!display.allowed(player)||!SharedVideoNetwork.canStart(level,display)||!computer.id.equals(display.computerId)
                            ||!computer.getBlockPos().equals(display.computer)||!"connected".equals(display.route))error="display";
                        else {
                            long tick=SharedPlayback.now();String source="library:"+request.asset();
                            if(!display.sharedVideo.source(source,tick)
                                ||!display.sharedVideo.command(SharedPlayback.PLAYING,0,tick))error="source";
                            else {
                                long duration=ServerMediaLibrary.duration(player.server,source);
                                if(duration>0)display.sharedVideo.duration(duration);
                                display.sharedActive=true;ServerMediaLibrary.revokeDevice(display);
                                ru.custommusic.network.MediaNetworks.changed(level,target);display.sync();
                            }
                        }
                    }
                }
                if(request.action()==LIST||request.action()==DELETE){
                    var all=service.owned(player.getUUID());total=all.size();
                    offset=Math.min(offset,(Math.max(0,total-1)/6)*6);
                    page=all.stream().skip(offset).limit(6).map(i->new Item(i.id(),i.title(),i.extension().equals(".mp3"))).toList();
                }
            }
        }
        PacketDistributor.sendToPlayer(player,new Result(request.computer(),request.action(),offset,total,page,request.asset(),error,request.nonce()));
    }
    @net.neoforged.bus.api.SubscribeEvent public static void logout(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e){RATE.remove(e.getEntity().getUUID());}
    @net.neoforged.bus.api.SubscribeEvent public static void stopped(net.neoforged.neoforge.event.server.ServerStoppedEvent e){RATE.clear();}
}
