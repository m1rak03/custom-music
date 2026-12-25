package ru.custommusic.testing;

import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import java.util.*;
import ru.custommusic.*;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class EngineeringRecipeGameTests {
    @GameTest(template="test_empty")
    public static void recipesLoadedAndWorkbenchBlocked(GameTestHelper h){
        var manager=h.getLevel().getRecipeManager();
        for(String name:List.of("radio","writer","player","coil","circuit","membrane","antenna","chassis","receiver")){
            var id=net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,name);
            h.assertTrue(manager.byKey(id).orElseThrow().value() instanceof EngineeringRecipe,"Engineering recipe loaded: "+name);
            ItemStack output=manager.byKey(id).orElseThrow().value().getResultItem(h.getLevel().registryAccess());
            h.assertTrue(manager.getAllRecipesFor(RecipeType.CRAFTING).stream().noneMatch(r->r.value().getResultItem(h.getLevel().registryAccess()).is(output.getItem())),"No workbench bypass: "+name);
        }
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void overlappingMaterialsAllocateWithoutDoubleSpend(GameTestHelper h){
        var broad=Ingredient.of(Items.IRON_INGOT,Items.GOLD_INGOT);var narrow=Ingredient.of(Items.IRON_INGOT);
        var recipe=new EngineeringRecipe("tools",List.of(new EngineeringRecipe.Part(broad,2),new EngineeringRecipe.Part(narrow,2)),new ItemStack(Items.COMPASS));
        var insufficient=List.of(new ItemStack(Items.IRON_INGOT,2));
        h.assertTrue(recipe.consumption(insufficient)==null,"One stack cannot pay twice");
        var allocation=recipe.allocation(insufficient);
        h.assertTrue(!allocation.complete()&&Arrays.stream(allocation.supplied()).sum()==2
            &&Arrays.stream(allocation.supplied()).anyMatch(n->n<2),"The material panel must show an allocated shortage, not two green 2/2 rows");
        int[] used=recipe.consumption(List.of(new ItemStack(Items.IRON_INGOT,2),new ItemStack(Items.GOLD_INGOT,2),new ItemStack(Items.DIRT,12)));
        h.assertTrue(used!=null&&used[0]==2&&used[1]==2&&used[2]==0,"Alternative ingredients do not depend on inventory order");
        var full=recipe.allocation(List.of(new ItemStack(Items.IRON_INGOT,2),new ItemStack(Items.GOLD_INGOT,2)));
        h.assertTrue(full.complete()&&Arrays.equals(full.supplied(),new int[]{2,2}),"Exact max-flow reassignment makes both visible rows payable");
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void recipeNetworkAndJsonRoundTrip(GameTestHelper h){
        var recipe=(EngineeringRecipe)h.getLevel().getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"radio")).orElseThrow().value();
        var ops=h.getLevel().registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var json=EngineeringRecipe.CODEC.codec().encodeStart(ops,recipe).getOrThrow();
        var copy=EngineeringRecipe.CODEC.codec().parse(ops,json).getOrThrow();
        h.assertTrue(copy.materials().size()==6&&copy.result().is(CustomMusic.RADIO_ITEM.get()),"Datapack codec round trip");
        var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
        try{
            var codec=new EngineeringRecipe.Serializer().streamCodec();
            codec.encode(buffer,copy);
            var decoded=codec.decode(buffer);
            h.assertTrue(decoded.category().equals("radio") && ItemStack.matches(copy.result(),decoded.result())
                    && decoded.materials().stream().map(EngineeringRecipe.Part::count).toList().equals(List.of(2,2,1,1,1,1)),
                    "Client receives the full P2 radio price and output");
            for(int i=0;i<copy.materials().size();i++) {
                var a=Arrays.stream(copy.materials().get(i).ingredient().getItems()).map(ItemStack::getItem).toList();
                var b=Arrays.stream(decoded.materials().get(i).ingredient().getItems()).map(ItemStack::getItem).toList();
                h.assertTrue(a.equals(b),"Network round trip preserves material identity and order: "+i);
            }
        }finally{buffer.release();}
        var bad=json.deepCopy().getAsJsonObject();bad.addProperty("category","invalid");h.assertTrue(EngineeringRecipe.CODEC.codec().parse(ops,bad).error().isPresent(),"Unknown categories rejected");h.succeed();
    }
}
