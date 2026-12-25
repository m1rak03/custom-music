package ru.custommusic;

import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Only a recipient-scoped playback handle and sequential decoder bytes. No asset/path/URL/token API. */
public final class PortablePlayerNetwork {
    private PortablePlayerNetwork(){}
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String s){return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"portable_"+s));}
    public record Listen(boolean enabled) implements CustomPacketPayload{
        static final Type<Listen> TYPE=PortablePlayerNetwork.type("listen");
        static final StreamCodec<RegistryFriendlyByteBuf,Listen> CODEC=StreamCodec.of((b,p)->b.writeBoolean(p.enabled),b->new Listen(b.readBoolean()));
        public Type<Listen> type(){return TYPE;}
    }
    public record Refused() implements CustomPacketPayload {
        static final Type<Refused> TYPE=PortablePlayerNetwork.type("refused");
        static final StreamCodec<RegistryFriendlyByteBuf,Refused> CODEC=StreamCodec.of((b,p)->{},b->new Refused());
        public Type<Refused> type(){return TYPE;}
    }
    public record Read(UUID handle,int offset) implements CustomPacketPayload{
        static final Type<Read> TYPE=PortablePlayerNetwork.type("read");
        static final StreamCodec<RegistryFriendlyByteBuf,Read> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.handle);b.writeVarInt(p.offset);},b->new Read(b.readUUID(),b.readVarInt()));
        public Type<Read> type(){return TYPE;}
    }
    public record Cue(UUID handle,UUID session,UUID carrier,String dimension,int start,int end,int skip,boolean heartbeat) implements CustomPacketPayload{
        public Cue{if(start<0||end<=start||end>64*1024*1024||skip<0||skip>2000||dimension.length()>256)throw new IllegalArgumentException("Invalid playback cursor");}
        static final Type<Cue> TYPE=PortablePlayerNetwork.type("cue");
        static final StreamCodec<RegistryFriendlyByteBuf,Cue> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.handle);b.writeUUID(p.session);b.writeUUID(p.carrier);b.writeUtf(p.dimension,256);b.writeVarInt(p.start);b.writeVarInt(p.end);b.writeVarInt(p.skip);b.writeBoolean(p.heartbeat);},b->new Cue(b.readUUID(),b.readUUID(),b.readUUID(),b.readUtf(256),b.readVarInt(),b.readVarInt(),b.readVarInt(),b.readBoolean()));
        public Type<Cue> type(){return TYPE;}
        Cue pulse(){return new Cue(handle,session,carrier,dimension,start,end,skip,true);}
    }
    public record Slice(UUID handle,int offset,byte[] data) implements CustomPacketPayload{
        public Slice{if(offset<0||data.length<1||data.length>PortablePlayerPolicy.CHUNK)throw new IllegalArgumentException("Invalid playback slice");}
        static final Type<Slice> TYPE=PortablePlayerNetwork.type("slice");
        static final StreamCodec<RegistryFriendlyByteBuf,Slice> CODEC=StreamCodec.of((b,p)->{b.writeUUID(p.handle);b.writeVarInt(p.offset);b.writeByteArray(p.data);},b->new Slice(b.readUUID(),b.readVarInt(),b.readByteArray(PortablePlayerPolicy.CHUNK)));
        public Type<Slice> type(){return TYPE;}
    }
    public record Resync(UUID handle) implements CustomPacketPayload{
        static final Type<Resync> TYPE=PortablePlayerNetwork.type("resync");
        static final StreamCodec<RegistryFriendlyByteBuf,Resync> CODEC=StreamCodec.of((b,p)->b.writeUUID(p.handle),b->new Resync(b.readUUID()));
        public Type<Resync> type(){return TYPE;}
    }
    public record Stop(UUID handle) implements CustomPacketPayload{
        static final Type<Stop> TYPE=PortablePlayerNetwork.type("stop");
        static final StreamCodec<RegistryFriendlyByteBuf,Stop> CODEC=StreamCodec.of((b,p)->b.writeUUID(p.handle),b->new Stop(b.readUUID()));
        public Type<Stop> type(){return TYPE;}
    }
    public static Runnable refused=()->{};
    public static Consumer<Cue> cue=p->{};public static Consumer<Slice> slice=p->{};public static Consumer<Stop> stop=p->{};
    public static void register(RegisterPayloadHandlersEvent event){
        var r=event.registrar("1");
        r.playToServer(Listen.TYPE,Listen.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer sp)PortablePlayerSessions.listen(sp,p.enabled);}));
        r.playToServer(Read.TYPE,Read.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer sp)PortablePlayerSessions.read(sp,p);}));
        r.playToServer(Resync.TYPE,Resync.CODEC,(p,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer sp)PortablePlayerSessions.resync(sp,p.handle);}));
        r.playToClient(Refused.TYPE,Refused.CODEC,(p,c)->c.enqueueWork(()->refused.run()));
        r.playToClient(Cue.TYPE,Cue.CODEC,(p,c)->c.enqueueWork(()->cue.accept(p)));
        r.playToClient(Slice.TYPE,Slice.CODEC,(p,c)->c.enqueueWork(()->slice.accept(p)));
        r.playToClient(Stop.TYPE,Stop.CODEC,(p,c)->c.enqueueWork(()->stop.accept(p)));
    }
}
