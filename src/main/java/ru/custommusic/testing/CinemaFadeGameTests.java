package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class CinemaFadeGameTests {
 private record Rig(BlockPos p,CinemaControllerEntity c,FakePlayer actor,CinemaControllerMenu menu){}
 private static Rig start(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,2));
  l.setBlockAndUpdate(p,CustomMusic.CINEMA.get().defaultBlockState());l.setBlockAndUpdate(p.north(),CustomMusic.CINEMA_LIGHT.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(p.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(3),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(p.east(4),CustomMusic.COMPUTER.get().defaultBlockState());
  var c=(CinemaControllerEntity)l.getBlockEntity(p);var d=(DisplayEntity)l.getBlockEntity(p.east(2));var pc=(ComputerEntity)l.getBlockEntity(p.east(4));
  var actor=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"light-tester"));actor.setPos(p.getCenter());pc.powered=true;
  // Local opaque test metadata only. There is no file, URL, media data or decoder in this test.
  d.sharedVideo.source("storage:"+UUID.randomUUID(),SharedPlayback.now());d.sharedActive=true;
  MediaNetworks.changed(l,p);MediaNetworks.flush(l);var m=new CinemaControllerMenu(4,actor.getInventory(),p);actor.containerMenu=m;
  h.assertTrue(m.clickMenuButton(actor,0)&&m.clickMenuButton(actor,38),"Opt in through controller");
  h.assertTrue(c.saveWithoutMetadata(l.registryAccess()).getBoolean("GradualLight"),"Opt-in persisted");
  h.assertTrue(m.clickMenuButton(actor,1)&&c.running&&l.getBlockState(p).getValue(CinemaControllerBlock.POWER)==15,"No immediate snap at start");
  return new Rig(p,c,actor,m);
 }
 @GameTest(template="test_empty",batch="fade_disconnect",timeoutTicks=140) public static void controllerSignalStepsAndRestoresAfterDisconnect(GameTestHelper h){
  var r=start(h);var l=h.getLevel();
  h.runAfterDelay(15,()->{int v=l.getBlockState(r.p).getValue(CinemaControllerBlock.POWER);h.assertTrue(v<15&&v>3&&l.getBestNeighborSignal(r.p.north())==v&&l.getBlockState(r.p.north()).getLightEmission()==0,"Actual intermediate controller redstone signal; retired lamp stays inert");l.setBlockAndUpdate(r.p.east(),Blocks.AIR.defaultBlockState());});
  h.runAfterDelay(70,()->{h.assertTrue(!r.c.running&&l.getBlockState(r.p).getValue(CinemaControllerBlock.POWER)==15&&l.getBestNeighborSignal(r.p.north())==15&&l.getBlockState(r.p.north()).getLightEmission()==0,"Lost cable restores pre-show output");h.succeed();});
 }
 @GameTest(template="test_empty",batch="fade_stop",timeoutTicks=120) public static void manualStopRestoresObservedOutput(GameTestHelper h){
  var r=start(h);var l=h.getLevel();
  h.runAfterDelay(15,()->{int v=l.getBlockState(r.p).getValue(CinemaControllerBlock.POWER);h.assertTrue(v<15&&v>3,"Started at intermediate level");
   var nbt=r.c.saveWithoutMetadata(l.registryAccess());var copy=new CinemaControllerEntity(r.p,l.getBlockState(r.p));copy.loadWithComponents(nbt,l.registryAccess());
   h.assertTrue(copy.gradualLight&&copy.lightBusy()&&copy.saveWithoutMetadata(l.registryAccess()).getCompound("CinemaFade").equals(nbt.getCompound("CinemaFade")),"Transition ownership survives serialization");
   h.assertTrue(!r.c.getUpdateTag(l.registryAccess()).contains("CinemaFade"),"No ownership in tracking state");r.c.removeComponentsFromTag(nbt);h.assertTrue(!nbt.contains("CinemaFade")&&!nbt.contains("Running"),"No stale show ownership in portable data");
   h.assertTrue(r.menu.clickMenuButton(r.actor,2)&&!r.c.running&&l.getBlockState(r.p).getValue(CinemaControllerBlock.POWER)==v,"Stop starts return without jumping");});
  h.runAfterDelay(70,()->{h.assertTrue(!r.c.lightBusy()&&l.getBlockState(r.p).getValue(CinemaControllerBlock.POWER)==15&&l.getBestNeighborSignal(r.p.north())==15&&l.getBlockState(r.p.north()).getLightEmission()==0,"Real controller redstone returned after manual stop; retired lamp stays inert");h.succeed();});
 }
 @GameTest(template="test_empty",batch="fade_manual",timeoutTicks=120) public static void manualSignalChangeDuringShowIsPreservedWhenStopped(GameTestHelper h){
  var r=start(h);var l=h.getLevel();
  h.runAfterDelay(15,()->{int v=l.getBlockState(r.p).getValue(CinemaControllerBlock.POWER);h.assertTrue(v<15&&v>3,"Dimming started");l.setBlock(r.p,l.getBlockState(r.p).setValue(CinemaControllerBlock.POWER,7),3);h.assertTrue(r.menu.clickMenuButton(r.actor,2)&&!r.c.running,"Stop authorized");});
  h.runAfterDelay(65,()->{h.assertTrue(l.getBlockState(r.p).getValue(CinemaControllerBlock.POWER)==7&&l.getBestNeighborSignal(r.p.north())==7&&l.getBlockState(r.p.north()).getLightEmission()==0,"External change retained after stop, including future ticks");h.succeed();});
 }
}
