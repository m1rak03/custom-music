package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;
/** Headless scene timer and waiting-screen tests; no media references, files, network sources or player. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class CinemaScheduleGameTests{
 private record Rig(CinemaControllerEntity c,DisplayEntity d,ComputerEntity pc,FakePlayer p,CinemaControllerMenu m,BlockPos pos){}
 private static Rig rig(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,2));
  l.setBlockAndUpdate(at,CustomMusic.CINEMA.get().defaultBlockState());l.setBlockAndUpdate(at.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());l.setBlockAndUpdate(at.east(3),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(4),CustomMusic.COMPUTER.get().defaultBlockState());
  var c=(CinemaControllerEntity)l.getBlockEntity(at);var d=(DisplayEntity)l.getBlockEntity(at.east(2));var pc=(ComputerEntity)l.getBlockEntity(at.east(4));pc.powered=true;
  var p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"show-planner"));p.setPos(at.getCenter());c.owner=p.getUUID();
  var m=new CinemaControllerMenu(2,p.getInventory(),at);p.containerMenu=m;MediaNetworks.changed(l,at);MediaNetworks.flush(l);c.bindNext(p);return new Rig(c,d,pc,p,m,at);
 }
 @GameTest(template="test_empty",batch="cinema_schedule") public static void oneShotWorldScheduleSurvivesReloadWithoutPlayback(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();var ctx=l.registryAccess();var old=r.d.sharedVideo.revision();
  h.assertTrue(r.m.clickMenuButton(r.p,40),"Explicitly arm next in-game 06:00");
  var saved=r.c.saveWithoutMetadata(ctx);var cue=saved.getCompound("CinemaProgram");
  h.assertTrue(cue.getLong("Due")>l.getDayTime()&&Math.floorMod(cue.getLong("Due"),24000)==0,"Next occurrence in world time");
  h.assertTrue(r.d.getUpdateTag(ctx).getInt("CinemaNotice")==1&&!r.d.saveWithoutMetadata(ctx).contains("CinemaNotice"),"Transient countdown publicly shown without persisting a lease in display");
  h.assertTrue(!r.c.getUpdateTag(ctx).contains("CinemaProgram")&&r.c.getUpdateTag(ctx).getInt("CinemaPhase")==1,"No owner/route receipt in tracking updates");
  var portable=saved.copy();r.c.removeComponentsFromTag(portable);h.assertTrue(!portable.contains("CinemaProgram"),"Cannot clone scheduled program to another placement");
  h.assertTrue(!r.m.clickMenuButton(r.p,44)&&!r.m.clickMenuButton(r.p,1),"No early consent or playback");
  cue.putLong("Due",Math.max(0,l.getDayTime()-1));r.c.loadWithComponents(saved,ctx);
  CinemaControllerEntity.tick(l,r.pos,r.c.getBlockState(),r.c);CinemaControllerEntity.tick(l,r.pos,r.c.getBlockState(),r.c);
  h.assertTrue(r.c.getUpdateTag(ctx).getInt("CinemaPhase")==2&&r.d.sharedVideo.revision()==old&&!r.c.running,"Due cues once, never plays");
  var restored=r.c.saveWithoutMetadata(ctx);r.c.loadWithComponents(restored,ctx);CinemaControllerEntity.tick(l,r.pos,r.c.getBlockState(),r.c);
  h.assertTrue(r.c.getUpdateTag(ctx).getInt("CinemaPhase")==2,"READY survives second reload without replay");
  h.assertTrue(r.m.clickMenuButton(r.p,46)&&r.d.getUpdateTag(ctx).getInt("CinemaNotice")==2,"Physical waiting card reflects ready after authorised refresh");
  h.assertTrue(r.m.clickMenuButton(r.p,44)&&!r.c.saveWithoutMetadata(ctx).contains("CinemaProgram")&&r.d.getUpdateTag(ctx).getInt("CinemaNotice")==0&&r.d.sharedVideo.revision()==old,"Owner acknowledges cue: clear waiting, do not play");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="cinema_cancel") public static void cancelAndStalePlacementAreSilent(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();var ctx=l.registryAccess();var old=r.d.sharedVideo.revision();
  var other=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"visitor"));other.setPos(r.pos.getCenter());var otherMenu=new CinemaControllerMenu(5,other.getInventory(),r.pos);other.containerMenu=otherMenu;
  h.assertTrue(!otherMenu.clickMenuButton(other,41),"Only owner can schedule on owned controller");
  h.assertTrue(r.m.clickMenuButton(r.p,41)&&!otherMenu.clickMenuButton(other,45),"Stranger cannot cancel owner's schedule");
  h.assertTrue(r.m.clickMenuButton(r.p,2)&&r.d.getUpdateTag(ctx).getInt("CinemaNotice")==0&&r.d.sharedVideo.revision()==old,"Stop cancels timer without sending STOP to media");
  h.assertTrue(r.m.clickMenuButton(r.p,42),"Can arm again after stop");
  l.setBlockAndUpdate(r.pos.east(2),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());l.setBlockAndUpdate(r.pos.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());
  var replacement=(DisplayEntity)l.getBlockEntity(r.pos.east(2));h.assertTrue(!r.m.clickMenuButton(r.p,46)&&replacement.getUpdateTag(ctx).getInt("CinemaNotice")==0,"Never post to replacement display");
  h.assertTrue(r.m.clickMenuButton(r.p,45)&&!r.c.saveWithoutMetadata(ctx).contains("CinemaProgram"),"Can cancel stale program without reaching lost target");h.succeed();
 }
 @GameTest(template="test_empty",batch="cinema_waiting_lease",timeoutTicks=170) public static void sharedDisplayRejectsConflictingCardAndClearsWhenOperatorLeaves(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();var ctx=l.registryAccess();var otherPos=r.pos.east().north(2);
  l.setBlockAndUpdate(otherPos,CustomMusic.CINEMA.get().defaultBlockState());l.setBlockAndUpdate(r.pos.east().north(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  MediaNetworks.changed(l,otherPos);MediaNetworks.flush(l);var other=(CinemaControllerEntity)l.getBlockEntity(otherPos);other.owner=r.p.getUUID();other.bindNext(r.p);
  h.assertTrue(r.m.clickMenuButton(r.p,43),"First owner gets waiting card");var orig=r.d.getUpdateTag(ctx).getLong("CinemaNoticeDue");
  var menu=new CinemaControllerMenu(8,r.p.getInventory(),otherPos);r.p.containerMenu=menu;
  h.assertTrue(!menu.clickMenuButton(r.p,40)&&r.d.getUpdateTag(ctx).getLong("CinemaNoticeDue")==orig&&!other.saveWithoutMetadata(ctx).contains("CinemaProgram"),"Second controller cannot steal first display notice");
  r.p.containerMenu=r.m;h.assertTrue(r.m.clickMenuButton(r.p,45),"Release first controller");
  r.p.containerMenu=menu;h.assertTrue(menu.clickMenuButton(r.p,40)&&r.d.getUpdateTag(ctx).getInt("CinemaNotice")==1,"Second controller can now schedule");
  h.runAfterDelay(125,()->{h.assertTrue(r.d.getUpdateTag(ctx).getInt("CinemaNotice")==0&&other.saveWithoutMetadata(ctx).contains("CinemaProgram")&&!other.running,"Vanished operator clears public card but retains silent controller schedule");h.succeed();});
 }
}
