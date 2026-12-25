package ru.custommusic.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import ru.custommusic.CustomMusic;

/** All optional rendering classes are loaded only on the client and only when Curios is installed. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class PortableBeltClient {
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event){
        if(!event.getItemStack().is(CustomMusic.PORTABLE_MUSIC_PLAYER.get()))return;
        event.getToolTip().add(Screen.hasShiftDown()
            ?Component.literal("By cossano").withStyle(ChatFormatting.GRAY)
            :Component.translatable("cosmetic.custommusic.credit_hint").withStyle(ChatFormatting.DARK_GRAY));
    }
    @EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
    public static final class Register {
        @SubscribeEvent public static void setup(FMLClientSetupEvent event){
            if(ModList.get().isLoaded("curios"))event.enqueueWork(CuriosBeltRenderer::register);
        }
    }
}
