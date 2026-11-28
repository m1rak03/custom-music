package ru.custommusic.testing;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import java.util.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class DisplayGameTests {
 @GameTest(template="test_empty") public static void wireBreakRepairAndCachedGraph(GameTestHelper h){var l=h.getLevel();var p=h.absolutePos(new BlockPos(0,1,0));l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());var c=(ComputerEntity)l.getBlockEntity(p);var d=(DisplayEntity)l.getBlockEntity(p.east(2));c.owner=d.owner=UUID.randomUUID();MediaNetworks.flush(l);h.assertTrue(c.id.equals(d.computerId)&&p.equals(d.computer),"Wired computer route");long traversals=MediaNetworks.traversals(l);for(int i=0;i<100;i++)MediaNetworks.flush(l);h.assertTrue(traversals==MediaNetworks.traversals(l),"No per-tick graph traversal");l.removeBlock(p.east(),false);MediaNetworks.flush(l);h.assertTrue(d.computerId==null,"Cable break removes route");l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());MediaNetworks.flush(l);h.assertTrue(c.id.equals(d.computerId),"Repair restores route");h.succeed();}
 @GameTest(template="test_empty") public static void settingsAndOwnershipPersist(GameTestHelper h){var l=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,1));l.setBlockAndUpdate(p,CustomMusic.DISPLAYS.get(DisplayType.MONITOR).get().defaultBlockState());var d=(DisplayEntity)l.getBlockEntity(p);d.owner=UUID.randomUUID();d.enabled=false;d.brightness=30;d.aspect=4;d.computer=p.east(3);d.computerId=UUID.randomUUID();var copy=new DisplayEntity(p,d.getBlockState());copy.loadWithComponents(d.saveWithoutMetadata(l.registryAccess()),l.registryAccess());h.assertTrue(!copy.enabled&&copy.brightness==30&&copy.aspect==4&&copy.computerId.equals(d.computerId)&&copy.owner.equals(d.owner),"Display settings and binding persist");h.succeed();}
 @GameTest(template="test_empty") public static void presentationSurvivesGuiAndClearsOnDisconnect(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(0,1,0));
  l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.MONITOR).get().defaultBlockState());
  var c=(ComputerEntity)l.getBlockEntity(p);var d=(DisplayEntity)l.getBlockEntity(p.east(2));
  MediaNetworks.flush(l);h.assertTrue(c.id.equals(d.computerId),"Monitor routed to computer");
  c.command(0);c.command(27);h.assertTrue(c.presenting&&d.presentedApp==DesktopPresentation.BROWSER,"Server starts public presentation");
  c.command(29);h.assertTrue(c.presentationApp==DesktopPresentation.MUSIC&&d.presentedApp==DesktopPresentation.MUSIC,"Front app synchronized");
  String geometry="1,10,20,700,600,0;0,70,100,600,400,1";
  h.assertTrue(c.setDesktopLayout(geometry)&&geometry.equals(d.presentedLayout),"Window arrangement propagates across connected displays");
  h.assertTrue(!c.setDesktopLayout("0,0,0,500,500,0;0,10,10,400,400,0")&&geometry.equals(d.presentedLayout),"Reject malformed/duplicate browser IDs");
  var clone=new ComputerEntity(p,c.getBlockState());clone.loadWithComponents(c.saveWithoutMetadata(l.registryAccess()),l.registryAccess());
  h.assertTrue(clone.presenting&&clone.presentationApp==DesktopPresentation.MUSIC&&geometry.equals(clone.desktopLayout),"Computer presentation layout persists to NBT");
  var screenCopy=new DisplayEntity(d.getBlockPos(),d.getBlockState());screenCopy.loadWithComponents(d.saveWithoutMetadata(l.registryAccess()),l.registryAccess());
  h.assertTrue(screenCopy.presentedApp==DesktopPresentation.MUSIC&&geometry.equals(screenCopy.presentedLayout),"Display presentation layout persists to NBT");
  c.command(0);h.assertTrue(!c.presenting&&d.presentedApp==-1&&d.presentedLayout.isEmpty(),"Power off clears public presentation geometry");
  c.command(0);c.command(27);l.removeBlock(p.east(),false);MediaNetworks.flush(l);
  h.assertTrue(d.computerId==null&&d.presentedApp==-1&&d.presentedLayout.isEmpty(),"Disconnect removes stale screen image and geometry");
  h.succeed();
 }
 @GameTest(template="test_empty") public static void differentOwnerAndEngineeringOnly(GameTestHelper h){var l=h.getLevel();var p=h.absolutePos(new BlockPos(0,1,0));l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.LARGE).get().defaultBlockState());var c=(ComputerEntity)l.getBlockEntity(p);var d=(DisplayEntity)l.getBlockEntity(p.east(2));c.owner=UUID.randomUUID();d.owner=UUID.randomUUID();MediaNetworks.flush(l);h.assertTrue(c.id.equals(d.computerId)&&d.route.equals("connected"),"Collaborative displays bind across device owners");for(String id:new String[]{"small_tv","medium_tv","large_tv","large_monitor","media_cable"})h.assertTrue(l.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,id)).orElseThrow().value() instanceof EngineeringRecipe,"Engineering-only recipe "+id);h.succeed();}
}
