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
    public static final DeferredBlock<ComputerBlock> COMPUTER=BLOCKS.register("multimedia_computer",()->new ComputerBlock(BlockBehaviour.Properties.of().strength(3).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> COMPUTER_ITEM=ITEMS.registerSimpleBlockItem(COMPUTER);
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<ComputerEntity>> COMPUTER_ENTITY=ENTITIES.register("computer",()->BlockEntityType.Builder.of(ComputerEntity::new,COMPUTER.get()).build(null));
    public static final DeferredHolder<MenuType<?>,MenuType<ComputerMenu>> COMPUTER_MENU=MENUS.register("computer",()->IMenuTypeExtension.create((id,inv,data)->new ComputerMenu(id,inv,data.readBlockPos())));
    public static final DeferredRegister<CreativeModeTab> TABS=DeferredRegister.create(Registries.CREATIVE_MODE_TAB,ID);
    public static final DeferredHolder<CreativeModeTab,CreativeModeTab> TAB=TABS.register("multimedia",()->CreativeModeTab.builder(CreativeModeTab.Row.TOP,0).title(net.minecraft.network.chat.Component.translatable("itemGroup.custommusic")).icon(()->new ItemStack(COMPUTER_ITEM.get())).withTabsBefore(CreativeModeTabs.FUNCTIONAL_BLOCKS).displayItems((params,out)->{for(var item:ITEMS.getEntries())out.accept(item.get());}).build());    public static final DeferredBlock<WirelessBlock> TRANSMITTER=BLOCKS.register("wireless_transmitter",()->new WirelessBlock(BlockBehaviour.Properties.of().strength(3)));
    public static final DeferredBlock<WirelessBlock> RECEIVER_BLOCK=BLOCKS.register("wireless_receiver",()->new WirelessBlock(BlockBehaviour.Properties.of().strength(3)));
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
    public static final DeferredHolder<MenuType<?>, MenuType<EngineeringMenu>> ENGINEERING_MENU = MENUS.register("engineering", () -> IMenuTypeExtension.create((id, inv, data) -> new EngineeringMenu(id, inv, data.readBlockPos())));
    public static final DeferredItem<BlockItem> WRITER_ITEM = ITEMS.registerSimpleBlockItem(WRITER);
    public static final DeferredItem<BlockItem> PLAYER_ITEM = ITEMS.registerSimpleBlockItem(PLAYER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MusicEntity>> ENTITY =
        ENTITIES.register("music", () -> BlockEntityType.Builder.of(MusicEntity::new, WRITER.get(), PLAYER.get(), RADIO.get()).build(null));
    public static final DeferredHolder<MenuType<?>, MenuType<MusicMenu>> MENU =
        MENUS.register("music", () -> IMenuTypeExtension.create((id, inv, data) ->
            new MusicMenu(id, inv, (MusicEntity) inv.player.level().getBlockEntity(data.readBlockPos()))));

    public CustomMusic(IEventBus bus,net.neoforged.fml.ModContainer container) {
        container.registerConfig(net.neoforged.fml.config.ModConfig.Type.SERVER,ru.custommusic.network.AudioNetworkConfig.SPEC,"custommusic-audio-network.toml");
        bus.addListener((net.neoforged.fml.event.config.ModConfigEvent.Reloading event)->{if(event.getConfig().getSpec()==ru.custommusic.network.AudioNetworkConfig.SPEC)ru.custommusic.network.AudioNetworks.reloadLimits();});
        TABS.register(bus); RECIPE_TYPES.register(bus); RECIPE_SERIALIZERS.register(bus); BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus); MENUS.register(bus);
        bus.addListener(Network::register);
    }
}
