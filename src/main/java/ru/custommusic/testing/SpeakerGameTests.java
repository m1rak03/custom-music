package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import java.util.UUID;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public class SpeakerGameTests {
    @GameTest(template="test_empty")
    public static void settingsAndLinkPersist(GameTestHelper h){
        BlockPos relative=new BlockPos(1,1,1),pos=h.absolutePos(relative);h.setBlock(relative,CustomMusic.SMALL_SPEAKER.get());h.setBlock(relative.offset(2,0,0),CustomMusic.PLAYER.get());h.setBlock(relative.offset(1,0,0),CustomMusic.AUDIO_CABLE.get());var speaker=(SpeakerEntity)h.getLevel().getBlockEntity(pos);speaker.cycleSource();h.assertTrue(speaker.sourceEntity()!=null,"Speaker finds player");speaker.enabled=false;speaker.volumePercent=30;
        var copy=new SpeakerEntity(pos,speaker.getBlockState());copy.loadWithComponents(speaker.saveWithoutMetadata(h.getLevel().registryAccess()),h.getLevel().registryAccess());h.assertTrue(!copy.enabled&&copy.volumePercent==30&&copy.source.equals(speaker.source),"Power, volume, source persist in world NBT");
        CompoundTag invalid=new CompoundTag();invalid.putInt("Volume",999);copy.loadWithComponents(invalid,h.getLevel().registryAccess());h.assertTrue(copy.volumePercent==100&&copy.enabled,"Invalid volume clamped and legacy defaults safe");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void controlsValidatedAndMissingSourceSafe(GameTestHelper h){
        BlockPos relative=new BlockPos(1,1,1),pos=h.absolutePos(relative);h.setBlock(relative,CustomMusic.SMALL_SPEAKER.get());h.setBlock(relative.offset(2,0,0),CustomMusic.PLAYER.get());h.setBlock(relative.offset(1,0,0),CustomMusic.AUDIO_CABLE.get());var speaker=(SpeakerEntity)h.getLevel().getBlockEntity(pos);var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"speaker-test"));p.setPos(pos.getX(),pos.getY(),pos.getZ());var menu=new SpeakerMenu(1,p.getInventory(),speaker);
        h.assertTrue(menu.clickMenuButton(p,3)&&speaker.sourceEntity()!=null,"Source selected on server");h.assertTrue(menu.clickMenuButton(p,0)&&!speaker.enabled,"Power switch");for(int i=0;i<20;i++)menu.clickMenuButton(p,1);h.assertTrue(speaker.volumePercent==0,"Volume clamps at zero");for(int i=0;i<20;i++)menu.clickMenuButton(p,2);h.assertTrue(speaker.volumePercent==100,"Volume clamps at 100");
        h.assertTrue(!menu.clickMenuButton(p,999),"Invalid action rejected");p.setPos(pos.getX()+20,pos.getY(),pos.getZ());h.assertTrue(!menu.clickMenuButton(p,0)&&!speaker.enabled,"Remote control rejected");p.setPos(pos.getX(),pos.getY(),pos.getZ());h.getLevel().removeBlock(speaker.source,false);h.assertTrue(speaker.sourceEntity()==null,"Destroyed source stops routing");h.assertTrue(menu.clickMenuButton(p,4)&&speaker.source==null,"Unlink works");speaker.source=pos.offset(100,0,0);h.assertTrue(speaker.sourceEntity()==null,"Unloaded/remote source not force loaded");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void speakerOnlyCraftsInEngineeringTable(GameTestHelper h){
        var manager=h.getLevel().getRecipeManager();var recipe=manager.byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"small_speaker")).orElseThrow();h.assertTrue(recipe.value() instanceof EngineeringRecipe,"Engineering recipe registered");h.assertTrue(manager.getAllRecipesFor(RecipeType.CRAFTING).stream().noneMatch(r->r.value().getResultItem(h.getLevel().registryAccess()).is(CustomMusic.SMALL_SPEAKER_ITEM.get())),"No crafting table recipe");h.assertTrue(SpeakerEntity.RANGE==16,"Default audible range is 16");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void engineeringCraftConsumesSpeakerParts(GameTestHelper h){
        BlockPos relative=new BlockPos(1,1,1),pos=h.absolutePos(relative);h.setBlock(relative,CustomMusic.ENGINEERING.get());var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"speaker-craft"));p.setPos(pos.getX(),pos.getY(),pos.getZ());var menu=new EngineeringMenu(1,p.getInventory(),pos);
        int index=-1;for(int i=0;i<menu.recipes.size();i++)if(menu.recipes.get(i).value().result().is(CustomMusic.SMALL_SPEAKER_ITEM.get()))index=i;
        h.assertTrue(index>=0&&menu.clickMenuButton(p,index+1),"Speaker is selectable in engineering table");var recipe=menu.selected();for(int i=0;i<recipe.materials().size();i++){var part=recipe.materials().get(i);var stack=part.ingredient().getItems()[0].copy();stack.setCount(part.count());p.getInventory().setItem(i,stack);}
        h.assertTrue(menu.ready()&&menu.clickMenuButton(p,0),"Speaker craft succeeds");h.assertTrue(p.getInventory().countItem(CustomMusic.SMALL_SPEAKER_ITEM.get())==1,"Exactly one speaker granted");h.assertTrue(!menu.clickMenuButton(p,0),"Repeated request cannot duplicate speaker");h.succeed();
    }}
