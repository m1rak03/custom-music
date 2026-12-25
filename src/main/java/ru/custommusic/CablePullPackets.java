package ru.custommusic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
@EventBusSubscriber(modid=CustomMusic.ID,bus=EventBusSubscriber.Bus.MOD)
public final class CablePullPackets {
    private CablePullPackets(){}
    public record Press() implements CustomPacketPayload {
        public static final Type<Press> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"cable_pull_press"));
        static final StreamCodec<RegistryFriendlyByteBuf,Press> CODEC=StreamCodec.unit(new Press());
        public Type<? extends CustomPacketPayload> type(){return TYPE;}
    }
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event){
        event.registrar("1").playToServer(Press.TYPE,Press.CODEC,(msg,c)->c.enqueueWork(()->{if(c.player() instanceof ServerPlayer p)CablePull.press(p);}));
    }
}
