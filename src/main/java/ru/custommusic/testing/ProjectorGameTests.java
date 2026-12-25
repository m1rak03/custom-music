package ru.custommusic.testing;
import ru.custommusic.*;
import ru.custommusic.network.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import java.util.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class ProjectorGameTests {
 private static void clear(net.minecraft.server.level.ServerLevel l,BlockPos p){for(int x=-10;x<=10;x++)for(int y=0;y<6;y++)for(int z=0;z<=9;z++)l.setBlockAndUpdate(p.offset(x,y,z),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());}
 private static void tile(net.minecraft.server.level.ServerLevel l,BlockPos p){l.setBlockAndUpdate(p,CustomMusic.PROJECTION_SCREEN.get().defaultBlockState().setValue(ProjectionScreenBlock.FACING,Direction.NORTH));}
 @GameTest(template="test_empty",batch="projector_rectangle") public static void rectangleRayAndEditCaching(GameTestHelper h){var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,1));clear(l,p);l.setBlockAndUpdate(p,CustomMusic.PROJECTOR.get().defaultBlockState().setValue(ProjectorBlock.FACING,Direction.SOUTH));var e=(ProjectorEntity)l.getBlockEntity(p);for(int x=-2;x<4;x++)for(int y=0;y<4;y++)tile(l,p.offset(x,y,7));ProjectionNetworks.flush(l);h.assertTrue(e.screen!=null&&e.projection.equals("ready"),"Projector found rectangular screen: "+e.projection);var anchor=(ProjectionScreenEntity)l.getBlockEntity(e.screen);h.assertTrue(anchor.controller()&&anchor.width==6&&anchor.height==4,"Single lower-left controller");long builds=ProjectionNetworks.rebuilds(l);for(int i=0;i<100;i++)ProjectionNetworks.flush(l);h.assertTrue(builds==ProjectionNetworks.rebuilds(l),"No per-frame/per-idle rebuild");BlockPos corner=p.offset(-2,3,7);l.removeBlock(corner,false);ProjectionNetworks.flush(l);h.assertTrue(e.screen==null&&e.projection.equals("screen_invalid"),"Incomplete screen is rejected");tile(l,corner);ProjectionNetworks.flush(l);h.assertTrue(e.screen!=null,"Repair restores projection");l.setBlockAndUpdate(p.south(3),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());ProjectionNetworks.flush(l);h.assertTrue(e.projection.equals("blocked"),"Block interrupts projection");l.removeBlock(p.south(3),false);ProjectionNetworks.flush(l);h.assertTrue(e.screen!=null,"Removing obstacle restores projection");h.succeed();}
 @GameTest(template="test_empty",batch="projector_limits") public static void safeBoundsWrongSideAndThrow(GameTestHelper h){var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,1));clear(l,p);l.setBlockAndUpdate(p,CustomMusic.PROJECTOR.get().defaultBlockState().setValue(ProjectorBlock.FACING,Direction.SOUTH));var e=(ProjectorEntity)l.getBlockEntity(p);for(int x=-16;x<16;x++)for(int y=0;y<32;y++)tile(l,p.offset(x,y,4));ProjectionNetworks.flush(l);h.assertTrue(e.screen!=null&&e.projection.equals("ready"),"Full 32x32 screen accepted: "+e.projection);var full=(ProjectionScreenEntity)l.getBlockEntity(e.screen);h.assertTrue(full.width==32&&full.height==32,"Maximum canvas has one 32x32 controller");for(int x=-16;x<16;x++)for(int y=0;y<32;y++)l.removeBlock(p.offset(x,y,4),false);for(int x=-16;x<17;x++)tile(l,p.offset(x,0,4));ProjectionNetworks.flush(l);h.assertTrue(e.projection.equals("screen_invalid"),"33-block screen exceeds bound");for(int x=-16;x<17;x++)l.removeBlock(p.offset(x,0,4),false);l.setBlockAndUpdate(p.south(2),CustomMusic.PROJECTION_SCREEN.get().defaultBlockState().setValue(ProjectionScreenBlock.FACING,Direction.NORTH));ProjectionNetworks.flush(l);h.assertTrue(e.projection.equals("too_near"),"Minimum throw enforced");l.removeBlock(p.south(2),false);l.setBlockAndUpdate(p.south(5),CustomMusic.PROJECTION_SCREEN.get().defaultBlockState().setValue(ProjectionScreenBlock.FACING,Direction.SOUTH));ProjectionNetworks.flush(l);h.assertTrue(e.projection.equals("backwards"),"Wrong screen side rejected");h.succeed();}
 @GameTest(template="test_empty",batch="projector_wiring") public static void wiredSourcePersistenceAndEngineeringRecipes(GameTestHelper h){var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,1));clear(l,p);l.setBlockAndUpdate(p,CustomMusic.PROJECTOR.get().defaultBlockState());l.setBlockAndUpdate(p.west(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(p.west(2),CustomMusic.COMPUTER.get().defaultBlockState());var e=(ProjectorEntity)l.getBlockEntity(p);var c=(ComputerEntity)l.getBlockEntity(p.west(2));c.owner=e.owner=UUID.randomUUID();MediaNetworks.flush(l);h.assertTrue(c.id.equals(e.computerId),"Projector reuses authenticated Media Cable route");e.distance=32;e.scale=175;e.offsetX=-4;e.offsetY=3;e.aspect=2;e.enabled=false;var copy=new ProjectorEntity(p,e.getBlockState());copy.loadWithComponents(e.saveWithoutMetadata(l.registryAccess()),l.registryAccess());h.assertTrue(copy.distance==32&&copy.scale==175&&copy.offsetX==-4&&copy.offsetY==3&&copy.aspect==2&&!copy.enabled&&copy.computerId.equals(c.id),"Projection settings and endpoint persist");for(String id:new String[]{"cinema_projector","projection_screen"})h.assertTrue(l.getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(CustomMusic.ID,id)).orElseThrow().value() instanceof EngineeringRecipe,"Engineering-only recipe "+id);h.succeed();}
 @GameTest(template="test_empty",batch="projector_audio_auto") public static void wiredSharedFilmReturnsToItsExactComputer(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(3,1,3));var cable=p.east();
  l.setBlockAndUpdate(p,CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(cable,CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(cable.south(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  l.setBlockAndUpdate(cable.east(),CustomMusic.PROJECTOR.get().defaultBlockState());
  var pc=(ComputerEntity)l.getBlockEntity(p);pc.powered=true;pc.sync();
  var speaker=(SpeakerEntity)l.getBlockEntity(cable.south());var projector=(ProjectorEntity)l.getBlockEntity(cable.east());
  MediaNetworks.flush(l);var saved=speaker.rememberedRoute;
  h.assertTrue(saved!=null&&pc.id.equals(speaker.mediaComputerId),"Idle speaker discovered exact wired computer");
  long t=SharedPlayback.now();
  // Reserved test domain; sets server metadata only. No media is requested.
  projector.sharedVideo.source("https://example.invalid/synthetic-color.webm",t);
  projector.sharedVideo.command(SharedPlayback.PLAYING,0,t);projector.sync();MediaNetworks.flush(l);
  h.assertTrue(projector.id.equals(speaker.mediaComputerId)&&projector.getBlockPos().equals(speaker.mediaComputer)&&saved.equals(speaker.rememberedRoute),
      "Already-connected speaker receives playing projector without overwriting saved computer");
  projector.sharedVideo.command(SharedPlayback.PAUSED,0,t+50);projector.sync();MediaNetworks.flush(l);
  h.assertTrue(pc.id.equals(speaker.mediaComputerId)&&saved.equals(speaker.rememberedRoute),"Pause restores computer without recabling");
  var actor=UUID.randomUUID();MediaNetworks.selectSpeaker(speaker,pc,actor);
  projector.sharedVideo.command(SharedPlayback.PLAYING,0,t+100);projector.sync();MediaNetworks.flush(l);
  h.assertTrue(pc.id.equals(speaker.mediaComputerId)&&speaker.mediaPreferred,"Explicit source stays authoritative");
  l.removeBlock(cable,false);MediaNetworks.flush(l);h.assertTrue(speaker.mediaComputerId==null,"No audio path after cable cut");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="projector_audio_multiplayer") public static void twoListenersUseSameWiredProjectorAndLoseWatchOnCut(GameTestHelper h){
  var l=h.getLevel();var pcPos=h.absolutePos(new BlockPos(1,1,2));var cable=pcPos.east();var projectorPos=cable.east();
  l.setBlockAndUpdate(pcPos,CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(cable,CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(projectorPos,CustomMusic.PROJECTOR.get().defaultBlockState());
  l.setBlockAndUpdate(cable.north(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  l.setBlockAndUpdate(cable.south(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  var pc=(ComputerEntity)l.getBlockEntity(pcPos);pc.powered=true;pc.sync();
  var projector=(ProjectorEntity)l.getBlockEntity(projectorPos);
  var firstSpeaker=(SpeakerEntity)l.getBlockEntity(cable.north());var otherSpeaker=(SpeakerEntity)l.getBlockEntity(cable.south());
  var first=new net.neoforged.neoforge.common.util.FakePlayer(l,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"projector-audio-a"));
  var second=new net.neoforged.neoforge.common.util.FakePlayer(l,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"projector-audio-b"));
  first.setPos(firstSpeaker.getBlockPos().getCenter());second.setPos(otherSpeaker.getBlockPos().getCenter());
  long now=SharedPlayback.now();String fixture="https://example.invalid/synthetic-projector-audio.webm";
  try{
   MediaNetworks.flush(l);
   h.assertTrue(pc.id.equals(firstSpeaker.mediaComputerId)&&pc.id.equals(otherSpeaker.mediaComputerId),"Both emitting speakers discover the wired computer");
   projector.sharedVideo.source(fixture,now);projector.sync();MediaNetworks.flush(l);
   var stopped=SharedVideoNetwork.watchState(first,projector,1,now,8,Integer.MAX_VALUE);
   h.assertTrue(stopped.mode()==SharedPlayback.STOPPED&&projector.sharedVideo.mode()==SharedPlayback.STOPPED,"A listening WATCH cannot start a manually stopped film");
   projector.sharedVideo.command(SharedPlayback.PLAYING,0,now+1);projector.sync();MediaNetworks.flush(l);
   for(var speaker:List.of(firstSpeaker,otherSpeaker))h.assertTrue(projector.id.equals(speaker.mediaComputerId)&&projectorPos.equals(speaker.mediaComputer)&&"connected".equals(speaker.mediaState),"Each speaker binds the same exact playing projector");
   var a=SharedVideoNetwork.watchState(first,projector,2,now+2500,8,Integer.MAX_VALUE);
   var b=SharedVideoNetwork.watchState(second,projector,3,now+2500,8,Integer.MAX_VALUE);
   h.assertTrue(a.url().equals(fixture)&&b.url().equals(fixture)&&a.mode()==SharedPlayback.PLAYING&&b.mode()==SharedPlayback.PLAYING&&a.session().equals(b.session())&&a.position()==b.position(),"Two authorized listeners receive one projector timeline, not separate sessions");
   second.setPos(projectorPos.east(130).getCenter());
   h.assertTrue(SharedVideoNetwork.watchState(second,projector,4,now+2600,8,Integer.MAX_VALUE).url().isEmpty(),"Out-of-range viewer receives no playable address");
   second.setPos(otherSpeaker.getBlockPos().getCenter());
   l.removeBlock(cable,false);MediaNetworks.flush(l);
   h.assertTrue(firstSpeaker.mediaComputerId==null&&otherSpeaker.mediaComputerId==null,"Cut media cable withdraws both sound routes");
   h.assertTrue(SharedVideoNetwork.watchState(first,projector,5,now+2700,8,Integer.MAX_VALUE).url().isEmpty()&&SharedVideoNetwork.watchState(second,projector,6,now+2700,8,Integer.MAX_VALUE).url().isEmpty(),"Neither listener retains a playable lease after cut");
  }finally{
   SharedVideoNetwork.leaveWatch(first,projectorPos,projector.id);SharedVideoNetwork.leaveWatch(second,projectorPos,projector.id);
   projector.sharedVideo.clear(now+2800);projector.sync();
  }
  h.succeed();
 }
 @GameTest(template="test_empty",batch="projector_placement") public static void adjacentTilesInheritFacing(GameTestHelper h){var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,1));clear(l,p);tile(l,p);var player=new net.neoforged.neoforge.common.util.FakePlayer(l,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"screen-builder"));for(var direction:new Direction[]{Direction.EAST,Direction.WEST,Direction.UP,Direction.DOWN}){var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(p),direction,p,false);var context=new net.minecraft.world.item.context.BlockPlaceContext(player,net.minecraft.world.InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(CustomMusic.PROJECTION_SCREEN_ITEM.get()),hit);var state=CustomMusic.PROJECTION_SCREEN.get().getStateForPlacement(context);h.assertTrue(state.getValue(ProjectionScreenBlock.FACING)==Direction.NORTH,"Adjacent panel keeps normal on "+direction);}h.succeed();}
}
