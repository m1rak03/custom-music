package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.custommusic.*;

/** Exercise shipped P2 prices through the loaded table, not by re-reading its own JSON as the oracle. */
@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class EngineeringBalanceGameTests {
    // Columns: recipe, category, output batch, ingredients in display order.
    // @ = custommusic; other names = minecraft; # = tag; / = alternatives; *=quantity.
    private static final String PRICES = """
            advanced_power_supply computers 1 @circuit*2 @coil*2 copper_ingot*3 redstone*4
            antenna radio 1 copper_ingot*3 iron_nugget*2
            audio_amplifier audio 1 @chassis @coil*3 @circuit*2 @advanced_power_supply
            audio_cable cables 8 copper_ingot*2 string/dried_kelp redstone
            audio_controller audio 1 @chassis @circuit*3 @receiver lever*2
            aurora_console computers 1 @chassis @graphics_processor @cm_motherboard @control_chipset @cm_cooling_module @advanced_power_supply
            chassis tools 1 iron_ingot*4 copper_ingot*2 #planks*2
            cinema_controller video 1 @receiver @circuit*2 lever*2 iron_ingot*2
            cinema_light video 1 iron_ingot glass*2 torch redstone
            cinema_projector video 1 @chassis @circuit*3 amethyst_shard*2 glass*3 torch*2
            circuit tools 2 copper_ingot*2 redstone*2 paper
            coil audio 2 copper_ingot*3 string
            computer_monitor computers 1 @circuit glass*2
            computer_tower computers 1 @chassis @memory_module*2 @circuit @coil
            concert_speaker audio 1 @chassis @coil*4 @membrane*3 @circuit*2 @advanced_power_supply
            console_gamepad computers 1 @cm_controller_pcb @cm_controller_shell @receiver @cm_thumbstick*2 @cm_haptic_motor
            control_chipset computers 1 @graphics_processor @memory_module @circuit*2 quartz*2
            create_coil audio 6 copper_block
            create_membrane audio 4 phantom_membrane
            display_matrix video 1 glass*6 amethyst_shard*2 @optical_fiber*2 @circuit*2
            dj_controller audio 1 @chassis @circuit*3 @receiver comparator*2 @audio_cable*2
            ember_console computers 1 @reinforced_frame @graphics_processor @cm_motherboard @control_chipset @cm_cooling_module @advanced_power_supply
            graphics_processor computers 1 @memory_module @circuit*2 diamond gold_ingot*2
            headphone_finish tools 1 iron_nugget*3 copper_ingot paper
            headphones audio 1 @membrane*2 @coil*2 @circuit string*2 iron_nugget*4
            home_speaker audio 1 @chassis @coil*2 @membrane @circuit #planks*2
            large_monitor video 1 @chassis @display_matrix*2 @circuit glass_pane*4 @media_cable*2
            large_tv video 1 @chassis @display_matrix*2 @receiver @circuit*2 glass_pane*6
            line_array_speaker audio 1 @chassis @coil*6 @membrane*4 @circuit*3 @advanced_power_supply @reinforced_frame
            media_cable cables 8 @audio_cable*4 lapis_lazuli copper_ingot
            medium_tv video 1 @chassis @display_matrix @receiver @circuit glass_pane*4
            membrane audio 2 paper*2 leather string
            memory_module computers 1 @circuit*2 redstone*3 lapis_lazuli iron_nugget*2
            multimedia_computer computers 1 @chassis @memory_module*2 @circuit*2 @coil glass*2
            old_tv video 1 @chassis @circuit glass_pane*3 @coil redstone
            old_tv_channels video 1 @chassis @circuit glass_pane*3 @coil @receiver
            optical_fiber cables 4 glass*3 lapis_lazuli copper_ingot
            outdoor_speaker audio 1 @chassis @coil*3 @membrane*2 @circuit copper_ingot*4
            player audio 1 note_block iron_ingot*2 copper_ingot*2
            pocket_remote radio 1 @receiver @circuit iron_nugget*2 stone_button*3
            portable_music_player audio 1 @player @cm_battery_pack @membrane @coil @cm_controller_shell
            portable_laptop computers 1 @computer_tower @computer_monitor @cm_memory_board @cm_battery_pack @cm_laptop_hinge*2
            projection_screen video 8 white_wool*2 iron_nugget*4 string*2
            radio radio 1 @coil*2 @circuit*2 @membrane @antenna @chassis @receiver
            receiver radio 1 @circuit @coil lapis_lazuli
            reinforced_frame video 1 iron_ingot*6 copper_ingot*2 iron_nugget*4
            schedule_controller tools 1 clock @chassis @circuit*2 @receiver
            server_storage computers 1 @chassis @memory_module*3 @circuit iron_ingot*2
            small_speaker audio 1 @coil @membrane @circuit #planks*2
            small_tv video 1 @chassis @circuit*2 glass_pane*4 lapis_lazuli*2
            structure_locator tools 1 compass @cm_rf_module @chassis @display_matrix @cm_direction_sensor @cm_navigation_board
            subwoofer audio 1 @chassis @coil*3 @membrane*3 @circuit #planks*4
            touch_sensor video 1 @display_matrix @circuit quartz*2 redstone*2
            wall_speaker audio 1 @chassis @coil*2 @membrane @circuit iron_ingot*2
            web_display_panel video 1 @display_matrix @touch_sensor @control_chipset @advanced_power_supply @reinforced_frame glass*2
            web_keyboard computers 1 @control_chipset @reinforced_frame @optical_fiber*2 @circuit*2 stone_button*4
            wireless_receiver radio 1 @antenna @receiver @circuit copper_ingot*2
            wireless_transmitter radio 1 @antenna @receiver @circuit @coil*2 redstone*2
            writer audio 1 note_block iron_ingot*3 copper_ingot*2 redstone*2 lever
            """;

    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(CustomMusic.ID, name); }
    private static Item item(String name) {
        var key = name.startsWith("@") ? id(name.substring(1)) : ResourceLocation.withDefaultNamespace(name);
        return BuiltInRegistries.ITEM.getOptional(key).orElseThrow();
    }

    private record PricePart(Set<Item> types, Item sample, int count) {
        static PricePart parse(String token) {
            var halves = token.split("\\*");
            int n = halves.length == 1 ? 1 : Integer.parseInt(halves[1]);
            if (halves[0].equals("#planks")) {
                var items = Arrays.stream(Ingredient.of(ItemTags.PLANKS).getItems()).map(ItemStack::getItem).collect(Collectors.toSet());
                return new PricePart(items, Items.BIRCH_PLANKS, n);
            }
            List<Item> alternatives = Arrays.stream(halves[0].split("/")).map(EngineeringBalanceGameTests::item).toList();
            return new PricePart(Set.copyOf(alternatives), alternatives.getFirst(), n);
        }
    }

    @GameTest(template="test_empty")
    public static void everyShippedPriceCraftsExactlyOnceAndRejectsEachShortage(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos, CustomMusic.ENGINEERING.get().defaultBlockState());
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "balanceTests"));
        player.setPos(pos.getCenter());
        var menu = new EngineeringMenu(1, player.getInventory(), pos);
        player.containerMenu = menu;
        var indices = new HashMap<ResourceLocation,Integer>();
        for (int i=0; i<menu.recipes.size(); i++) {
            var key = menu.recipes.get(i).id();
            if (key.getNamespace().equals(CustomMusic.ID) && !Set.of("cm_acoustic_damper","cm_backlight_strip","cm_battery_pack","cm_chassis_rail","cm_controller_pcb","cm_controller_shell","cm_cooling_fin","cm_cooling_module","cm_cpu_die","cm_cpu_package","cm_direction_sensor","cm_display_driver","cm_ferrite_core","cm_haptic_motor","cm_input_matrix","cm_laptop_hinge","cm_lens_element","cm_lithium_cell","cm_locator_processor","cm_memory_board","cm_memory_ic","cm_motherboard","cm_navigation_board","cm_optical_coupler","cm_power_capacitor","cm_power_regulator","cm_radio_filter","cm_rf_module","cm_switch_bank","cm_thumbstick","component_case","component_computer","component_graphics","component_headset","component_power","component_radio","component_remote","component_screen").contains(key.getPath())) indices.put(key, i);
        }
        boolean create = ModList.get().isLoaded("create");
        var retired=Set.of("computer_tower","computer_monitor","portable_laptop","dj_controller","cinema_light","schedule_controller","wireless_transmitter","wireless_receiver");
        var tested = new HashSet<ResourceLocation>();
        var outputs = new HashSet<Item>();
        for (String line : PRICES.strip().lines().toList()) {
            var row = line.trim().split(" +");
            var key = id(row[0]);
            boolean optional = row[0].startsWith("create_");
            if (optional && !create) {
                h.assertTrue(!indices.containsKey(key) && level.getRecipeManager().byKey(key).isEmpty(), "Create absent: " + key);
                continue;
            }
            if(retired.contains(row[0])){
                var historic=(EngineeringRecipe)level.getRecipeManager().byKey(key).orElseThrow().value();
                var expected=item("@"+row[0]);var costs=Arrays.stream(row).skip(3).map(PricePart::parse).toList();
                h.assertTrue(historic.result().is(expected)&&historic.result().getCount()==Integer.parseInt(row[2])
                    &&historic.category().equals(row[1])&&historic.materials().size()==costs.size(),"Historical recipe has exact category and output: "+key);
                for(int i=0;i<costs.size();i++){
                    var cost=costs.get(i);var part=historic.materials().get(i);
                    h.assertTrue(cost.count()==part.count()&&cost.types().equals(Arrays.stream(part.ingredient().getItems()).map(ItemStack::getItem).collect(Collectors.toSet())),"Historical material price remains unchanged: "+key);
                }
                h.assertTrue(CustomMusic.retiredCatalogueItem(expected)&&!indices.containsKey(key)&&menu.recipes.stream().noneMatch(holder->holder.value().result().is(expected)),"No retired device output in current engineering menu or an alias: "+key);
                continue;
            }
            h.assertTrue(indices.containsKey(key) && tested.add(key), "Unique, loaded recipe: " + key);
            h.assertTrue(menu.clickMenuButton(player, indices.get(key)+1), "Menu selects " + key);
            var recipe = menu.selected();
            var expected = item("@" + (optional ? row[0].substring("create_".length()) : row[0]));
            var batch = Integer.parseInt(row[2]);
            h.assertTrue(recipe.result().is(expected) && recipe.result().getCount()==batch && recipe.category().equals(row[1]), "Result, batch, category: " + key);
            h.assertTrue(!CustomMusic.retiredCatalogueItem(expected),"Active output must not be retired: "+key);
            outputs.add(expected);
            var costs = Arrays.stream(row).skip(3).map(PricePart::parse).toList();
            h.assertTrue(recipe.materials().size()==costs.size(), "Exact number of input groups: " + key);
            player.getInventory().clearContent();
            menu.parts.clearContent();
            for (int i=0; i<costs.size(); i++) {
                var cost = costs.get(i);
                var part = recipe.materials().get(i);
                var accepted = Arrays.stream(part.ingredient().getItems()).map(ItemStack::getItem).collect(Collectors.toSet());
                h.assertTrue(cost.count()==part.count() && cost.types().equals(accepted), "Price and complete ingredient choices: " + key + " group " + i);
                menu.parts.setItem(i, new ItemStack(cost.sample(), cost.count()));
            }
            // Every independently required input must block a one-short purchase without touching any stack.
            for (int i=0; i<costs.size(); i++) {
                var cost = costs.get(i);
                menu.parts.setItem(i, new ItemStack(cost.sample(), cost.count()-1));
                var before = menu.resources().stream().map(ItemStack::copy).toList();
                h.assertTrue(!menu.ready() && !menu.clickMenuButton(player,0), "One short in group " + i + " rejects " + key);
                var after = menu.resources();
                for (int s=0; s<before.size(); s++) h.assertTrue(ItemStack.matches(before.get(s), after.get(s)), "Rejected purchase leaves slot " + s + " unchanged: " + key);
                menu.parts.setItem(i, new ItemStack(cost.sample(), cost.count()));
            }
            player.getInventory().setItem(35, new ItemStack(Items.DIRT, 7));
            h.assertTrue(menu.ready() && menu.clickMenuButton(player,0), "Real table builds " + key);
            h.assertTrue(menu.parts.isEmpty() && player.getInventory().countItem(expected)==batch && player.getInventory().countItem(Items.DIRT)==7, "Exact debit and grant; unrelated stack intact: " + key);
            h.assertTrue(!menu.clickMenuButton(player,0) && player.getInventory().countItem(expected)==batch, "No free repeat for " + key);
        }
        h.assertTrue(tested.equals(indices.keySet()) && tested.size()==(create ? 51 : 49) && outputs.size()==49, "All active non-A3 prices exercised; standalone recipe restored; eight retired device recipes kept historical, not menu");
        outputs.add(CustomMusic.TRANSMITTER_ITEM.get());outputs.add(CustomMusic.WIRELESS_RECEIVER_ITEM.get());
        for (String id : EngineeringComponents.IDS) outputs.add(item("@"+id));
        for (var holder : level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING)) {
            var result = holder.value().getResultItem(level.registryAccess());
            h.assertTrue(!outputs.contains(result.getItem()), "No ordinary workbench bypass from " + holder.id());
        }
        h.succeed();
    }

    private static CraftingInput grid(Item... items) {
        return CraftingInput.of(3, 3, Arrays.stream(items).map(i -> i==Items.AIR ? ItemStack.EMPTY : new ItemStack(i)).toList());
    }
    private static void uniqueCraft(GameTestHelper h, CraftingInput input, ResourceLocation expectedId, Item output) {
        var level = h.getLevel();
        var matches = level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream().filter(r -> r.value().matches(input,level)).toList();
        h.assertTrue(matches.size()==1 && matches.getFirst().id().equals(expectedId), "Unique vanilla crafting-grid match: expected " + expectedId + ", got " + matches.stream().map(RecipeHolder::id).toList());
        var result = matches.getFirst().value().assemble(input, level.registryAccess());
        h.assertTrue(result.is(output) && result.getCount()==1, "Exactly one output from grid: " + expectedId);
    }
    @GameTest(template="test_empty")
    public static void vanillaCompassDiscBookAndMixedWoodTableUseDistinctRealGrids(GameTestHelper h) {
        var empty=Items.AIR; var iron=Items.IRON_INGOT; var dust=Items.REDSTONE;
        uniqueCraft(h,grid(empty,iron,empty, iron,dust,iron, empty,iron,empty),ResourceLocation.withDefaultNamespace("compass"),Items.COMPASS);
        uniqueCraft(h,grid(empty,empty,iron, empty,empty,dust, empty,empty,iron),id("disc"),item("@disc"));
        for (Item ink : List.of(Items.RED_DYE,dust))
            uniqueCraft(h,grid(empty,empty,empty, empty,ink,empty, Items.BOOK,empty,empty),id("guide_book"),item("@guide_book"));
        uniqueCraft(h,grid(iron,empty,iron, Items.OAK_PLANKS,Items.CRAFTING_TABLE,Items.BIRCH_PLANKS, Items.BAMBOO_PLANKS,empty,Items.CRIMSON_PLANKS),id("engineering_table"),item("@engineering_table"));
        h.succeed();
    }
}
