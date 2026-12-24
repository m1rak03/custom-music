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
public final class CinemaPresetGameTests {
 private record Rig(CinemaControllerEntity c, DisplayEntity d, ComputerEntity pc, FakePlayer actor, CinemaControllerMenu menu, BlockPos pos) {}
 private static Rig rig(GameTestHelper h){
  var l=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,2));
  l.setBlockAndUpdate(pos,CustomMusic.CINEMA.get().defaultBlockState());
  l.setBlockAndUpdate(pos.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(pos.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());
  l.setBlockAndUpdate(pos.east(3),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(pos.east(4),CustomMusic.COMPUTER.get().defaultBlockState());
  var c=(CinemaControllerEntity)l.getBlockEntity(pos);var d=(DisplayEntity)l.getBlockEntity(pos.east(2));var pc=(ComputerEntity)l.getBlockEntity(pos.east(4));
  var actor=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"scene-tester"));actor.setPos(pos.getCenter());pc.powered=true;
  var menu=new CinemaControllerMenu(5,actor.getInventory(),pos);actor.containerMenu=menu;
  MediaNetworks.changed(l,pos);MediaNetworks.flush(l);c.bindNext(actor);
  h.assertTrue(c.targetId.equals(d.id)&&pc.id.equals(d.computerId),"Bound existing projector and source PC");
  return new Rig(c,d,pc,actor,menu,pos);
 }
 @GameTest(template="test_empty",batch="scene_slots") public static void sceneCapturePreviewApplyDeleteAndPrivacy(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();r.d.brightness=65;r.d.aspect=2;r.c.idleLight=14;r.c.showLight=4;
  h.assertTrue(r.menu.clickMenuButton(r.actor,30)&&r.menu.clickMenuButton(r.actor,35),"Scene 1 can be captured from the existing setup");
  var saved=r.c.saveWithoutMetadata(l.registryAccess());h.assertTrue(saved.contains("CinemaScenes"),"Presets survive world save");
  h.assertTrue(!r.c.getUpdateTag(l.registryAccess()).contains("CinemaScenes"),"Scene bank not sent to tracking players");
  var portable=saved.copy();r.c.removeComponentsFromTag(portable);h.assertTrue(!portable.contains("CinemaScenes"),"Scene references not copied in portable BE data");
  var session=r.d.sharedVideo.session();long rev=r.d.sharedVideo.revision();r.d.brightness=20;r.d.aspect=0;r.c.idleLight=10;r.c.showLight=1;
  h.assertTrue(r.menu.clickMenuButton(r.actor,30)&&r.d.brightness==20&&r.c.showLight==1,"Preview does not apply");
  h.assertTrue(r.menu.clickMenuButton(r.actor,36)&&r.d.brightness==65&&r.d.aspect==2&&r.c.idleLight==14&&r.c.showLight==4,"Explicit apply restores scene");
  h.assertTrue(!r.c.running&&session.equals(r.d.sharedVideo.session())&&rev==r.d.sharedVideo.revision(),"No play, seek, source or queue mutation");
  var copy=new CinemaControllerEntity(r.pos,r.c.getBlockState());copy.loadWithComponents(saved,l.registryAccess());h.assertTrue(copy.saveWithoutMetadata(l.registryAccess()).getCompound("CinemaScenes").equals(saved.getCompound("CinemaScenes")),"Scene bank NBT round trip");
  r.d.brightness=78;h.assertTrue(r.menu.clickMenuButton(r.actor,30)&&r.menu.clickMenuButton(r.actor,35),"Explicit overwrite");r.d.brightness=5;
  h.assertTrue(r.menu.clickMenuButton(r.actor,30)&&r.menu.clickMenuButton(r.actor,36)&&r.d.brightness==78,"Updated scene result");
  h.assertTrue(r.menu.clickMenuButton(r.actor,30)&&r.menu.clickMenuButton(r.actor,37),"Delete after preview");
  h.assertTrue(r.menu.clickMenuButton(r.actor,30)&&!r.menu.clickMenuButton(r.actor,36),"Empty slot cannot apply");h.succeed();
 }
 @GameTest(template="test_empty",batch="scene_guard") public static void sceneRejectsStaleDevicesAndLostWires(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();h.assertTrue(r.menu.clickMenuButton(r.actor,30)&&r.menu.clickMenuButton(r.actor,35),"Capture");
  r.d.brightness=31;r.c.showLight=7;h.assertTrue(r.menu.clickMenuButton(r.actor,30),"Preview");
  l.setBlockAndUpdate(r.pos.east(),Blocks.AIR.defaultBlockState());
  h.assertTrue(!r.menu.clickMenuButton(r.actor,36)&&r.d.brightness==31&&r.c.showLight==7,"Disconnected, fail before doing anything");
  l.setBlockAndUpdate(r.pos.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());MediaNetworks.flush(l);
  h.assertTrue(r.menu.clickMenuButton(r.actor,30),"Preview connected");var old=r.pc.id;r.pc.id=UUID.randomUUID();
  h.assertTrue(!r.menu.clickMenuButton(r.actor,36)&&r.d.brightness==31,"Reject replacement source");
  r.pc.id=old;h.assertTrue(r.menu.clickMenuButton(r.actor,30),"Preview again");r.d.id=UUID.randomUUID();
  h.assertTrue(!r.menu.clickMenuButton(r.actor,36)&&r.c.showLight==7,"Reject replacement display");
  r.actor.setPos(r.pos.getCenter().add(13,0,0));h.assertTrue(!r.menu.clickMenuButton(r.actor,37),"No distant slot edits");h.succeed();
 }

 @GameTest(template="test_empty",batch="scene_concurrent") public static void twoEditorsSourceRestoreAndInvalidSchema(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();var second=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"scene-helper"));
  second.setPos(r.pos.getCenter());var sm=new CinemaControllerMenu(7,second.getInventory(),r.pos);second.containerMenu=sm;
  h.assertTrue(sm.clickMenuButton(second,30)&&r.menu.clickMenuButton(r.actor,30),"Independent private previews");
  h.assertTrue(r.menu.clickMenuButton(r.actor,35)&&!sm.clickMenuButton(second,35),"Stale second editor cannot overwrite the new slot");
  var sourceB=r.pos.east(3).south();
  l.setBlockAndUpdate(sourceB,CustomMusic.COMPUTER.get().defaultBlockState());
  var other=(ComputerEntity)l.getBlockEntity(sourceB);other.powered=true;
  r.d.preferredComputer=other.id;MediaNetworks.changed(l,r.d.getBlockPos());MediaNetworks.flush(l);
  h.assertTrue(other.id.equals(r.d.computerId),"Initially routed to the second source");
  h.assertTrue(r.menu.clickMenuButton(r.actor,30)&&r.menu.clickMenuButton(r.actor,36),"Explicit staging can restore an allowed source");
  MediaNetworks.flush(l);h.assertTrue(r.pc.id.equals(r.d.computerId)&&r.d.sharedVideo.mode()==SharedPlayback.STOPPED&&!r.c.running,"Original computer restored without playback");
  var data=r.c.saveWithoutMetadata(l.registryAccess());var future=data.getCompound("CinemaScenes");future.putInt("Schema",999);
  var copy=new CinemaControllerEntity(r.pos,r.c.getBlockState());copy.loadWithComponents(data,l.registryAccess());
  h.assertTrue(copy.saveWithoutMetadata(l.registryAccess()).getCompound("CinemaScenes").equals(future),"Unsupported scene bank is retained unchanged");
  r.c.loadWithComponents(data,l.registryAccess());h.assertTrue(!r.menu.clickMenuButton(r.actor,30)&&!r.menu.clickMenuButton(r.actor,35),"Unrecognized scene bank read only");
  h.succeed();
 }
}
