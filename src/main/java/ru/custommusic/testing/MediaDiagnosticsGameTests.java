package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.MediaNetworkDiagnostics.Action;
import ru.custommusic.MediaNetworkDiagnostics.Goal;
import ru.custommusic.MediaNetworkDiagnostics.Issue;
import ru.custommusic.MediaNetworkDiagnostics.Report;
import ru.custommusic.MediaNetworkMapNetwork.Kind;
import ru.custommusic.MediaNetworkMapNetwork.Status;
import ru.custommusic.network.AudioNetworks;
import ru.custommusic.network.MediaNetworks;

import java.util.*;

/** End-to-end dedicated-server fixture for the existing map -> native codec -> pure wizard seam.
 * No client engine, CEF, media, sound, or network socket is initialized. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class MediaDiagnosticsGameTests {
 private static FakePlayer player(ServerLevel level,BlockPos p,String name){
  var actor=new FakePlayer(level,new GameProfile(UUID.randomUUID(),name));actor.setPos(p.getCenter());return actor;
 }
 private static MediaNetworkMapNetwork.Request request(ComputerEntity computer,int menu,long nonce){
  return new MediaNetworkMapNetwork.Request(computer.getBlockPos(),computer.id,menu,nonce);
 }
 private static MediaNetworkMapNetwork.Snapshot read(GameTestHelper h,FakePlayer actor,MediaNetworkMapNetwork.Request request){
  var source=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(source!=null,"Authorized open computer must yield its actual bounded snapshot");
  var buffer=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
  try{
   MediaNetworkMapNetwork.Snapshot.CODEC.encode(buffer,source);
   var decoded=MediaNetworkMapNetwork.Snapshot.CODEC.decode(buffer);
   h.assertTrue(decoded.equals(source)&&buffer.readableBytes()==0,"Actual snapshot codec preserves every permitted relative node, status and edge");
   return decoded;
  }finally{buffer.release();}
 }
 private static Report analyze(GameTestHelper h,Goal goal,MediaNetworkMapNetwork.Snapshot snapshot){
  var input=MediaDiagnosticsSnapshotAdapter.fromSnapshot(snapshot);
  var report=MediaNetworkDiagnostics.analyze(goal,input);
  h.assertTrue(report.visibleNodes()==snapshot.nodes().size()&&report.visibleEdges()==snapshot.edges().size()
       &&report.truncated()==snapshot.truncated(),"Wizard counts only this visible snapshot, not world totals");
  for(var finding:report.findings())h.assertTrue(finding.nodeIndex()>=-1&&finding.nodeIndex()<snapshot.nodes().size(),
       "Finding refers only to the same snapshot's visible node or a projection-wide diagnostic");
  return report;
 }
 private static boolean issue(Report report,Issue issue){return report.findings().stream().anyMatch(f->f.issue()==issue);}
 private static Status status(MediaNetworkMapNetwork.Snapshot snapshot,Kind kind){
  return snapshot.nodes().stream().filter(n->n.kind()==kind).findFirst().orElseThrow().status();
 }
 private record WorldState(Map<BlockPos,List<CompoundTag>> tags,Map<BlockPos,BlockState> blocks,long mediaTraversals,long audioTraversals){}
 private static WorldState world(ServerLevel level,List<BlockPos> positions){
  Map<BlockPos,List<CompoundTag>> tags=new HashMap<>();Map<BlockPos,BlockState> blocks=new HashMap<>();
  for(var pos:positions){
   blocks.put(pos,level.getBlockState(pos));var entity=level.getBlockEntity(pos);
   if(entity!=null)tags.put(pos,List.of(entity.saveWithoutMetadata(level.registryAccess()).copy(),entity.getUpdateTag(level.registryAccess()).copy()));
  }
  return new WorldState(tags,blocks,MediaNetworks.traversals(level),AudioNetworks.traversals(level));
 }

 @GameTest(template="test_empty",batch="media_diagnostics")
 public static void realWiredSnapshotChangesAdviceWithoutChangingDevices(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));
  var actor=player(l,p,"diagWired");
  l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  l.setBlockAndUpdate(p.east().north(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  var computer=(ComputerEntity)l.getBlockEntity(p);computer.owner=actor.getUUID();computer.powered=true;
  var display=(DisplayEntity)l.getBlockEntity(p.east(2));display.owner=actor.getUUID();display.brightness=63;
  var speaker=(SpeakerEntity)l.getBlockEntity(p.east().north());speaker.volumePercent=37;
  MediaNetworks.flush(l);AudioNetworks.flush(l);
  h.assertTrue(computer.id.equals(display.computerId)&&"connected".equals(display.route)
       &&computer.id.equals(speaker.mediaComputerId)&&"connected".equals(speaker.mediaState),"Fixture establishes real wired routes, without starting playback");
  var menu=new ComputerMenu(61,actor.getInventory(),p);actor.containerMenu=menu;
  var requested=request(computer,61,987654321L);
  // The actual map/wizard read must not cause normal menu refresh, route traversal or setting changes.
  computer.selectedSource=p.west();
  var positions=List.of(p,p.east(),p.east(2),p.east().north());
  var before=world(l,positions);
  var connected=read(h,actor,requested);
  h.assertTrue(!connected.truncated()&&connected.nodes().size()==4&&connected.edges().size()==3
       &&status(connected,Kind.COMPUTER)==Status.READY&&status(connected,Kind.DISPLAY)==Status.CONNECTED
       &&status(connected,Kind.SPEAKER)==Status.CONNECTED,"Complete visible wired component has no map-reported issue");
  for(var goal:Goal.values()){
   var result=analyze(h,goal,connected);
   h.assertTrue(result.noVisibleIssues()&&result.findings().getFirst().action()==Action.VERIFY_PLAYBACK_SEPARATELY,
        "Healthy visible statuses produce no visible issue for "+goal+", with a separate playback check rather than a claim audio/video played");
   h.assertTrue(result.equals(analyze(h,goal,connected)),"Changing wizard goal and re-running uses existing snapshot deterministically");
  }
  h.assertTrue(before.equals(world(l,positions))&&actor.containerMenu==menu,"Diagnostic reads never alter NBT, blocks, route traversal counters or active menu");

  // External device state edit only, not a wizard control.
  computer.powered=false;before=world(l,positions);
  var stopped=read(h,actor,requested);
  h.assertTrue(status(stopped,Kind.COMPUTER)==Status.OFF&&status(stopped,Kind.DISPLAY)==Status.OFF
       &&status(stopped,Kind.SPEAKER)==Status.OFF,"Actual visible route reports source/endpoint OFF without changing its connections");
  for(var goal:Goal.values()){
   var result=analyze(h,goal,stopped);
   h.assertTrue(!result.noVisibleIssues()&&issue(result,Issue.ANCHOR_OFF),"Powered-off anchor produces actionable visible evidence for "+goal);
   h.assertTrue(result.findings().stream().anyMatch(f->f.issue()==Issue.ANCHOR_OFF&&f.nodeIndex()==0&&f.action()==Action.CHECK_POWER),"Anchor finding targets only the current origin");
   h.assertTrue(analyze(h,goal,connected).noVisibleIssues(),"Older immutable input is not silently rewritten by a newer snapshot");
  }
  h.assertTrue(before.equals(world(l,positions))&&actor.containerMenu==menu,"Wizard does not turn the source on, alter brightness/volume, routes or settings");

  // Independent, completed topology edit: linked image endpoint remains but visible sound endpoint is absent.
  computer.powered=true;l.removeBlock(p.east().north(),false);MediaNetworks.flush(l);before=world(l,positions);
  var noSpeaker=read(h,actor,requested);
  h.assertTrue(noSpeaker.nodes().size()==3&&noSpeaker.edges().size()==2&&status(noSpeaker,Kind.DISPLAY)==Status.CONNECTED,
       "Only the still-linked display appears after removing the speaker");
  var soundAdvice=analyze(h,Goal.SOUND,noSpeaker);
  h.assertTrue(soundAdvice.findings().stream().anyMatch(f->f.issue()==Issue.NO_RELEVANT_VISIBLE_DEVICE&&f.nodeIndex()==-1&&f.action()==Action.CHECK_VISIBLE_LINKS)
       &&analyze(h,Goal.IMAGE,noSpeaker).noVisibleIssues(),"Wizard distinguishes visible sound and image goals without claiming global missing hardware");
  h.assertTrue(before.equals(world(l,positions)),"Goal-specific advice does not connect or alter any remaining endpoint");

  // A real linked cable alone is not evidence that the network reaches a device.
  l.removeBlock(p.east(2),false);MediaNetworks.flush(l);before=world(l,positions);
  var cableOnly=read(h,actor,requested);
  h.assertTrue(cableOnly.nodes().size()==2&&cableOnly.edges().size()==1&&status(cableOnly,Kind.CABLE)==Status.READY,
       "Cable remains visible without a connected endpoint");
  for(var goal:Goal.values())h.assertTrue(issue(analyze(h,goal,cableOnly),Issue.NO_RELEVANT_VISIBLE_DEVICE),
       "A cable-only snapshot cannot establish a relevant visible output/device for "+goal);
  h.assertTrue(before.equals(world(l,positions)),"Finding a visible cable without a device performs no repair or graph traversal");

  // Actual dirty topology is not a reason to assert globally missing devices.
  l.removeBlock(p.east(),false);MediaNetworks.changed(l,p);
  before=world(l,positions);var pending=read(h,actor,requested);
  h.assertTrue(pending.nodes().size()==1&&pending.edges().isEmpty()&&status(pending,Kind.COMPUTER)==Status.PENDING,"Dirty origin yields an honest pending singleton");
  for(var goal:Goal.values()){
   var result=analyze(h,goal,pending);
   h.assertTrue(result.findings().stream().anyMatch(f->f.issue()==Issue.ANCHOR_PENDING&&f.nodeIndex()==0&&f.action()==Action.WAIT_AND_REFRESH)
        &&!result.noVisibleIssues(),"Dirty origin suggests refreshing the existing map, not a successful diagnosis");
   h.assertTrue(!issue(result,Issue.NO_RELEVANT_VISIBLE_DEVICE)&&!issue(result,Issue.ISOLATED_ANCHOR),"Pending snapshot cannot prove disconnection or missing outputs");
  }
  h.assertTrue(before.equals(world(l,positions)),"The wizard must not flush dirty graph edits");
  MediaNetworks.flush(l);before=world(l,positions);
  var isolated=read(h,actor,requested);
  h.assertTrue(!isolated.truncated()&&isolated.nodes().size()==1&&isolated.edges().isEmpty()&&status(isolated,Kind.COMPUTER)==Status.READY,"Normal server graph update confirms an isolated visible origin");
  for(var goal:Goal.values()){
   var result=analyze(h,goal,isolated);
   h.assertTrue(!result.noVisibleIssues()&&result.findings().stream().anyMatch(f->f.issue()==Issue.ISOLATED_ANCHOR&&f.nodeIndex()==0&&f.action()==Action.CHECK_VISIBLE_LINKS)
        &&!issue(result,Issue.NO_RELEVANT_VISIBLE_DEVICE),"Known isolated anchor is the scoped explanation for "+goal+", without duplicate missing-device advice");
  }
  h.assertTrue(before.equals(world(l,positions)),"Completed topology is still read-only when producing advice");
  h.succeed();
 }

 @GameTest(template="test_empty",batch="media_diagnostics")
 public static void omittedSourceAndPrivateDeviceMetadataCannotChangeAdvice(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));
  var actor=player(l,p,"diagPrivacy");
  l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  l.setBlockAndUpdate(p.east().north(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  l.setBlockAndUpdate(p.east().south(),CustomMusic.CINEMA.get().defaultBlockState());
  var computer=(ComputerEntity)l.getBlockEntity(p);computer.powered=true;computer.owner=actor.getUUID();
  var display=(DisplayEntity)l.getBlockEntity(p.east(2));display.owner=UUID.randomUUID();
  var speaker=(SpeakerEntity)l.getBlockEntity(p.east().north());
  var cinema=(CinemaControllerEntity)l.getBlockEntity(p.east().south());
  MediaNetworks.flush(l);AudioNetworks.flush(l);
  var menu=new ComputerMenu(62,actor.getInventory(),p);actor.containerMenu=menu;
  var request=request(computer,62,123456789987654321L);
  // Ordinary synthetic cached route metadata only; this URI is never opened or fetched.
  String privateMarker="synthetic-diagnostics-private-home-marker";
  computer.home="https://example.invalid/?"+privateMarker;
  computer.storageSource=privateMarker;
  display.channels="private-channel-marker|https://example.invalid/";
  display.route="no_source";display.computer=null;display.computerId=null;
  speaker.mediaState="no_source";speaker.mediaComputer=null;speaker.mediaComputerId=null;
  cinema.target=null;cinema.targetId=null;
  var positions=List.of(p,p.east(),p.east(2),p.east().north(),p.east().south());
  var before=world(l,positions);var absent=read(h,actor,request);
  h.assertTrue(!absent.truncated()&&absent.nodes().size()==5&&status(absent,Kind.DISPLAY)==Status.PENDING
       &&status(absent,Kind.SPEAKER)==Status.PENDING&&status(absent,Kind.CINEMA)==Status.PENDING,"Fixture proves projected-local unresolved statuses");
  var input=MediaDiagnosticsSnapshotAdapter.fromSnapshot(absent);var absentReports=new EnumMap<Goal,Report>(Goal.class);
  for(var goal:Goal.values())absentReports.put(goal,analyze(h,goal,absent));
  var exported=ru.custommusic.DiagnosticExport.format(input);
  h.assertTrue(exported.contains("visible_devices=4\n")&&exported.contains("visible_cables=1\n")&&exported.contains("playback_verified=unknown\n")
       &&!exported.contains(privateMarker)&&!exported.contains("private-channel-marker")&&!exported.contains(computer.id.toString())
       &&!exported.contains(actor.getUUID().toString())&&!exported.contains(Long.toString(request.nonce()))&&!exported.contains("x="),
       "Clipboard schema exports only fixed aggregate fields of the authorized visible projection");
  var publicText=input+" "+absentReports;
  h.assertTrue(!publicText.contains(privateMarker)&&!publicText.contains("private-channel-marker")
       &&!publicText.contains(computer.id.toString())&&!publicText.contains(actor.getUUID().toString())&&!publicText.contains(display.id.toString())
       &&!publicText.contains(display.owner.toString())&&!publicText.contains(Long.toString(request.nonce())),"Wizard receives only public relative topology, not identifying packet header, URL, storage/channel metadata or owner IDs");
  h.assertTrue(before.equals(world(l,positions)),"Initial unresolved diagnosis neither fixes nor modifies anything");

  // An omitted/unavailable cached target is indistinguishable from an absent target.
  var omittedPos=p.east(MediaNetworkMapNetwork.MAX_RADIUS+1);var omittedId=UUID.randomUUID();
  display.route="connected";display.computer=omittedPos;display.computerId=omittedId;
  speaker.mediaState="connected";speaker.mediaComputer=omittedPos;speaker.mediaComputerId=omittedId;
  cinema.target=omittedPos;cinema.targetId=omittedId;
  computer.home="https://example.invalid/?another-private-marker";computer.storageSource="another-private-marker";
  before=world(l,positions);
  var omitted=read(h,actor,request);
  h.assertTrue(absent.equals(omitted)&&input.equals(MediaDiagnosticsSnapshotAdapter.fromSnapshot(omitted)),"Actual authorized snapshot and sanitized wizard input cannot expose omitted target existence or changed private metadata");
  h.assertTrue(exported.equals(ru.custommusic.DiagnosticExport.format(MediaDiagnosticsSnapshotAdapter.fromSnapshot(omitted))),
       "Export cannot reveal changed private metadata and omitted destination existence");
  for(var goal:Goal.values()){
   var result=analyze(h,goal,omitted);
   h.assertTrue(absentReports.get(goal).equals(result),"Advice is identical for absent and omitted destinations in "+goal);
   h.assertTrue(!result.toString().contains(omittedId.toString())&&!result.toString().contains("another-private-marker"),"Findings cannot retain omitted target identifiers or private metadata");
  }
  h.assertTrue(before.equals(world(l,positions))&&actor.containerMenu==menu,"Even unresolved diagnostics preserve device route/settings, blocks and graph traversal count");

  // Request authorization remains the existing computer-menu boundary; the adapter cannot create a response.
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,new MediaNetworkMapNetwork.Request(p,computer.id,63,request.nonce()))==null,"Wrong open menu ID yields no snapshot to diagnose");
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,new MediaNetworkMapNetwork.Request(p,UUID.randomUUID(),62,request.nonce()))==null,"Wrong device yields no snapshot to diagnose");
  actor.setPos(p.east(16).getCenter());
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,request)==null,"Out-of-range menu cannot yield diagnostic input");
  actor.setPos(p.getCenter());
  h.assertTrue(omitted.equals(read(h,actor,request)),"Returning to valid menu range permits the same constrained projection");
  h.assertTrue(before.equals(world(l,positions)),"Rejected requests neither mutate nor refresh devices");
  h.succeed();
 }
}
