package ru.custommusic.testing;
import ru.custommusic.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ComputerGameTests {
 @GameTest(template="test_empty") public static void desktopSettingsAndNetworkTransport(GameTestHelper h){var l=h.getLevel();var b=h.absolutePos(new BlockPos(1,1,1));l.setBlockAndUpdate(b,CustomMusic.COMPUTER.get().defaultBlockState());l.setBlockAndUpdate(b.east(),CustomMusic.AUDIO_CABLE.get().defaultBlockState());l.setBlockAndUpdate(b.east(2),CustomMusic.PLAYER.get().defaultBlockState());var c=(ComputerEntity)l.getBlockEntity(b);var p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"pc-owner"));c.owner=p.getUUID();p.setPos(b.getX(),b.getY(),b.getZ());var m=new ComputerMenu(1,p.getInventory(),b);h.assertTrue(m.clickMenuButton(p,0)&&c.powered,"Power on");c.refresh();h.assertTrue(c.devices.size()==1,"Desktop lists connected external devices");var source=(MusicEntity)l.getBlockEntity(b.east(2));var disc=new net.minecraft.world.item.ItemStack(CustomMusic.DISC.get());DiscData.write(disc,UUID.randomUUID().toString(),"Desktop track",60000);source.setItem(0,disc);m.clickMenuButton(p,10);h.assertTrue(source.playing,"Music application starts existing source");
 h.assertTrue(m.clickMenuButton(p,25)&&!source.playing,"Pause transport must reach the server");
 h.assertTrue(m.clickMenuButton(p,24)&&source.playing,"Play transport must resume the source");
 h.assertTrue(m.clickMenuButton(p,26)&&!source.playing&&source.position()==0,"Stop transport must reset the source");
 h.assertTrue(m.clickMenuButton(p,24)&&source.playing,"Play after Stop restarts the track");
 h.assertTrue(m.clickMenuButton(p,13)&&source.volumePercent==90,"Computer volume is changed server-side");
 h.assertTrue(m.clickMenuButton(p,14)&&source.volumePercent==100,"Computer volume can be restored");
 m.clickMenuButton(p,16);m.clickMenuButton(p,2);
 h.assertTrue(m.clickMenuButton(p,27)&&c.presenting,"Explicit desktop presentation enabled");
 h.assertTrue(m.clickMenuButton(p,29)&&c.presentationApp==DesktopPresentation.MUSIC,"Music app selected for public presentation");
 h.assertTrue(!DesktopPresentation.safe("a\nb").contains("\n"),"Control characters removed from public labels");h.assertTrue(c.setHome("https://example.com/"),"Valid homepage");h.assertTrue(!c.setHome("file:///private.txt"),"Reject local homepage scheme");var copy=new ComputerEntity(b,c.getBlockState());copy.loadWithComponents(c.saveWithoutMetadata(l.registryAccess()),l.registryAccess());h.assertTrue(copy.powered&&copy.presenting&&copy.presentationApp==DesktopPresentation.MUSIC&&copy.theme==1&&copy.home.equals(c.home)&&copy.deviceId().equals(c.deviceId()),"Settings and endpoint identity persist");m.clickMenuButton(p,0);m.clickMenuButton(p,10);h.assertTrue(!c.powered&&!c.presenting&&source.playing,"Off computer ends its presentation but cannot stop independent source");p.setPos(b.getX()+30,b.getY(),b.getZ());h.assertTrue(!m.clickMenuButton(p,0),"Remote menu controls rejected");h.succeed();}
 @GameTest(template="test_empty") public static void creativeTabAndComputerRecipe(GameTestHelper h){h.assertTrue(CustomMusic.TAB.get().row()==net.minecraft.world.item.CreativeModeTab.Row.TOP,"Dedicated tab is on top row");h.assertTrue(CustomMusic.TAB.get().getIconItem().is(CustomMusic.COMPUTER_ITEM.get()),"Computer tab icon");var m=h.getLevel().getRecipeManager();h.assertTrue(m.byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,"multimedia_computer")).orElseThrow().value() instanceof EngineeringRecipe,"Computer is made at engineering table");h.assertTrue(m.getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING).stream().noneMatch(r->r.value().getResultItem(h.getLevel().registryAccess()).is(CustomMusic.COMPUTER_ITEM.get())),"No workbench recipe");h.succeed();}
}
