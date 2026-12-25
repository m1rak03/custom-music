package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.network.AudioNetworks;
import ru.custommusic.network.MediaNetworks;

import java.util.*;

/** Real, isolated loaded device fixtures for the read-only server map. No browser, audio or media is started. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class MediaNetworkMapGameTests {
 private static FakePlayer player(ServerLevel level,BlockPos position,String name){
  var fake=new FakePlayer(level,new GameProfile(UUID.randomUUID(),name));
  fake.setPos(position.getCenter());
  return fake;
 }
 private static MediaNetworkMapNetwork.Request request(ComputerEntity computer,int menuId,long nonce){
  return new MediaNetworkMapNetwork.Request(computer.getBlockPos(),computer.id,menuId,nonce);
 }
 private static Map<BlockPos,MediaNetworkMapNetwork.Kind> nodes(GameTestHelper h,MediaNetworkMapNetwork.Snapshot snapshot){
  Map<BlockPos,MediaNetworkMapNetwork.Kind> result=new HashMap<>();
  for(var node:snapshot.nodes()){
   var relative=new BlockPos(node.x(),node.y(),node.z());
   h.assertTrue(result.put(relative,node.kind())==null,"No duplicate map coordinates");
  }
  return result;
 }
 private static Set<Set<BlockPos>> edges(GameTestHelper h,MediaNetworkMapNetwork.Snapshot snapshot){
  Set<Set<BlockPos>> result=new HashSet<>();
  for(var edge:snapshot.edges()){
   h.assertTrue(edge.from()>=0&&edge.from()<edge.to()&&edge.to()<snapshot.nodes().size(),"Canonical map edge indexes refer to distinct visible nodes");
   var a=snapshot.nodes().get(edge.from());var b=snapshot.nodes().get(edge.to());
   var pair=Set.of(new BlockPos(a.x(),a.y(),a.z()),new BlockPos(b.x(),b.y(),b.z()));
   h.assertTrue(result.add(pair),"No duplicate or reversed duplicate graph edges");
  }
  return result;
 }
 private static boolean contains(byte[] source,byte[] sought){
  outer:for(int i=0;i<=source.length-sought.length;i++){
   for(int j=0;j<sought.length;j++)if(source[i+j]!=sought[j])continue outer;
   return true;
  }
  return false;
 }
 private static byte[] wireUuid(UUID id){
  return java.nio.ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
 }
 private static Map<BlockPos,List<CompoundTag>> tags(ServerLevel level,Collection<BlockPos> positions){
  Map<BlockPos,List<CompoundTag>> result=new HashMap<>();
  for(var pos:positions){
   var entity=level.getBlockEntity(pos);
   if(entity!=null)result.put(pos,List.of(entity.saveWithoutMetadata(level.registryAccess()).copy(),entity.getUpdateTag(level.registryAccess()).copy()));
  }
  return result;
 }
 private static Map<BlockPos,BlockState> blocks(ServerLevel level,Collection<BlockPos> positions){
  Map<BlockPos,BlockState> result=new HashMap<>();
  for(var pos:positions)result.put(pos,level.getBlockState(pos));
  return result;
 }

 @GameTest(template="test_empty",batch="media_network_map")
 public static void authorizedMapShowsExactWiredGraphWithoutChangingDevices(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(3,1,3));
  var actor=player(l,p,"mapActor");
  l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(3),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  l.setBlockAndUpdate(p.east().north(),CustomMusic.PROJECTOR.get().defaultBlockState());
  l.setBlockAndUpdate(p.east().south(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2).south(),CustomMusic.CINEMA.get().defaultBlockState());
  // Touching a computer directly without any media cable does not make an endpoint an edge.
  l.setBlockAndUpdate(p.north(),CustomMusic.DISPLAYS.get(DisplayType.LARGE).get().defaultBlockState());
  // The separate audio topology must never appear in the S1 wired MEDIA map.
  l.setBlockAndUpdate(p.west(),CustomMusic.AUDIO_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.west(2),CustomMusic.PLAYER.get().defaultBlockState());
  var c=(ComputerEntity)l.getBlockEntity(p);c.owner=actor.getUUID();c.powered=true;
  c.home="https://example.invalid/?synthetic-private-map-marker";
  var d=(DisplayEntity)l.getBlockEntity(p.east(3));
  var projector=(DisplayEntity)l.getBlockEntity(p.east().north());
  d.owner=actor.getUUID();projector.owner=UUID.randomUUID();
  var speaker=(SpeakerEntity)l.getBlockEntity(p.east().south());
  speaker.enabled=false;
  AudioNetworks.flush(l);MediaNetworks.flush(l);
  h.assertTrue(c.id.equals(d.computerId)&&"connected".equals(d.route)&&c.id.equals(projector.computerId),"Fixture's two visible screens are wired to the computer");
  actor.containerMenu=new ComputerMenu(41,actor.getInventory(),p);
  var requested=request(c,41,123456L);
  // Warm existing route caches through their normal API before proving the map does not retraverse.
  c.connected();MediaNetworks.connected(l,p);
  // Deliberately invalid selection detects an implementation that refreshes/mutates the computer.
  c.selectedSource=p.north();
  long audioTraversals=AudioNetworks.traversals(l),mediaTraversals=MediaNetworks.traversals(l);
  var positions=List.of(p,p.east(),p.east(2),p.east(3),p.east().north(),p.east().south(),p.east(2).south(),p.north(),p.west(),p.west(2));
  var beforeTags=tags(l,positions);var beforeBlocks=blocks(l,positions);

  var snapshot=MediaNetworkMapNetwork.snapshot(actor,requested);
  h.assertTrue(snapshot!=null&&!snapshot.truncated(),"Authorized loaded small graph is complete");
  h.assertTrue(snapshot.pos().equals(p)&&snapshot.device().equals(c.id)&&snapshot.menuId()==41&&snapshot.nonce()==123456L,"Response correlated to the exact authorized computer menu and nonce");
  h.assertTrue(snapshot.nodes().getFirst().x()==0&&snapshot.nodes().getFirst().y()==0&&snapshot.nodes().getFirst().z()==0
       &&snapshot.nodes().getFirst().kind()==MediaNetworkMapNetwork.Kind.COMPUTER,"Anchor is node zero");
  var expected=Map.of(
    BlockPos.ZERO,MediaNetworkMapNetwork.Kind.COMPUTER,
    new BlockPos(1,0,0),MediaNetworkMapNetwork.Kind.CABLE,
    new BlockPos(2,0,0),MediaNetworkMapNetwork.Kind.CABLE,
    new BlockPos(3,0,0),MediaNetworkMapNetwork.Kind.DISPLAY,
    new BlockPos(1,0,-1),MediaNetworkMapNetwork.Kind.PROJECTOR,
    new BlockPos(1,0,1),MediaNetworkMapNetwork.Kind.SPEAKER,
    new BlockPos(2,0,1),MediaNetworkMapNetwork.Kind.CINEMA);
  h.assertTrue(nodes(h,snapshot).equals(expected),"Only the seven connected wired MEDIA nodes are listed, including collaborative peer-owned endpoints");
  var expectedEdges=Set.of(
    Set.of(BlockPos.ZERO,new BlockPos(1,0,0)),
    Set.of(new BlockPos(1,0,0),new BlockPos(2,0,0)),
    Set.of(new BlockPos(2,0,0),new BlockPos(3,0,0)),
    Set.of(new BlockPos(1,0,0),new BlockPos(1,0,-1)),
    Set.of(new BlockPos(1,0,0),new BlockPos(1,0,1)),
    Set.of(new BlockPos(2,0,0),new BlockPos(2,0,1)));
  h.assertTrue(edges(h,snapshot).equals(expectedEdges),"Exactly the six physical wired links; touching endpoint devices do not get a fabricated edge");
  h.assertTrue(snapshot.nodes().stream().anyMatch(n->n.kind()==MediaNetworkMapNetwork.Kind.SPEAKER&&n.status()==MediaNetworkMapNetwork.Status.OFF)
       &&snapshot.nodes().stream().anyMatch(n->n.kind()==MediaNetworkMapNetwork.Kind.CINEMA&&n.status()==MediaNetworkMapNetwork.Status.PENDING),
       "Disabled speaker is OFF; an unbound cinema with visible display candidates is PENDING rather than disclosing global absence");
  h.assertTrue(!snapshot.toString().contains("synthetic-private-map-marker")&&!snapshot.toString().contains(actor.getUUID().toString())
       &&!snapshot.toString().contains(projector.owner.toString()),"Map DTO does not disclose private home address or player/endpoint-owner IDs");
  var buffer=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),l.registryAccess());
  try{
   MediaNetworkMapNetwork.Snapshot.CODEC.encode(buffer,snapshot);
   var wire=new byte[buffer.readableBytes()];buffer.getBytes(buffer.readerIndex(),wire);
   h.assertTrue(wire.length<=128&&contains(wire,wireUuid(c.id))&&!contains(wire,wireUuid(actor.getUUID()))
        &&!contains(wire,wireUuid(projector.owner))&&!contains(wire,"synthetic-private-map-marker".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
        "Compact actual packet contains authorized anchor identity, not hidden owner IDs or raw address");
   h.assertTrue(MediaNetworkMapNetwork.Snapshot.CODEC.decode(buffer).equals(snapshot)&&buffer.readableBytes()==0,"Native snapshot codec round trip");
  }finally{buffer.release();}

  for(int i=0;i<10;i++)h.assertTrue(snapshot.equals(MediaNetworkMapNetwork.snapshot(actor,requested)),"Repeated read-only snapshots have deterministic ordering, edges and counts");
  h.assertTrue(beforeTags.equals(tags(l,positions))&&beforeBlocks.equals(blocks(l,positions)),"Map reads cannot mutate power, source selection, volume, routes, other NBT or block states");
  h.assertTrue(audioTraversals==AudioNetworks.traversals(l)&&mediaTraversals==MediaNetworks.traversals(l),"Map reads do not traverse/rebuild live route graph");
  h.succeed();
 }

 @GameTest(template="test_empty",batch="media_network_map")
 public static void incorrectMenuIdentityRangeAndReplacedAnchorCannotReadMap(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,1));
  l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  var c=(ComputerEntity)l.getBlockEntity(p);
  var actor=player(l,p,"mapAccess");c.owner=actor.getUUID();c.powered=true;MediaNetworks.flush(l);
  var menu=new ComputerMenu(42,actor.getInventory(),p);actor.containerMenu=menu;
  var valid=request(c,42,123457L);
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,valid)!=null,"Control: nearby player with matching open menu is authorized");
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,new MediaNetworkMapNetwork.Request(p,c.id,43,123457L))==null,"Wrong container ID denied");
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,new MediaNetworkMapNetwork.Request(p,UUID.randomUUID(),42,123457L))==null,"Wrong computer identity denied");
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,new MediaNetworkMapNetwork.Request(p.east(),c.id,42,123457L))==null,"Wrong anchor position denied");
  var guest=player(l,p,"mapSpoof");guest.containerMenu=menu;
  h.assertTrue(MediaNetworkMapNetwork.snapshot(guest,valid)==null,"Another player cannot impersonate menu owner");
  actor.containerMenu=new DisplayMenu(42,actor.getInventory(),p.east(2));
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,valid)==null,"An unrelated menu with same container ID cannot request a computer map");
  actor.containerMenu=menu;actor.setPos(p.east(16).getCenter());
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,valid)==null,"Stale open menu outside interaction range is denied");
  actor.setPos(p.getCenter());
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,valid)!=null,"Returning to valid interaction range works");
  l.removeBlock(p,false);
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,valid)==null,"Removed anchor denied without a fake map");
  l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  var replacement=(ComputerEntity)l.getBlockEntity(p);replacement.powered=true;
  h.assertTrue(!replacement.id.equals(c.id),"Replacement has a genuinely new device ID");
  MediaNetworks.flush(l);
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,valid)==null,"Old request cannot see replacement computer");
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,request(replacement,42,123458L))==null,"New device ID cannot reuse stale ComputerMenu");
  actor.containerMenu=new ComputerMenu(44,actor.getInventory(),p);
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,request(replacement,44,123459L))!=null,"New local authenticated menu can see replacement");
  h.succeed();
 }

 @GameTest(template="test_empty",batch="media_network_map")
 public static void pendingEditsNeverFlushAndDisconnectedNodesDisappear(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));
  l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  var c=(ComputerEntity)l.getBlockEntity(p);c.powered=true;
  var d=(DisplayEntity)l.getBlockEntity(p.east(2));
  var actor=player(l,p,"mapPending");c.owner=d.owner=actor.getUUID();
  actor.containerMenu=new ComputerMenu(45,actor.getInventory(),p);
  var request=request(c,45,123460L);
  long before=MediaNetworks.traversals(l);
  var pending=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(pending!=null&&!pending.truncated()&&pending.edges().isEmpty()
       &&pending.nodes().equals(List.of(new MediaNetworkMapNetwork.Node(0,0,0,MediaNetworkMapNetwork.Kind.COMPUTER,MediaNetworkMapNetwork.Status.PENDING))),
       "New unindexed/dirty anchor is PENDING; map cannot flush the queued world edits");
  h.assertTrue(before==MediaNetworks.traversals(l),"Initial snapshot does not run topology traversal");

  MediaNetworks.flush(l);
  var connected=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(connected!=null&&connected.nodes().size()==3&&connected.edges().size()==2&&connected.nodes().getFirst().status()==MediaNetworkMapNetwork.Status.READY,
       "Normal server flush makes the three-node wired map ready");
  h.assertTrue(connected.nodes().stream().anyMatch(n->n.kind()==MediaNetworkMapNetwork.Kind.DISPLAY&&n.status()==MediaNetworkMapNetwork.Status.CONNECTED),
       "Actual selected powered computer route is CONNECTED");
  h.assertTrue(MediaNetworkMapNetwork.snapshot(actor,request).equals(connected),"No changes means identical snapshot");
  c.powered=false;
  var off=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(off.nodes().getFirst().status()==MediaNetworkMapNetwork.Status.OFF
       &&off.nodes().stream().anyMatch(n->n.kind()==MediaNetworkMapNetwork.Kind.DISPLAY&&n.status()==MediaNetworkMapNetwork.Status.OFF),
       "Live power status is shown without changing connectivity or route");
  c.powered=true;

  l.removeBlock(p.east(),false);
  long afterEdit=MediaNetworks.traversals(l);
  var stale=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(stale!=null&&!stale.truncated()&&stale.nodes().size()==1&&stale.edges().isEmpty(),
       "Before normal flush, dirty removed cable cannot leak its now-disconnected display");
  h.assertTrue(afterEdit==MediaNetworks.traversals(l),"Read-only map does not process dirty edits");
  MediaNetworks.flush(l);
  var disconnected=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(disconnected!=null&&!disconnected.truncated()&&disconnected.nodes().size()==1&&disconnected.edges().isEmpty()
       &&disconnected.nodes().getFirst().status()==MediaNetworkMapNetwork.Status.READY&&d.computerId==null,
       "Clean isolated loaded computer remains READY while the disconnected display is outside its map");

  l.setBlockAndUpdate(p.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  var rebuilding=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(rebuilding!=null&&rebuilding.nodes().size()==1&&rebuilding.edges().isEmpty(),"Queued repair cannot appear before the normal topology update");
  MediaNetworks.flush(l);
  var repaired=MediaNetworkMapNetwork.snapshot(actor,request);
  h.assertTrue(repaired!=null&&repaired.nodes().size()==3&&repaired.edges().size()==2&&c.id.equals(d.computerId),
       "Explicit normal flush restores original wired map and route");
  h.succeed();
 }
}
