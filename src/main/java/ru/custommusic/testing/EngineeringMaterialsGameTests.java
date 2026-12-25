package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;

/** New materials/alternatives use real table transactions, no generated in-memory recipes. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class EngineeringMaterialsGameTests {
    private static final Map<String,String> ALTERNATIVES=Map.of(
       "component_case","chassis","component_computer","multimedia_computer","component_graphics","graphics_processor",
       "component_headset","headphones","component_power","advanced_power_supply","component_radio","receiver",
       "component_remote","pocket_remote","component_screen","display_matrix");
    private static final String PRICES="""
        cm_acoustic_damper audio 2 white_wool string*2 leather
        cm_backlight_strip video 2 glowstone_dust*2 glass copper_ingot
        cm_battery_pack computers 1 @cm_lithium_cell*2 @cm_power_capacitor*2 iron_nugget*4
        cm_chassis_rail tools 4 iron_ingot*3 copper_ingot
        cm_controller_pcb tools 1 @cm_input_matrix @circuit redstone
        cm_controller_shell tools 2 iron_nugget*4 #planks*2
        cm_cooling_fin computers 4 iron_ingot copper_ingot
        cm_cooling_module computers 1 @cm_cooling_fin*4 @circuit iron_nugget*2
        cm_cpu_die computers 2 quartz*2 gold_ingot
        cm_cpu_package computers 1 @cm_cpu_die @circuit gold_ingot
        cm_direction_sensor radio 1 iron_nugget*4 quartz redstone
        cm_display_driver video 1 @circuit quartz redstone
        cm_ferrite_core radio 2 iron_nugget*4 lapis_lazuli
        cm_haptic_motor tools 2 @coil iron_ingot redstone
        cm_input_matrix tools 2 redstone*2 gold_ingot paper
        cm_laptop_hinge tools 2 iron_nugget*4 copper_ingot
        cm_lens_element video 2 glass*2 amethyst_shard
        cm_lithium_cell computers 2 redstone*2 iron_ingot copper_ingot
        cm_locator_processor radio 1 @cm_cpu_die @circuit redstone
        cm_memory_board computers 1 @cm_memory_ic*4 @circuit gold_ingot
        cm_memory_ic computers 4 redstone*3 lapis_lazuli iron_nugget*2
        cm_motherboard computers 1 @cm_cpu_package @cm_memory_board @circuit
        cm_navigation_board radio 1 @cm_locator_processor @cm_input_matrix paper
        cm_optical_coupler video 1 @cm_lens_element*2 @optical_fiber*2
        cm_power_capacitor computers 4 paper copper_ingot redstone*2
        cm_power_regulator computers 1 @cm_power_capacitor*4 @coil @circuit
        cm_radio_filter radio 1 @cm_ferrite_core @coil copper_ingot
        cm_rf_module radio 1 @cm_radio_filter @circuit
        cm_switch_bank tools 1 @cm_thumbstick @cm_input_matrix stone_button
        cm_thumbstick tools 2 stone_button*2 iron_nugget*2 string
        component_case tools 1 @cm_chassis_rail*4 @cm_laptop_hinge*2 #planks*2
        component_computer computers 1 @cm_motherboard @chassis @memory_module @coil glass*2
        component_graphics computers 1 @cm_memory_board @cm_cooling_module diamond gold_ingot
        component_headset audio 1 @cm_acoustic_damper*2 @membrane*2 @coil*2 @circuit iron_nugget*2
        component_power computers 1 @cm_battery_pack @cm_power_regulator @circuit @coil
        component_radio radio 1 @cm_rf_module lapis_lazuli
        component_remote radio 1 @receiver @cm_controller_shell @cm_controller_pcb @cm_switch_bank @cm_haptic_motor
        component_screen video 1 @cm_display_driver @cm_backlight_strip*2 @cm_optical_coupler glass*4
        """;
    private static ResourceLocation id(String key){return ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,key);}
    private static Item item(String n){return BuiltInRegistries.ITEM.getOptional(n.startsWith("@")?id(n.substring(1)):ResourceLocation.withDefaultNamespace(n)).orElseThrow();}
    @GameTest(template="test_empty",batch="engineering_materials")
    public static void realComponentRecipesDebitExactAndReuseOriginalResultGate(GameTestHelper h){
        var level=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(p,CustomMusic.ENGINEERING.get().defaultBlockState());
        var actor=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"componentPrices"));actor.setPos(p.getCenter());
        var menu=new EngineeringMenu(1,actor.getInventory(),p);actor.containerMenu=menu;
        final TechnologyProgression graph;
        try { graph=TechnologyProgression.bundled(); }
        catch (java.io.IOException e) { throw new IllegalStateException("Bundled engineering research graph must load",e); }
        var ids=new HashSet<String>();var outputs=new HashSet<String>();
        for(var row:PRICES.strip().split("\n")){
          var cells=row.trim().split(" +");var key=cells[0];ids.add(key);
          var output=ALTERNATIVES.getOrDefault(key,key);outputs.add(output);
          int amount=Integer.parseInt(cells[2]);var expected=item("@"+output);
          int i=-1;for(int j=0;j<menu.recipes.size();j++)if(menu.recipes.get(j).id().equals(id(key)))i=j;
          h.assertTrue(i>=0&&menu.clickMenuButton(actor,i+1),"Actual registered recipe "+key);
          var recipe=menu.selected();
          h.assertTrue(recipe.result().is(expected)&&recipe.result().getCount()==amount&&recipe.category().equals(cells[1]),"Result/batch/category "+key);
          h.assertTrue(graph.recipeGates().stream().anyMatch(g->g.resultId().equals(id(output).toString())),"Result gate "+output);
          actor.getInventory().clearContent();menu.parts.clearContent();
          h.assertTrue(recipe.materials().size()==cells.length-3,"Exact material count "+key);
          for(int n=3;n<cells.length;n++){
            var price=cells[n].split("\\*");int count=price.length==1?1:Integer.parseInt(price[1]);
            var sample=price[0].equals("#planks")?Items.BIRCH_PLANKS:item(price[0]);
            var part=recipe.materials().get(n-3);
            var expectedInputs=price[0].equals("#planks")?Arrays.stream(Ingredient.of(ItemTags.PLANKS).getItems()).map(ItemStack::getItem).collect(java.util.stream.Collectors.toSet()):Set.of(sample);
            var accepted=Arrays.stream(part.ingredient().getItems()).map(ItemStack::getItem).collect(java.util.stream.Collectors.toSet());
            h.assertTrue(part.count()==count&&expectedInputs.equals(accepted),"Exact price "+key+" "+n);
            menu.parts.setItem(n-3,new ItemStack(sample,count));
          }
          for(int n=0;n<recipe.materials().size();n++){
            var current=menu.parts.getItem(n).copy();menu.parts.getItem(n).shrink(1);
            var before=menu.resources().stream().map(ItemStack::copy).toList();
            h.assertTrue(!menu.ready()&&!menu.clickMenuButton(actor,0),"Short stack rejected "+key);
            for(int j=0;j<before.size();j++)h.assertTrue(ItemStack.matches(before.get(j),menu.resources().get(j)),"No partial debit "+key);
            menu.parts.setItem(n,current);
          }
          h.assertTrue(menu.ready()&&menu.clickMenuButton(actor,0)&&menu.parts.isEmpty()&&actor.getInventory().countItem(expected)==amount,"Exact craft "+key);
          h.assertTrue(!menu.clickMenuButton(actor,0),"No free repeat "+key);
        }
        h.assertTrue(ids.size()==38&&outputs.size()==38&&outputs.containsAll(EngineeringComponents.IDS),"30 real components and 8 alternatives");
        h.succeed();
    }
}
