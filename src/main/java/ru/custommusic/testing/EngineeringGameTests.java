package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.custommusic.*;
import java.util.UUID;

@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public class EngineeringGameTests {
    @GameTest(template = "test_empty")
    public static void sealedRadioAndSavedItem(GameTestHelper helper) {
        BlockPos relative=new BlockPos(1,1,1), pos=helper.absolutePos(relative);
        helper.setBlock(relative,CustomMusic.RADIO.get());
        MusicEntity entity=(MusicEntity)helper.getLevel().getBlockEntity(pos);
        ItemStack recording=new ItemStack(CustomMusic.DISC.get());String id=UUID.randomUUID().toString();
        DiscData.write(recording,id,"Saved radio",60000);entity.setItem(0,recording);
        TestPlayer player=new TestPlayer(helper.getLevel());player.setPos(pos.getX(),pos.getY(),pos.getZ());
        MusicMenu menu=new MusicMenu(2,player.getInventory(),entity);
        helper.assertTrue(!menu.getSlot(0).mayPickup(player) && !menu.getSlot(0).mayPlace(recording),"Radio storage is sealed");
        helper.assertTrue(menu.quickMoveStack(player,0).isEmpty(),"Radio cannot produce free blank discs");
        entity.action(3,19);helper.assertTrue(entity.selected==0,"Radio rejects nonexistent slots");
        var drops=net.minecraft.world.level.block.Block.getDrops(entity.getBlockState(),helper.getLevel(),pos,entity);
        var radio=drops.stream().filter(s->s.is(CustomMusic.RADIO_ITEM.get())).findFirst().orElseThrow();
        var data=radio.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA);
        helper.assertTrue(data!=null && data.copyTag().getList("Items",10).size()==1,"Dropped radio preserves its recording");
        if(net.neoforged.fml.ModList.get().isLoaded("create")) {
            helper.assertTrue(helper.getLevel().getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("custommusic","create_coil")).isPresent(),"Conditional Create engineering recipe loads");
        }
        helper.succeed();
    }
    /** A connected synthetic player; FakePlayer's dummy connection otherwise looks disconnected to clearContainer. */
    private static final class TestPlayer extends FakePlayer {
        TestPlayer(ServerLevel level) { super(level, new GameProfile(UUID.randomUUID(), "engineering-test")); }
        @Override public boolean hasDisconnected() { return false; }
    }
    private record Setup(TestPlayer player, EngineeringMenu menu, BlockPos pos) {}
    private static Setup setup(GameTestHelper helper) {
        BlockPos relative = new BlockPos(1, 1, 1), pos = helper.absolutePos(relative);
        helper.setBlock(relative, CustomMusic.ENGINEERING.get());
        TestPlayer player = new TestPlayer(helper.getLevel());
        player.setPos(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        return new Setup(player, new EngineeringMenu(1, player.getInventory(), pos), pos);
    }
    /** Stage the price the open, synchronized table actually displays (also respects datapacks). */
    private static void fill(EngineeringMenu menu, int extra) {
        var recipe = menu.selected();
        for (int i = 0; i < recipe.materials().size(); i++) {
            var part = recipe.materials().get(i);
            var stack = part.ingredient().getItems()[0].copyWithCount(part.count() + extra);
            menu.parts.setItem(i, stack);
        }
    }
    @GameTest(template = "test_empty")
    public static void assemblyConsumesExactComponents(GameTestHelper helper) {
        Setup s = setup(helper); fill(s.menu, 1);
        helper.assertTrue(s.menu.ready(), "Complete component set must be ready");
        helper.assertTrue(!s.menu.clickMenuButton(s.player, 99), "Unknown action cannot assemble radio");
        helper.assertTrue(s.menu.clickMenuButton(s.player, 0), "Engineering table assembles radio");
        for (int i = 0; i < 6; i++) helper.assertTrue(s.menu.parts.getItem(i).getCount() == 1, "Only exact required quantities are consumed");
        helper.assertTrue(s.player.getInventory().countItem(CustomMusic.RADIO_ITEM.get()) == 1, "Exactly one radio must be produced");
        helper.assertTrue(!s.menu.clickMenuButton(s.player, 0), "Duplicate click cannot craft without components");
        helper.assertTrue(s.player.getInventory().countItem(CustomMusic.RADIO_ITEM.get()) == 1, "Duplicate click cannot duplicate radio");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void invalidAssemblyPreservesComponents(GameTestHelper helper) {
        Setup s = setup(helper); fill(s.menu, 0);
        s.menu.parts.getItem(0).shrink(1);
        helper.assertTrue(!s.menu.ready() && !s.menu.clickMenuButton(s.player, 0), "Missing coil must reject assembly");
        for (int i = 1; i < 6; i++) helper.assertTrue(s.menu.parts.getItem(i).getCount() == s.menu.selected().materials().get(i).count(), "Failed assembly cannot consume other components");
        s.menu.parts.setItem(0, new ItemStack(Items.DIRT, 64));
        helper.assertTrue(!s.menu.ready() && !s.menu.clickMenuButton(s.player, 0), "Incorrect material must reject assembly");
        fill(s.menu, 0); s.player.setPos(s.pos.getX() + 20, s.pos.getY(), s.pos.getZ());
        helper.assertTrue(!s.menu.clickMenuButton(s.player, 0), "Remote assembly must be rejected");
        s.player.setPos(s.pos.getX(), s.pos.getY(), s.pos.getZ());
        helper.getLevel().removeBlock(s.pos, false);
        helper.assertTrue(!s.menu.clickMenuButton(s.player, 0), "Destroyed engineering table cannot assemble");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void closingReturnsComponentsExactlyOnce(GameTestHelper helper) {
        Setup s = setup(helper); fill(s.menu, 0);
        s.menu.removed(s.player);
        helper.assertTrue(s.menu.parts.isEmpty(), "Closed table cannot keep temporary components");
        var parts = s.menu.selected().materials();
        for (int i = 0; i < parts.size(); i++) helper.assertTrue(s.player.getInventory().countItem(parts.get(i).ingredient().getItems()[0].getItem()) == parts.get(i).count(), "Closing returns unspent components");
        s.menu.removed(s.player);
        for (int i = 0; i < parts.size(); i++) helper.assertTrue(s.player.getInventory().countItem(parts.get(i).ingredient().getItems()[0].getItem()) == parts.get(i).count(), "Repeated close cannot duplicate components");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void fullInventoryDropsAssembledRadio(GameTestHelper helper) {
        Setup s = setup(helper); fill(s.menu, 0);
        for (int i = 0; i < 36; i++) s.player.getInventory().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
        helper.assertTrue(s.menu.clickMenuButton(s.player, 0), "Full inventory does not destroy successful assembly");
        helper.assertTrue(s.menu.parts.isEmpty(), "Successful assembly consumes components");
        long count = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(s.pos).inflate(2)).stream()
            .filter(e -> e.getItem().is(CustomMusic.RADIO_ITEM.get())).mapToLong(e -> e.getItem().getCount()).sum();
        helper.assertTrue(count == 1, "Assembled radio is dropped rather than lost");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void radioHasNoOrdinaryCraftingRecipe(GameTestHelper helper) {
        boolean ordinary = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
            .anyMatch(recipe -> recipe.value().getResultItem(helper.getLevel().registryAccess()).is(CustomMusic.RADIO_ITEM.get()));
        helper.assertTrue(!ordinary, "Radio must require engineering table rather than ordinary crafting");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void radioPlaybackAndPersistence(GameTestHelper helper) {
        BlockPos relative = new BlockPos(1, 1, 1);
        helper.setBlock(relative, CustomMusic.RADIO.get());
        MusicEntity radio = (MusicEntity)helper.getLevel().getBlockEntity(helper.absolutePos(relative));
        helper.assertTrue(radio != null && radio.radio() && !radio.writer() && radio.getContainerSize() == 1, "Radio is a one-track player");
        ItemStack recording = new ItemStack(CustomMusic.DISC.get());
        String id = UUID.randomUUID().toString(); DiscData.write(recording, id, "Internet recording", 40000);
        radio.setItem(0, recording); radio.action(3, 0); radio.action(4, 10); radio.action(5, 37); radio.action(6, 6);
        helper.assertTrue(radio.playing && radio.position() == 10000, "Radio supports playback and seek");
        var saved = radio.saveWithoutMetadata(helper.getLevel().registryAccess());
        MusicEntity restored = new MusicEntity(radio.getBlockPos(), radio.getBlockState());
        restored.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(restored.radio() && restored.playing && restored.volumePercent == 37 && restored.bassDb == 6, "Radio playback and mixer persist");
        helper.assertTrue(DiscData.id(restored.getItem(0)).equals(id), "Radio track persists");
        radio.offsetMs = 40000; MusicEntity.tick(helper.getLevel(), radio.getBlockPos(), radio.getBlockState(), radio);
        helper.assertTrue(radio.playing && radio.selected == 0 && radio.position() == 0, "Single-track radio loops its recording");
        radio.action(0, 0); helper.assertTrue(!radio.playing, "Radio pauses");
        helper.succeed();
    }
    @GameTest(template = "test_empty")
    public static void inventoryCraftAndSelection(GameTestHelper helper) {
        Setup s=setup(helper);var parts=s.menu.selected().materials();
        for(int i=0;i<parts.size();i++){var part=parts.get(i);s.player.getInventory().setItem(i,part.ingredient().getItems()[0].copyWithCount(part.count()));}
        helper.assertTrue(s.menu.ready()&&s.menu.clickMenuButton(s.player,0),"Craft uses inventory without staging");
        helper.assertTrue(!s.menu.clickMenuButton(s.player,0),"Repeated packet cannot duplicate output");
        helper.assertTrue(!s.menu.clickMenuButton(s.player,Integer.MAX_VALUE),"Invalid recipe selection rejected");
        int writer=-1;for(int i=0;i<s.menu.recipes.size();i++)if(s.menu.recipes.get(i).value().result().is(CustomMusic.WRITER_ITEM.get()))writer=i;
        helper.assertTrue(writer>=0&&s.menu.clickMenuButton(s.player,writer+1),"Select another recipe");
        helper.assertTrue(s.menu.selected().result().is(CustomMusic.WRITER_ITEM.get()),"Selected recipe controls output");
        helper.assertTrue(!s.menu.ready()&&!s.menu.clickMenuButton(s.player,0),"Other recipe requires its own materials");helper.succeed();
    }}
