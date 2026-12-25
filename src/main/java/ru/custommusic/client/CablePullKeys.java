package ru.custommusic.client;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import ru.custommusic.*;
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class CablePullKeys {
    private static final KeyMapping KEY=new KeyMapping("key.custommusic.cable_pull",InputConstants.Type.KEYSYM,GLFW.GLFW_KEY_G,"key.categories.gameplay");
    @EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Register {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent e){e.register(KEY);}
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e){
        var mc=Minecraft.getInstance();
        while(KEY.consumeClick())if(mc.screen==null&&mc.player!=null&&CablePull.cable(mc.player.getMainHandItem()))
            PacketDistributor.sendToServer(new CablePullPackets.Press());
    }
}
