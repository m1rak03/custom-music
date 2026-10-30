package ru.custommusic.client;

import ru.custommusic.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = CustomMusic.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(CustomMusic.MENU.get(), MusicScreen::new);
        event.register(CustomMusic.ENGINEERING_MENU.get(), EngineeringScreen::new);
        event.register(CustomMusic.SPEAKER_MENU.get(), SpeakerScreen::new);
        event.register(CustomMusic.WIRELESS_MENU.get(),WirelessScreen::new);
        event.register(CustomMusic.COMPUTER_MENU.get(),ComputerScreen::new);
        Network.client = ClientMusic::receive;
    }
}
