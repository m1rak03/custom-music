package ru.custommusic.mixin;

import io.netty.channel.ChannelPipeline;
import io.netty.channel.Channel;
import org.spongepowered.asm.mixin.Shadow;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.BandwidthDebugMonitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.custommusic.desktop.RawMediaTransport;

/** Common transport only; no browser, renderer or client class is referenced. */
@Mixin(Connection.class)
public abstract class MediaTransportMixin {
    @Shadow private Channel channel;
    @Inject(method="setupCompression",at=@At("RETURN"))
    private void custommusic$compression(int threshold,boolean validate,CallbackInfo ci){if(channel!=null)RawMediaTransport.refresh(channel.pipeline());}

    @Inject(method="configureSerialization", at=@At("RETURN"))
    private static void custommusic$media(ChannelPipeline pipeline, PacketFlow flow, boolean memory,
                                          BandwidthDebugMonitor monitor, CallbackInfo ci) {
        RawMediaTransport.install(pipeline);
    }
}
