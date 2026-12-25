package ru.custommusic.testing;
import java.util.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;import net.minecraft.core.registries.Registries;import net.minecraft.gametest.framework.*;import net.minecraft.network.chat.Component;import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;import net.minecraft.util.RandomSource;import net.minecraft.world.InteractionHand;import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.*;import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;import net.minecraft.world.level.levelgen.structure.structures.DesertPyramidPiece;
import ru.custommusic.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class StructureLocatorGameTests{
 private static final class Participant extends ServerPlayer {
  boolean disconnected;
  Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"LocatorTest"),ClientInformation.createDefault());}
  @Override public boolean hasDisconnected(){return disconnected;}@Override public void displayClientMessage(Component c,boolean o){}
 }
 private static Participant actor(ServerLevel l,BlockPos pos){var p=new Participant(l);p.setPos(pos.getCenter());return p;}
 @GameTest(template="test_empty",batch="structure_locator_probe") public static void onlyLoadedActualStartsCanReturnCoordinates(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,1,2));var p=actor(l,at);int cx=at.getX()>>4,cz=at.getZ()>>4;
  var chunk=l.getChunkSource().getChunkNow(cx,cz);h.assertTrue(chunk!=null,"only use already-loaded fixture chunk");
  var structure=l.registryAccess().registryOrThrow(Registries.STRUCTURE).getOptional(ResourceLocation.withDefaultNamespace("desert_pyramid")).orElseThrow();
  var prior=new HashMap<>(chunk.getAllStarts());
  try{
   var piece=new DesertPyramidPiece(RandomSource.create(17L),at.getX(),at.getZ());var center=piece.getBoundingBox().getCenter();
   var start=new StructureStart(structure,chunk.getPos(),0,new PiecesContainer(List.of(piece)));chunk.setStartForStructure(structure,start);
   var verified=StructureLocatorService.probe(p,l,structure,cx,cz);
   h.assertTrue(verified!=null&&verified.equals(new LocatorScan.Point(center.getX(),center.getY(),center.getZ())),"Returns position only from actual structure piece");
   chunk.setStartForStructure(structure,StructureStart.INVALID_START);h.assertTrue(StructureLocatorService.probe(p,l,structure,cx,cz)==null,"Invalid start never produces coordinates");
   int far=1_860_000;h.assertTrue(l.getChunkSource().getChunkNow(far,far)==null&&StructureLocatorService.probe(p,l,structure,far,far)==null&&l.getChunkSource().getChunkNow(far,far)==null,"Checking a far unloaded chunk leaves it unloaded");
  }finally{chunk.setAllStarts(prior);}
  h.succeed();
 }
 @GameTest(template="test_empty",batch="structure_locator_waypoint",timeoutTicks=200)
 public static void scanningTheSelectedRowSavesOnlyVerifiedPieceAndClearsIt(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,1,2));var p=actor(l,at);var chunk=l.getChunkSource().getChunkNow(at.getX()>>4,at.getZ()>>4);
  var registry=l.registryAccess().registryOrThrow(Registries.STRUCTURE);String key="minecraft:desert_pyramid";var structure=registry.getOptional(ResourceLocation.parse(key)).orElseThrow();
  var prior=new HashMap<>(chunk.getAllStarts());var piece=new DesertPyramidPiece(RandomSource.create(21),at.getX(),at.getZ());var center=piece.getBoundingBox().getCenter();p.setPos(center.getCenter());
  chunk.setStartForStructure(structure,new StructureStart(structure,chunk.getPos(),0,new PiecesContainer(List.of(piece))));
  try{
   var item=new ItemStack(CustomMusic.STRUCTURE_LOCATOR.get());p.setItemInHand(InteractionHand.MAIN_HAND,item);
   var device=UUID.randomUUID();var tag=new net.minecraft.nbt.CompoundTag();tag.putUUID("CustomMusicLocatorId",device);item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));
   var token=UUID.randomUUID();var menu=new StructureLocatorMenu(115,p.getInventory(),InteractionHand.MAIN_HAND,device,token);p.containerMenu=menu;String dim=l.dimension().location().toString();
   var browse=StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(menu.containerId,token,1,StructureLocatorNetwork.Op.BROWSE,dim,key,0,0,""));
   h.assertTrue(browse!=null&&browse.rows().contains(key),"Explicit registry ID offered even when test dimension uses atypical biome");
   var pending=StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(menu.containerId,token,2,StructureLocatorNetwork.Op.SCAN,dim,key,0,0,key));
   h.assertTrue(pending!=null&&pending.status()==StructureLocatorNetwork.Status.SCANNING&&pending.target()==null,"Scanning does not expose a speculative waypoint");
   h.runAfterDelay(110,()->{try{
    var status=StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(menu.containerId,token,3,StructureLocatorNetwork.Op.BROWSE,dim,key,0,0,""));
    h.assertTrue(status!=null&&status.target()!=null&&status.target().pos().equals(center)&&status.target().structure().equals(key),"Real scheduled scan yields exact nearest piece");
    var other=new StructureLocatorNetwork.Target("minecraft:the_nether",key,center);
    if(!dim.equals(other.dim()))h.assertTrue(!StructureLocatorService.guide(p,other).getString().contains("XYZ"),"Other dimension never yields a false direction");
    var clear=StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(menu.containerId,token,4,StructureLocatorNetwork.Op.CLEAR,dim,key,0,0,""));
    h.assertTrue(clear.target()==null,"Clearing removes the player's waypoint");h.succeed();
   }finally{chunk.setAllStarts(prior);}});
  }catch(RuntimeException|Error e){chunk.setAllStarts(prior);throw e;}
 }
 @GameTest(template="test_empty",batch="structure_locator_stale")
 public static void acceptedNewScanCannotContinueAnEarlierWaypoint(GameTestHelper h){
  var l=h.getLevel();var p=actor(l,h.absolutePos(new BlockPos(2,1,2)));var item=new ItemStack(CustomMusic.STRUCTURE_LOCATOR.get());p.setItemInHand(InteractionHand.MAIN_HAND,item);
  var device=UUID.randomUUID();var cd=new net.minecraft.nbt.CompoundTag();cd.putUUID("CustomMusicLocatorId",device);item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(cd));
  var token=UUID.randomUUID();var m=new StructureLocatorMenu(116,p.getInventory(),InteractionHand.MAIN_HAND,device,token);p.containerMenu=m;
  String dim=l.dimension().location().toString(),key="minecraft:desert_pyramid";var previous=p.blockPosition().west(16);var saved=new net.minecraft.nbt.CompoundTag();
  saved.putUUID("Device",device);saved.putString("Dimension",dim);saved.putString("Structure",key);saved.putLong("Position",previous.asLong());p.getPersistentData().put("CustomMusicStructureWaypoint",saved);
  var browse=StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(m.containerId,token,1,StructureLocatorNetwork.Op.BROWSE,dim,key,0,0,""));
  h.assertTrue(browse!=null&&browse.target()!=null&&browse.target().pos().equals(previous),"Ordinary browsing keeps the persisted guide");
  var pending=StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(m.containerId,token,2,StructureLocatorNetwork.Op.SCAN,dim,key,0,0,key));
  h.assertTrue(pending!=null&&pending.status()==StructureLocatorNetwork.Status.SCANNING&&pending.target()==null&&!p.getPersistentData().contains("CustomMusicStructureWaypoint"),"New accepted scan clears only its obsolete previous guide before any coordinates; action bar cannot guide to old target");
  var clear=StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(m.containerId,token,3,StructureLocatorNetwork.Op.CLEAR,dim,key,0,0,""));h.assertTrue(clear!=null&&clear.target()==null,"Explicitly cancel scheduled fixture");h.succeed();
 }
 @GameTest(template="test_empty",batch="structure_locator_catalogue") public static void realRegistryPagesAreScopedToTheHeldMenu(GameTestHelper h){
  var l=h.getLevel();var p=actor(l,h.absolutePos(new BlockPos(2,1,2)));var item=new ItemStack(CustomMusic.STRUCTURE_LOCATOR.get());p.setItemInHand(InteractionHand.MAIN_HAND,item);
  var device=UUID.randomUUID();var tag=new net.minecraft.nbt.CompoundTag();tag.putUUID("CustomMusicLocatorId",device);item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(tag));
  var token=UUID.randomUUID();var menu=new StructureLocatorMenu(114,p.getInventory(),InteractionHand.MAIN_HAND,device,token);p.containerMenu=menu;
  String dim=l.dimension().location().toString();var req=new StructureLocatorNetwork.Request(menu.containerId,token,1,StructureLocatorNetwork.Op.BROWSE,dim,"minecraft:desert_pyramid",0,0,"");
  var row=StructureLocatorService.handle(p,req);h.assertTrue(row!=null&&row.rows().contains("minecraft:desert_pyramid")&&row.target()==null&&row.dims().contains("minecraft:overworld"),"Server catalogue uses registry identifiers without returning fictional coordinates");
  var invalid=new StructureLocatorNetwork.Request(menu.containerId,token,2,StructureLocatorNetwork.Op.SCAN,dim,"minecraft:desert_pyramid",0,0,"minecraft:stronghold");
  h.assertTrue(StructureLocatorService.handle(p,invalid)==null,"Unoffered source cannot initiate a scan");
  p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);h.assertTrue(!menu.stillValid(p)&&StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(menu.containerId,token,3,StructureLocatorNetwork.Op.SCAN,dim,"minecraft:desert_pyramid",0,0,"minecraft:desert_pyramid"))==null,"Swapping the held instrument invalidates the menu");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="structure_locator_disconnect")
 public static void disconnectedMenuCannotClearWaypointOrAuthorizeAnotherPlayer(GameTestHelper h){
  var l=h.getLevel();var p=actor(l,h.absolutePos(new BlockPos(2,1,2)));var item=new ItemStack(CustomMusic.STRUCTURE_LOCATOR.get());p.setItemInHand(InteractionHand.MAIN_HAND,item);
  var device=UUID.randomUUID();var cd=new net.minecraft.nbt.CompoundTag();cd.putUUID("CustomMusicLocatorId",device);item.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,net.minecraft.world.item.component.CustomData.of(cd));
  var token=UUID.randomUUID();var m=new StructureLocatorMenu(117,p.getInventory(),InteractionHand.MAIN_HAND,device,token);p.containerMenu=m;
  String dim=l.dimension().location().toString(),key="minecraft:desert_pyramid";var previous=p.blockPosition().west(16);var saved=new net.minecraft.nbt.CompoundTag();
  saved.putUUID("Device",device);saved.putString("Dimension",dim);saved.putString("Structure",key);saved.putLong("Position",previous.asLong());p.getPersistentData().put("CustomMusicStructureWaypoint",saved);
  var browse=StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(m.containerId,token,1,StructureLocatorNetwork.Op.BROWSE,dim,key,0,0,""));
  h.assertTrue(browse!=null&&browse.target()!=null,"Live operator sees own waypoint");
  var other=actor(l,p.blockPosition());other.setItemInHand(InteractionHand.MAIN_HAND,item.copy());var secondToken=UUID.randomUUID();
  var m2=new StructureLocatorMenu(117,other.getInventory(),InteractionHand.MAIN_HAND,device,secondToken);other.containerMenu=m2;
  h.assertTrue(StructureLocatorService.handle(other,new StructureLocatorNetwork.Request(m2.containerId,token,1,StructureLocatorNetwork.Op.BROWSE,dim,key,0,0,""))==null,"Copied device and menu number do not authorize another player’s token");
  var second=StructureLocatorService.handle(other,new StructureLocatorNetwork.Request(m2.containerId,secondToken,1,StructureLocatorNetwork.Op.BROWSE,dim,key,0,0,""));
  h.assertTrue(second!=null&&second.target()==null,"Other player's own fresh menu cannot see operator's waypoint");
  p.disconnected=true;
  h.assertTrue(!m.stillValid(p)&&StructureLocatorService.handle(p,new StructureLocatorNetwork.Request(m.containerId,token,2,StructureLocatorNetwork.Op.CLEAR,dim,key,0,0,""))==null&&p.getPersistentData().getCompound("CustomMusicStructureWaypoint").equals(saved),"Disconnected actor awaiting logout cannot clear persisted waypoint");
  h.succeed();
 }
}
