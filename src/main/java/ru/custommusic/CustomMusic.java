package ru.custommusic;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.*;

@Mod(CustomMusic.ID)
public final class CustomMusic {
    public static final String ID = "custommusic";
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    public static final DeferredRegister<BlockEntityType<?>> ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ID);
    public static final DeferredRegister<net.minecraft.world.item.crafting.RecipeType<?>> RECIPE_TYPES = DeferredRegister.create(Registries.RECIPE_TYPE, ID);
    public static final DeferredRegister<net.minecraft.world.item.crafting.RecipeSerializer<?>> RECIPE_SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, ID);
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeType<?>, net.minecraft.world.item.crafting.RecipeType<EngineeringRecipe>> ENGINEERING_TYPE = RECIPE_TYPES.register("engineering", () -> new net.minecraft.world.item.crafting.RecipeType<EngineeringRecipe>() {});
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, EngineeringRecipe.Serializer> ENGINEERING_SERIALIZER = RECIPE_SERIALIZERS.register("engineering", EngineeringRecipe.Serializer::new);
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, ID);
    public static final DeferredBlock<MusicBlock> WRITER = BLOCKS.register("writer",
        () -> new MusicBlock(true, BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD)));
    public static final DeferredBlock<MusicBlock> PLAYER = BLOCKS.register("player",
        () -> new MusicBlock(false, BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD)));
    public static final DeferredBlock<WebDisplayBlock> WEB_DISPLAY=BLOCKS.register("web_display_panel",()->new WebDisplayBlock(BlockBehaviour.Properties.of().strength(4).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> WEB_DISPLAY_ITEM=ITEMS.registerSimpleBlockItem(WEB_DISPLAY);
    public static final DeferredBlock<WebKeyboardBlock> WEB_KEYBOARD=BLOCKS.register("web_keyboard",()->new WebKeyboardBlock(BlockBehaviour.Properties.of().strength(3).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> WEB_KEYBOARD_ITEM=ITEMS.registerSimpleBlockItem(WEB_KEYBOARD);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<WebDisplayEntity>> WEB_DISPLAY_ENTITY=ENTITIES.register("web_display",()->BlockEntityType.Builder.of(WebDisplayEntity::new,WEB_DISPLAY.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<WebKeyboardEntity>> WEB_KEYBOARD_ENTITY=ENTITIES.register("web_keyboard",()->BlockEntityType.Builder.of(WebKeyboardEntity::new,WEB_KEYBOARD.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<WebMenu>> WEB_MENU=MENUS.register("web_control",()->IMenuTypeExtension.create((id,inv,data)->new WebMenu(id,inv,data.readBlockPos(),data.readBlockPos())));
    public static final java.util.Map<String,DeferredItem<Item>> WEB_COMPONENTS=new java.util.LinkedHashMap<>();
    static{for(String component:java.util.List.of("graphics_processor","memory_module","display_matrix","touch_sensor","optical_fiber","reinforced_frame","advanced_power_supply","control_chipset"))WEB_COMPONENTS.put(component,ITEMS.registerSimpleItem(component));}
    public static final DeferredBlock<ServerStorageBlock> STORAGE=BLOCKS.register("server_storage",()->new ServerStorageBlock(BlockBehaviour.Properties.of().strength(4).sound(SoundType.METAL).lightLevel(st->st.getValue(ServerStorageBlock.PANEL_STATE)>0?2:0)));
    public static final DeferredItem<BlockItem> STORAGE_ITEM=ITEMS.registerSimpleBlockItem(STORAGE);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ServerStorageEntity>> STORAGE_ENTITY=ENTITIES.register("server_storage",()->BlockEntityType.Builder.of(ServerStorageEntity::new,STORAGE.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<ServerStorageMenu>> STORAGE_MENU=MENUS.register("server_storage",()->IMenuTypeExtension.create((id,inv,data)->new ServerStorageMenu(id,inv,data.readBlockPos())));
    public static final DeferredBlock<ComputerBlock> COMPUTER=BLOCKS.register("multimedia_computer",()->new ComputerBlock(BlockBehaviour.Properties.of().strength(3).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> COMPUTER_ITEM=ITEMS.registerSimpleBlockItem(COMPUTER);
    public static final DeferredItem<PortableLaptopItem> LAPTOP=ITEMS.register("portable_laptop",PortableLaptopItem::new);
    public static final DeferredHolder<MenuType<?>,MenuType<PortableLaptopMenu>> LAPTOP_MENU=MENUS.register("portable_laptop",()->IMenuTypeExtension.create((id,inv,data)->new PortableLaptopMenu(id,inv,data.readEnum(net.minecraft.world.InteractionHand.class),data.readUUID())));
    public static final DeferredBlock<ComputerBlock> COMPUTER_TOWER=BLOCKS.register("computer_tower",()->new ComputerBlock(BlockBehaviour.Properties.of().strength(3).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> COMPUTER_TOWER_ITEM=ITEMS.registerSimpleBlockItem(COMPUTER_TOWER);
    public static final DeferredBlock<ComputerMonitorBlock> COMPUTER_MONITOR=BLOCKS.register("computer_monitor",()->new ComputerMonitorBlock(BlockBehaviour.Properties.of().strength(2).sound(SoundType.METAL).noOcclusion().lightLevel(s->s.getValue(ComputerMonitorBlock.ON)?2:0)));
    public static final DeferredItem<BlockItem> COMPUTER_MONITOR_ITEM=ITEMS.registerSimpleBlockItem(COMPUTER_MONITOR);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ComputerMonitorEntity>> COMPUTER_MONITOR_ENTITY=ENTITIES.register("computer_monitor",()->BlockEntityType.Builder.of(ComputerMonitorEntity::new,COMPUTER_MONITOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ComputerEntity>> COMPUTER_ENTITY=ENTITIES.register("computer",()->BlockEntityType.Builder.of(ComputerEntity::new,COMPUTER.get(),COMPUTER_TOWER.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<ComputerMenu>> COMPUTER_MENU=MENUS.register("computer",()->IMenuTypeExtension.create(ComputerMenu::readOpening));
    public static final DeferredBlock<GameConsoleBlock> AURORA_CONSOLE=BLOCKS.register("aurora_console",()->new GameConsoleBlock(false,BlockBehaviour.Properties.of().strength(3).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredBlock<GameConsoleBlock> EMBER_CONSOLE=BLOCKS.register("ember_console",()->new GameConsoleBlock(true,BlockBehaviour.Properties.of().strength(3).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> AURORA_CONSOLE_ITEM=ITEMS.registerSimpleBlockItem(AURORA_CONSOLE),EMBER_CONSOLE_ITEM=ITEMS.registerSimpleBlockItem(EMBER_CONSOLE);
    public static final DeferredItem<GamePadItem> CONSOLE_GAMEPAD=ITEMS.register("console_gamepad",GamePadItem::new);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<GameConsoleEntity>> GAME_CONSOLE_ENTITY=ENTITIES.register("game_console",()->BlockEntityType.Builder.of(GameConsoleEntity::new,AURORA_CONSOLE.get(),EMBER_CONSOLE.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<GameConsoleMenu>> GAME_CONSOLE_MENU=MENUS.register("game_console",()->IMenuTypeExtension.create((id,inv,b)->new GameConsoleMenu(id,inv,b.readBlockPos(),b.readUUID(),b.readUUID(),b.readUUID(),b.readEnum(net.minecraft.world.InteractionHand.class),b.readBoolean())));
    public static final DeferredBlock<CinemaControllerBlock> CINEMA=BLOCKS.register("cinema_controller",()->new CinemaControllerBlock(BlockBehaviour.Properties.of().strength(3).sound(SoundType.METAL)));
    public static final DeferredItem<BlockItem> CINEMA_ITEM=ITEMS.registerSimpleBlockItem(CINEMA);
    public static final DeferredBlock<CinemaLightBlock> CINEMA_LIGHT=BLOCKS.register("cinema_light",()->new CinemaLightBlock(BlockBehaviour.Properties.of().strength(2).sound(SoundType.GLASS).noOcclusion().lightLevel(CinemaLightBlock::emission)));
    public static final DeferredItem<BlockItem> CINEMA_LIGHT_ITEM=ITEMS.registerSimpleBlockItem(CINEMA_LIGHT);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CinemaControllerEntity>> CINEMA_ENTITY=ENTITIES.register("cinema_controller",()->BlockEntityType.Builder.of(CinemaControllerEntity::new,CINEMA.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<CinemaControllerMenu>> CINEMA_MENU=MENUS.register("cinema_controller",()->IMenuTypeExtension.create((id,inv,data)->new CinemaControllerMenu(id,inv,data.readBlockPos())));
    public static final DeferredBlock<ProjectorBlock> PROJECTOR=BLOCKS.register("cinema_projector",()->new ProjectorBlock(BlockBehaviour.Properties.of().strength(3).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> PROJECTOR_ITEM=ITEMS.registerSimpleBlockItem(PROJECTOR);
    public static final DeferredBlock<ProjectionScreenBlock> PROJECTION_SCREEN=BLOCKS.register("projection_screen",()->new ProjectionScreenBlock(BlockBehaviour.Properties.of().strength(1.5f).sound(SoundType.WOOL).noOcclusion()));
    public static final DeferredItem<BlockItem> PROJECTION_SCREEN_ITEM=ITEMS.registerSimpleBlockItem(PROJECTION_SCREEN);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ProjectorEntity>> PROJECTOR_ENTITY=ENTITIES.register("projector",()->BlockEntityType.Builder.of(ProjectorEntity::new,PROJECTOR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ProjectionScreenEntity>> PROJECTION_SCREEN_ENTITY=ENTITIES.register("projection_screen",()->BlockEntityType.Builder.of(ProjectionScreenEntity::new,PROJECTION_SCREEN.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<ProjectorMenu>> PROJECTOR_MENU=MENUS.register("projector",()->IMenuTypeExtension.create((id,inv,data)->new ProjectorMenu(id,inv,data.readBlockPos())));
    public static final java.util.Map<DisplayType,DeferredBlock<DisplayBlock>> DISPLAYS=new java.util.EnumMap<>(DisplayType.class);
    static {for(var type:DisplayType.values()){var block=BLOCKS.register(type.id,()->new DisplayBlock(type,BlockBehaviour.Properties.of().strength(3).sound(SoundType.METAL).noOcclusion()));DISPLAYS.put(type,block);ITEMS.registerSimpleBlockItem(block);}}
    public static final DeferredBlock<MediaCableBlock> MEDIA_CABLE=BLOCKS.register("media_cable",()->new MediaCableBlock(BlockBehaviour.Properties.of().strength(.8f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> MEDIA_CABLE_ITEM=ITEMS.registerSimpleBlockItem(MEDIA_CABLE);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<DisplayEntity>> DISPLAY_ENTITY=ENTITIES.register("display",()->BlockEntityType.Builder.of(DisplayEntity::new,DISPLAYS.values().stream().map(b->(Block)b.get()).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<DisplayMenu>> DISPLAY_MENU=MENUS.register("display",()->IMenuTypeExtension.create((id,inv,data)->new DisplayMenu(id,inv,data.readBlockPos())));
    public static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    public static final DeferredHolder<CreativeModeTab,CreativeModeTab> TAB=TABS.register("multimedia",()->CreativeModeTab.builder(CreativeModeTab.Row.TOP,0).title(net.minecraft.network.chat.Component.translatable("itemGroup.custommusic")).icon(()->new ItemStack(COMPUTER_TOWER_ITEM.get())).withTabsBefore(CreativeModeTabs.FUNCTIONAL_BLOCKS).displayItems((params,out)->{for(var item:ITEMS.getEntries())if(item.get()!=COMPUTER_ITEM.get())out.accept(item.get());}).build());    public static final DeferredBlock<WirelessBlock> TRANSMITTER=BLOCKS.register("wireless_transmitter",()->new WirelessBlock(BlockBehaviour.Properties.of().strength(3).lightLevel(st->st.getValue(WirelessBlock.PANEL_STATE)==2?2:0)));
    public static final DeferredBlock<WirelessBlock> RECEIVER_BLOCK=BLOCKS.register("wireless_receiver",()->new WirelessBlock(BlockBehaviour.Properties.of().strength(3).lightLevel(st->st.getValue(WirelessBlock.PANEL_STATE)==2?2:0)));
    public static final DeferredItem<BlockItem> TRANSMITTER_ITEM=ITEMS.registerSimpleBlockItem(TRANSMITTER),WIRELESS_RECEIVER_ITEM=ITEMS.registerSimpleBlockItem(RECEIVER_BLOCK);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<WirelessEntity>> WIRELESS_ENTITY=ENTITIES.register("wireless",()->BlockEntityType.Builder.of(WirelessEntity::new,TRANSMITTER.get(),RECEIVER_BLOCK.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<WirelessMenu>> WIRELESS_MENU=MENUS.register("wireless",()->IMenuTypeExtension.create((id,inv,data)->new WirelessMenu(id,inv,data.readBlockPos())));    public static final DeferredBlock<AudioCableBlock> AUDIO_CABLE=BLOCKS.register("audio_cable",()->new AudioCableBlock(BlockBehaviour.Properties.of().strength(0.8f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> AUDIO_CABLE_ITEM=ITEMS.registerSimpleBlockItem(AUDIO_CABLE);
    public static final DeferredBlock<SpeakerBlock> SMALL_SPEAKER=BLOCKS.register("small_speaker",()->new SpeakerBlock(BlockBehaviour.Properties.of().strength(2.5f).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> SMALL_SPEAKER_ITEM=ITEMS.registerSimpleBlockItem(SMALL_SPEAKER);
    public static final java.util.Map<AudioEquipment,DeferredBlock<SpeakerBlock>> EQUIPMENT=new java.util.EnumMap<>(AudioEquipment.class);
    static {for(var type:AudioEquipment.values())if(type!=AudioEquipment.SMALL){var block=BLOCKS.register(type.id,()->new SpeakerBlock(BlockBehaviour.Properties.of().strength(3).sound(SoundType.WOOD).noOcclusion()));EQUIPMENT.put(type,block);ITEMS.registerSimpleBlockItem(block);}}
    public static net.minecraft.world.level.block.Block[] audioBlocks(){var list=new java.util.ArrayList<net.minecraft.world.level.block.Block>();list.add(SMALL_SPEAKER.get());for(var b:EQUIPMENT.values())list.add(b.get());return list.toArray(net.minecraft.world.level.block.Block[]::new);}    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<SpeakerEntity>> SPEAKER_ENTITY=ENTITIES.register("speaker",()->BlockEntityType.Builder.of(SpeakerEntity::new,audioBlocks()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<SpeakerMenu>> SPEAKER_MENU=MENUS.register("speaker",()->IMenuTypeExtension.create((id,inv,data)->new SpeakerMenu(id,inv,data.readBlockPos())));
    public static final DeferredItem<PortableMusicPlayerItem> PORTABLE_MUSIC_PLAYER=ITEMS.register("portable_music_player",PortableMusicPlayerItem::new);
    public static final DeferredItem<HeadphonesItem> HEADPHONES=ITEMS.register("headphones",HeadphonesItem::new);
    public static final DeferredBlock<ScheduleControllerBlock> SCHEDULE_CONTROLLER=BLOCKS.register("schedule_controller",()->new ScheduleControllerBlock(BlockBehaviour.Properties.of().strength(2).sound(SoundType.METAL).noOcclusion().lightLevel(st->st.getValue(ScheduleControllerBlock.ARMED)?3:0)));
    public static final DeferredItem<BlockItem> SCHEDULE_CONTROLLER_ITEM=ITEMS.registerSimpleBlockItem(SCHEDULE_CONTROLLER);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ScheduleControllerEntity>> SCHEDULE_ENTITY=ENTITIES.register("schedule_controller",()->BlockEntityType.Builder.of(ScheduleControllerEntity::new,SCHEDULE_CONTROLLER.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<ScheduleControllerMenu>> SCHEDULE_MENU=MENUS.register("schedule_controller",()->IMenuTypeExtension.create((id,inv,data)->new ScheduleControllerMenu(id,inv,data.readBlockPos())));
    public static final DeferredItem<Item> HEADPHONE_FINISH=ITEMS.registerSimpleItem("headphone_finish");
    public static final DeferredItem<PocketRemoteItem> POCKET_REMOTE=ITEMS.register("pocket_remote",PocketRemoteItem::new);
    public static final DeferredHolder<MenuType<?>,MenuType<PocketRemoteMenu>> POCKET_REMOTE_MENU=MENUS.register("pocket_remote",()->IMenuTypeExtension.create((id,inv,data)->new PocketRemoteMenu(id,inv,data.readEnum(net.minecraft.world.InteractionHand.class))));
    public static final DeferredItem<StructureLocatorItem> STRUCTURE_LOCATOR=ITEMS.register("structure_locator",StructureLocatorItem::new);
    public static final DeferredHolder<MenuType<?>,MenuType<StructureLocatorMenu>> LOCATOR_MENU=MENUS.register("structure_locator",()->IMenuTypeExtension.create((id,inv,b)->new StructureLocatorMenu(id,inv,b.readEnum(net.minecraft.world.InteractionHand.class),b.readUUID(),b.readUUID())));
    public static final DeferredItem<GuideBookItem> GUIDE_BOOK=ITEMS.register("guide_book",GuideBookItem::new);
    public static final DeferredItem<Item> DISC = ITEMS.registerSimpleItem("disc", new Item.Properties().stacksTo(1));
    public static final DeferredBlock<MusicBlock> RADIO = BLOCKS.register("radio", () -> new MusicBlock(false, BlockBehaviour.Properties.of().strength(3).sound(SoundType.METAL)));
    public static final DeferredBlock<EngineeringBlock> ENGINEERING = BLOCKS.register("engineering_table", () -> new EngineeringBlock(BlockBehaviour.Properties.of().strength(3)));
    public static final DeferredItem<BlockItem> RADIO_ITEM = ITEMS.registerSimpleBlockItem(RADIO);
    public static final DeferredItem<BlockItem> ENGINEERING_ITEM = ITEMS.registerSimpleBlockItem(ENGINEERING);
    public static final DeferredItem<Item> COIL = ITEMS.registerSimpleItem("coil");
    public static final DeferredItem<Item> CIRCUIT = ITEMS.registerSimpleItem("circuit");
    public static final DeferredItem<Item> MEMBRANE = ITEMS.registerSimpleItem("membrane");
    public static final DeferredItem<Item> ANTENNA = ITEMS.registerSimpleItem("antenna");
    public static final DeferredItem<Item> CHASSIS = ITEMS.registerSimpleItem("chassis");
    public static final DeferredItem<Item> RECEIVER = ITEMS.registerSimpleItem("receiver");
    public static final DeferredHolder<MenuType<?>, MenuType<EngineeringMenu>> ENGINEERING_MENU = MENUS.register("engineering", () -> IMenuTypeExtension.create(EngineeringMenu::readOpening));
    public static final DeferredItem<BlockItem> WRITER_ITEM = ITEMS.registerSimpleBlockItem(WRITER);
    public static final DeferredItem<BlockItem> PLAYER_ITEM = ITEMS.registerSimpleBlockItem(PLAYER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MusicEntity>> ENTITY =
        ENTITIES.register("music", () -> BlockEntityType.Builder.of(MusicEntity::new, WRITER.get(), PLAYER.get(), RADIO.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<MusicMenu>> MENU =
        MENUS.register("music", () -> IMenuTypeExtension.create((id, inv, data) ->
            new MusicMenu(id, inv, (MusicEntity) inv.player.level().getBlockEntity(data.readBlockPos()))));

    public CustomMusic(IEventBus bus,net.neoforged.fml.ModContainer container) {
        EngineeringComponents.register(ITEMS);
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT,MediaLimitsConfig.SPEC,"custommusic-media-client.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT,ClientUiConfig.SPEC,"custommusic-ui-client.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.CLIENT,LocalZoneConfig.SPEC,"custommusic-listening-zone-client.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.COMMON,MediaTransportConfig.SPEC,"custommusic-screen-stream.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,ru.custommusic.network.AudioNetworkConfig.SPEC,"custommusic-audio-network.toml");
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,ProgressionConfig.SPEC,"custommusic-progression.toml");
        bus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Reloading event)->{if(event.getConfig().getSpec()==ru.custommusic.network.AudioNetworkConfig.SPEC)ru.custommusic.network.AudioNetworks.reloadLimits();});
        TABS.register(bus); RECIPE_TYPES.register(bus); RECIPE_SERIALIZERS.register(bus); BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus); MENUS.register(bus);
        bus.addListener(WebWallNetwork::register);bus.addListener(Network::register);bus.addListener(ServerStorageNetwork::register);
        bus.addListener(GameConsoleNetwork::register);
        bus.addListener(PortablePlayerNetwork::register);
        bus.addListener(SharedVideoNetwork::register);
        bus.addListener(MediaNetworkMapNetwork::register);
        bus.addListener(ServerStatusNetwork::register);
        bus.addListener(NamedOutputGroupNetwork::register);
        bus.addListener(VirtualSwitchNetwork::register);
        bus.addListener(AnnouncementDuckingNetwork::register);
        bus.addListener(NetworkTemplateNetwork::register);
        bus.addListener(StructureLocatorNetwork::register);
        bus.addListener(ProgressionNetwork::register);
        bus.addListener(RemoteBrowserNetwork::register);
        bus.addListener(DesktopRelayNetwork::register);
        bus.addListener(WirelessDiscoveryNetwork::register);
        bus.addListener(MediaPublicationNetwork::register);
        bus.addListener(PublishedLibraryNetwork::register);
        bus.addListener(PublicationSpaceNetwork::register);
        bus.addListener(UnifiedMediaSearchNetwork::register);
        bus.addListener(SharedCollectionNetwork::register);
    }
}
