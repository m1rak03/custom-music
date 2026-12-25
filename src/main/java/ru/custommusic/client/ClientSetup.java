package ru.custommusic.client;

import ru.custommusic.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

@EventBusSubscriber(modid = CustomMusic.ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientSetup {
    @SubscribeEvent public static void renderers(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers event){event.registerBlockEntityRenderer(CustomMusic.WEB_DISPLAY_ENTITY.get(),WebDisplayRenderer::new);event.registerBlockEntityRenderer(CustomMusic.DISPLAY_ENTITY.get(),DisplayRenderer::new);event.registerBlockEntityRenderer(CustomMusic.COMPUTER_MONITOR_ENTITY.get(),ComputerMonitorRenderer::new);event.registerBlockEntityRenderer(CustomMusic.PROJECTION_SCREEN_ENTITY.get(),ProjectionScreenRenderer::new);event.registerBlockEntityRenderer(CustomMusic.ENTITY.get(),RadioRenderer::new);event.registerBlockEntityRenderer(CustomMusic.CINEMA_ENTITY.get(),CinemaPanelRenderer::new);event.registerBlockEntityRenderer(CustomMusic.SPEAKER_ENTITY.get(),SpeakerControlsRenderer::new);}
    @SubscribeEvent public static void localMixKey(net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent event){event.register(LocalPlaybackGain.OPEN);}
    @SubscribeEvent public static void screens(RegisterMenuScreensEvent event) {
        event.register(CustomMusic.WEB_MENU.get(),WebMenuScreen::new);WebWallNetwork.client=WebWallClient::lease;WebWallNetwork.input=WebWallClient::input;WebDisplayEntity.loaded=WebWallClient::loaded;
        event.register(CustomMusic.DISPLAY_MENU.get(),DisplayScreen::new);event.register(CustomMusic.PROJECTOR_MENU.get(),ProjectorScreen::new);
        event.register(CustomMusic.MENU.get(), MusicScreen::new);
        event.register(CustomMusic.ENGINEERING_MENU.get(), EngineeringScreen::new);
        event.register(CustomMusic.GAME_CONSOLE_MENU.get(), GameConsoleScreen::new);
        event.register(CustomMusic.SPEAKER_MENU.get(), SpeakerScreen::new);
        event.register(CustomMusic.SCHEDULE_MENU.get(), ScheduleControllerScreen::new);
        event.register(CustomMusic.POCKET_REMOTE_MENU.get(), PocketRemoteScreen::new);
        event.register(CustomMusic.LOCATOR_MENU.get(),StructureLocatorScreen::new);
        event.register(CustomMusic.WIRELESS_MENU.get(),WirelessScreen::new);
        event.register(CustomMusic.LAPTOP_MENU.get(),PortableLaptopScreen::new);
        event.register(CustomMusic.COMPUTER_MENU.get(),ComputerScreen::new);event.register(CustomMusic.STORAGE_MENU.get(),ServerStorageScreen::new);ServerStorageNetwork.client=StorageClient::receive;
        BrowserNetwork.storageRoute=StorageClient::isLocalMedia;
        event.register(CustomMusic.CINEMA_MENU.get(),CinemaControllerScreen::new);
        MediaDeviceHooks.loaded=MediaClientIndex::loaded;MediaDeviceHooks.removed=MediaClientIndex::removed;
        Network.client = ClientMusic::receive;
        DesktopRelayNetwork.client = DesktopRelayClient::lease;
        WirelessDiscoveryNetwork.client=WirelessScreen::receive;
        MediaPublicationNetwork.client = ComputerScreen::publicationLease;
        PublishedLibraryNetwork.client = ComputerScreen::publishedResult;
        PublicationSpaceNetwork.client = PublicationSpaceScreen::receive;
        UnifiedMediaSearchNetwork.client = MediaSearchScreen::receive;
        SharedCollectionNetwork.client = SharedCollectionPanel::receive;
        SharedVideoNetwork.client=SharedVideoClient::receive;
        RemoteBrowserNetwork.client=RemoteBrowserClient::receive;
        MediaCatalogPayload.client=MediaLibraryScreen::receive;VideoQueuePayload.client=VideoQueueScreen::receive;
        MediaNetworkMapNetwork.client=MediaNetworkMapScreen::receive;
        ServerStatusNetwork.client=ServerStatusScreen::receive;
        AnnouncementSelectionNetwork.client=AnnouncementSelectionScreen::receive;
        NamedOutputGroupNetwork.client=NamedOutputGroupScreen::receive;
        VirtualSwitchNetwork.client=VirtualSwitchScreen::receive;
        AnnouncementDuckingNetwork.client=AnnouncementDuckingClient::receive;
        AnnouncementAudienceNetwork.clientReply=AnnouncementAudienceClient::receiveReply;
        AnnouncementAudienceNetwork.clientMix=AnnouncementAudienceClient::receiveMix;
        StructureLocatorNetwork.client=StructureLocatorScreen::receive;
        NetworkTemplateNetwork.client=NetworkTemplateScreen::receive;
        ProgressionNetwork.client=ResearchClient::receive;
        HeadphonesItem.open=()->net.minecraft.client.Minecraft.getInstance().setScreen(new HeadphonesScreen());
        GuideBookItem.open=()->net.minecraft.client.Minecraft.getInstance().setScreen(new GuideScreen());
    }
}
