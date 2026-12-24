package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.MediaNetworkMapNetwork.Kind;
import ru.custommusic.MediaNetworkMapNetwork.Snapshot;
import ru.custommusic.MediaNetworkMapNetwork.Status;
import ru.custommusic.network.MediaNetworks;

/** Synthetic cached route metadata, not actual media: tests privacy of a bounded visible projection. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class MediaNetworkMapPrivacyGameTests {
 private static Status status(Snapshot snapshot,Kind kind){
  return snapshot.nodes().stream().filter(node->node.kind()==kind).findFirst().orElseThrow().status();
 }
 @GameTest(template="test_empty",batch="media_map_route_privacy")
 public static void absentAndOmittedCachedDestinationsAreIndistinguishable(GameTestHelper h){
  var level=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));
  level.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  level.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  level.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  level.setBlockAndUpdate(p.east().north(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  level.setBlockAndUpdate(p.east().south(),CustomMusic.CINEMA.get().defaultBlockState());
  var computer=(ComputerEntity)level.getBlockEntity(p);
  var display=(DisplayEntity)level.getBlockEntity(p.east(2));
  var speaker=(SpeakerEntity)level.getBlockEntity(p.east().north());
  var cinema=(CinemaControllerEntity)level.getBlockEntity(p.east().south());
  var actor=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"mapPrivacy"));
  actor.setPos(p.getCenter());computer.powered=true;MediaNetworks.flush(level);
  actor.containerMenu=new ComputerMenu(58,actor.getInventory(),p);
  var request=new MediaNetworkMapNetwork.Request(p,computer.id,58,981234L);
  // Same visible graph, varying only cached route metadata of its permitted endpoints.
  display.route="no_source";display.computer=null;display.computerId=null;
  speaker.mediaState="no_source";speaker.mediaComputer=null;speaker.mediaComputerId=null;
  cinema.target=null;cinema.targetId=null;
  var absent=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(absent!=null&&!absent.truncated()&&absent.nodes().size()==5,"Control visible graph is complete");
  h.assertTrue(status(absent,Kind.DISPLAY)==Status.PENDING&&status(absent,Kind.SPEAKER)==Status.PENDING&&status(absent,Kind.CINEMA)==Status.PENDING,
   "Unconfirmed routes report only visible candidate facts");
  var omittedPos=p.east(MediaNetworkMapNetwork.MAX_RADIUS+1);var omittedId=UUID.randomUUID();
  display.route="connected";display.computer=omittedPos;display.computerId=omittedId;
  speaker.mediaState="connected";speaker.mediaComputer=omittedPos;speaker.mediaComputerId=omittedId;
  cinema.target=omittedPos;cinema.targetId=omittedId;
  h.assertTrue(absent.equals(MediaNetworkMapNetwork.snapshot(actor,request)),"Omitted source and absent source produce identical responses");
  for(String oldStatus:new String[]{"permission","select_source","too_large","pending"}){
   display.route=oldStatus;speaker.mediaState=oldStatus;
   h.assertTrue(absent.equals(MediaNetworkMapNetwork.snapshot(actor,request)),"Unprovable cached status cannot leak omitted topology: "+oldStatus);
  }
  display.route="connected";display.computer=p;display.computerId=computer.id;
  speaker.mediaState="connected";speaker.mediaComputer=p;speaker.mediaComputerId=computer.id;
  cinema.target=display.getBlockPos();cinema.targetId=display.id;
  var resolved=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(status(resolved,Kind.DISPLAY)==Status.CONNECTED&&status(resolved,Kind.SPEAKER)==Status.CONNECTED&&status(resolved,Kind.CINEMA)==Status.CONNECTED,
   "Confirmed visible routes retain useful positive diagnostics");
  level.removeBlock(display.getBlockPos(),false);MediaNetworks.flush(level);
  cinema.target=null;cinema.targetId=null;
  var noVisibleScreen=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(status(noVisibleScreen,Kind.CINEMA)==Status.NO_SOURCE,"No visible display supports a projection-local NO_SOURCE diagnosis");
  cinema.target=omittedPos;cinema.targetId=omittedId;
  h.assertTrue(noVisibleScreen.equals(MediaNetworkMapNetwork.snapshot(actor,request)),"NO_SOURCE also cannot disclose an omitted cinema target");
  cinema.target=null;cinema.targetId=null;
  h.succeed();
 }
}
