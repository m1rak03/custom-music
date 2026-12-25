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
 @GameTest(template="test_empty") public static void creativeTabAndComputerRecipe(GameTestHelper h){h.assertTrue(CustomMusic.TAB.get().row()==net.minecraft.world.item.CreativeModeTab.Row.TOP,"Dedicated tab is on top row");net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(h.getLevel().enabledFeatures(),true,h.getLevel().registryAccess());
 h.assertTrue(CustomMusic.TAB.get().getIconItem().is(CustomMusic.COMPUTER_ITEM.get()),"Original standalone computer tab icon");
 var shown=CustomMusic.TAB.get().getDisplayItems();
 var retiredNames=java.util.Set.of("computer_tower","computer_monitor","portable_laptop","wireless_transmitter","wireless_receiver","dj_controller","cinema_light","schedule_controller");
 var retired=retiredNames.stream().map(n->net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,n))).collect(java.util.stream.Collectors.toSet());
 h.assertTrue(shown.size()==CustomMusic.ITEMS.getEntries().size()-8&&shown.stream().noneMatch(i->retired.contains(i.getItem())),"Exactly eight retired items hidden");
 h.assertTrue(shown.stream().anyMatch(i->i.is(CustomMusic.COMPUTER_ITEM.get()))&&shown.stream().anyMatch(i->i.is(CustomMusic.RECEIVER.get())),"Standalone computer and ordinary receiver available");
 var level=h.getLevel();var m=level.getRecipeManager();
 for(String key:java.util.List.of("multimedia_computer","component_computer")){
  var old=m.byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,key)).orElseThrow().value();
  h.assertTrue(old instanceof EngineeringRecipe r&&r.result().is(CustomMusic.COMPUTER_ITEM.get()),"Original standalone recipe preserved: "+key);
 }
 for(String key:retiredNames){
  var old=m.byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,key)).orElseThrow().value();
  h.assertTrue(old instanceof EngineeringRecipe r&&retired.contains(r.result().getItem()),"Retired recipe data preserved: "+key);
 }
 var pos=h.absolutePos(new BlockPos(1,1,1));level.setBlockAndUpdate(pos,CustomMusic.ENGINEERING.get().defaultBlockState());
 var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"legacyPCRecipe"));p.setPos(pos.getCenter());var table=new EngineeringMenu(11,p.getInventory(),pos);p.containerMenu=table;
 h.assertTrue(table.recipes.stream().noneMatch(r->retired.contains(r.value().result().getItem())),"No historical retired recipe visible or addressable");
 for(var target:java.util.List.of(CustomMusic.COMPUTER_ITEM.get(),CustomMusic.RECEIVER.get())){
  int i=0;while(i<table.recipes.size()&&!table.recipes.get(i).value().result().is(target))i++;
  h.assertTrue(i<table.recipes.size()&&table.clickMenuButton(p,i+1),"Modern equipment can be selected");
  var recipe=table.selected();for(int slot=0;slot<recipe.materials().size();slot++){var part=recipe.materials().get(slot);var sample=part.ingredient().getItems()[0].copy();sample.setCount(part.count());table.parts.setItem(slot,sample);}
  h.assertTrue(table.ready()&&table.clickMenuButton(p,0)&&p.getInventory().countItem(target)==1,"Modern equipment can be crafted through real menu");
 }
 h.assertTrue(table.recipes.stream().filter(r->r.value().result().is(CustomMusic.COMPUTER_ITEM.get())).count()==2,"Both approved standalone recipes appear");
 h.assertTrue(!table.clickMenuButton(p,table.recipes.size()+1)&&retired.stream().allMatch(item->p.getInventory().countItem(item)==0),"Invalid/out-of-range packets do not manufacture retired outputs");h.assertTrue(m.getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING).stream().noneMatch(r->retired.contains(r.value().getResultItem(h.getLevel().registryAccess()).getItem())),"No workbench bypass for retired outputs");h.succeed();}
}
