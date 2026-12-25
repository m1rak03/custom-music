package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.*;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.media.MediaCatalog;
import ru.custommusic.network.MediaNetworks;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class CinemaMirrorGameTests{
 private record Rig(CinemaControllerEntity c,DisplayEntity leader,DisplayEntity a,DisplayEntity b,FakePlayer owner,FakePlayer viewer,FakePlayer guest,CinemaControllerMenu menu,Map<UUID,MediaCatalog.Entry> catalog,UUID asset,BlockPos pos){}
 private static FakePlayer actor(GameTestHelper h,BlockPos at,String n){var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),n));p.setPos(at.getCenter());return p;}
 private static Rig rig(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,2));l.setBlockAndUpdate(at,CustomMusic.CINEMA.get().defaultBlockState());l.setBlockAndUpdate(at.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());l.setBlockAndUpdate(at.east(3),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(4),CustomMusic.COMPUTER.get().defaultBlockState());
  l.setBlockAndUpdate(at.east(3).north(),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());l.setBlockAndUpdate(at.east(3).south(),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  var c=(CinemaControllerEntity)l.getBlockEntity(at);var main=(DisplayEntity)l.getBlockEntity(at.east(2));var a=(DisplayEntity)l.getBlockEntity(at.east(3).north());var b=(DisplayEntity)l.getBlockEntity(at.east(3).south());var pc=(ComputerEntity)l.getBlockEntity(at.east(4));
  var owner=actor(h,at,"mirror-owner");var viewer=actor(h,at,"library-viewer");var guest=actor(h,at,"denied-viewer");
  c.owner=main.owner=a.owner=b.owner=pc.owner=owner.getUUID();pc.powered=true;
  var m=new CinemaControllerMenu(5,owner.getInventory(),at);owner.containerMenu=m;MediaNetworks.changed(l,at);MediaNetworks.flush(l);for(int i=0;i<3&&c.target()!=main;i++)m.clickMenuButton(owner,0);
  h.assertTrue(c.target()==main,"Main bound projector");
  var asset=UUID.randomUUID();
  // Metadata-only catalog supplied to the trusted in-process policy: the placeholder path is never opened.
  var cat=Map.of(asset,new MediaCatalog.Entry(asset,"Synthetic metadata only",Path.of("nonexistent-cinema-test.mp4"),false,Set.of(owner.getUUID(),viewer.getUUID()),0));
  main.sharedVideo.source("library:"+asset,1000);main.sharedVideo.command(SharedPlayback.PLAYING,2000,1000);main.sharedActive=true;
  return new Rig(c,main,a,b,owner,viewer,guest,m,cat,asset,at);
 }
 @GameTest(template="test_empty",batch="silent_cinema_sources") public static void silentFollowersCannotBecomeSpeakerSources(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();var anchor=r.pos.east(4);var pc=(ComputerEntity)l.getBlockEntity(anchor);
  var output=r.pos.east(1).south();l.setBlockAndUpdate(output,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  var speaker=(SpeakerEntity)l.getBlockEntity(output);
  MediaNetworks.flush(l);h.assertTrue(CinemaMirrors.enable(r.c,r.owner,r.catalog),"Two real wired silent follower surfaces");
  h.assertTrue(r.a.isCinemaMirror()&&r.a.hasSharedVideo()&&r.b.isCinemaMirror(),"Mirrors remain available to the visual presentation");
  var player=new net.minecraft.server.level.ServerPlayer(l.getServer(),l,r.owner.getGameProfile(),net.minecraft.server.level.ClientInformation.createDefault()){
   @Override public boolean hasDisconnected(){return false;}
   @Override public void displayClientMessage(net.minecraft.network.chat.Component msg,boolean overlay){}
  };
  player.setPos(anchor.getCenter());player.containerMenu=new ComputerMenu(73,player.getInventory(),anchor);
  var query=VirtualSwitchNetwork.execute(player,new VirtualSwitchNetwork.Request(anchor,pc.id,73,1,VirtualSwitchNetwork.Operation.QUERY,0,0));
  var delta=output.subtract(anchor);
  int handle=query.nodes().stream().filter(n->n.x()==delta.getX()&&n.y()==delta.getY()&&n.z()==delta.getZ()).findFirst().orElseThrow().handle();
  var sources=VirtualSwitchNetwork.execute(player,new VirtualSwitchNetwork.Request(anchor,pc.id,73,2,VirtualSwitchNetwork.Operation.RECEIVER,query.token(),handle));
  var offered=sources.nodes().stream().map(n->anchor.offset(n.x(),n.y(),n.z())).toList();
  h.assertTrue(offered.contains(r.leader.getBlockPos())&&!offered.contains(r.a.getBlockPos())&&!offered.contains(r.b.getBlockPos()),"Only the real source, not a silent follower, is offered for switching");
  speaker.mediaPreferred=false;speaker.preferredMedia=null;speaker.rememberedRoute=null;MediaNetworks.changed(l,output);MediaNetworks.flush(l);
  h.assertTrue(r.leader.id.equals(speaker.mediaComputerId),"Automatic video-speaker routing ignores both muted follower displays");
  MediaNetworks.selectSpeaker(speaker,r.a,player.getUUID());
  h.assertTrue(speaker.preferredMedia==null&&r.leader.id.equals(speaker.mediaComputerId),"A direct preference request must also reject the silent mirror without a write");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="cinema_mirrors") public static void twoPhysicalSurfacesShareAuthorizedCanonicalTime(GameTestHelper h){
  var r=rig(h);var ctx=h.getLevel().registryAccess();long original=r.a.sharedVideo.revision();
  h.assertTrue(!r.menu.clickMenuButton(r.owner,60),"Live menu refuses source without an enabled real local catalogue");
  h.assertTrue(CinemaMirrors.enable(r.c,r.owner,r.catalog)&&CinemaMirrors.active(r.a)&&CinemaMirrors.active(r.b),"Owner explicitly links two actual wired, idle screens");
  var a=CinemaMirrors.sample(r.a,r.viewer,r.catalog,3500);var b=CinemaMirrors.sample(r.b,r.viewer,r.catalog,3500);
  h.assertTrue(a!=null&&b!=null&&a.session().equals(r.leader.sharedVideo.session())&&b.session().equals(a.session())&&a.position()==4500&&b.position()==4500&&a.mode()==SharedPlayback.PLAYING&&b.mode()==a.mode(),"Same canonical UUID and exact sampled server playhead for both surfaces");
  h.assertTrue(a.muted()&&b.muted()&&a.revision()>original&&!r.a.sharedVideo.configured()&&!r.b.sharedVideo.configured(),"Mirrors stay silent and do not clone a configured playback queue/source");
  h.assertTrue(CinemaMirrors.sample(r.a,r.guest,r.catalog,3500)==null,"Existing private library ACL stays enforced per viewer");
  h.assertTrue(r.a.getUpdateTag(ctx).getBoolean("CinemaMirror")&&!r.a.saveWithoutMetadata(ctx).contains("CinemaMirror")&&r.c.getUpdateTag(ctx).getInt("CinemaMirrorCount")==2,"Only transient flags and count, not media or authority, appear in tracking");
  r.leader.sharedVideo.command(SharedPlayback.PAUSED,1111,4000);var paused=CinemaMirrors.sample(r.a,r.viewer,r.catalog,8000);
  h.assertTrue(paused.mode()==SharedPlayback.PAUSED&&paused.position()==1111&&paused.revision()>a.revision(),"Pause/seek use one timeline with monotonic surface revision");
  r.leader.sharedVideo.command(SharedPlayback.PLAYING,900,8000);var seek=CinemaMirrors.sample(r.b,r.viewer,r.catalog,8200);h.assertTrue(seek.position()==1100&&seek.session().equals(a.session()),"Resumed playhead correct");
  h.assertTrue(r.menu.clickMenuButton(r.owner,61)&&!CinemaMirrors.active(r.a)&&!CinemaMirrors.active(r.b)&&r.a.sharedVideo.revision()>paused.revision(),"Explicit unlink clears surfaces with new transport generation");h.succeed();
 }
 @GameTest(template="test_empty",batch="cinema_mirror_stale") public static void staleRoutesSourcesAndPermissionsNeverRetarget(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();r.b.owner=r.guest.getUUID();
  var gm=new CinemaControllerMenu(7,r.guest.getInventory(),r.pos);r.guest.containerMenu=gm;
  h.assertTrue(!CinemaMirrors.enable(r.c,r.guest,r.catalog),"Non-owner cannot link");
  h.assertTrue(CinemaMirrors.enable(r.c,r.owner,r.catalog)&&CinemaMirrors.active(r.a)&&!CinemaMirrors.active(r.b),"Different-owner output is not touched");
  h.assertTrue(!gm.clickMenuButton(r.guest,61),"Other player cannot unlink owner's group");
  h.assertTrue(CinemaMirrors.sample(r.a,r.viewer,Map.of(),3500)==null,"Catalog revocation removes state");
  r.leader.sharedVideo.source("library:"+r.asset,4000);
  h.assertTrue(CinemaMirrors.sample(r.a,r.viewer,r.catalog,4100)==null,"Even same asset in a fresh session cannot inherit mirroring");
  CinemaMirrors.maintain(r.c,r.catalog);h.assertTrue(!CinemaMirrors.active(r.a),"Invalid session removed");
  h.assertTrue(CinemaMirrors.enable(r.c,r.owner,r.catalog),"Explicit re-link of new session");
  var old=r.a.getBlockPos();l.setBlockAndUpdate(old,Blocks.AIR.defaultBlockState());l.setBlockAndUpdate(old,CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  var replacement=(DisplayEntity)l.getBlockEntity(old);h.assertTrue(!CinemaMirrors.active(replacement)&&CinemaMirrors.sample(replacement,r.viewer,r.catalog,4200)==null,"Replacement never inherits group");
  CinemaMirrors.maintain(r.c,r.catalog);h.assertTrue(r.c.getUpdateTag(l.registryAccess()).getInt("CinemaMirrorCount")==0,"Last unavailable linked surface removes group");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="cinema_mirror_wire") public static void droppedWireAndNonLibrarySourceFailClosed(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();
  r.leader.sharedVideo.source("storage:"+UUID.randomUUID(),1000);h.assertTrue(!CinemaMirrors.enable(r.c,r.owner,r.catalog),"Unverified storage reference is not mirrored");
  r.leader.sharedVideo.source("library:"+r.asset,1000);h.assertTrue(CinemaMirrors.enable(r.c,r.owner,r.catalog),"Authorized registered local source");
  l.setBlockAndUpdate(r.pos.east(3),Blocks.AIR.defaultBlockState());
  h.assertTrue(CinemaMirrors.sample(r.a,r.viewer,r.catalog,1200)==null&&CinemaMirrors.sample(r.b,r.viewer,r.catalog,1200)==null,"Physical break invalid immediately even before normal route flush");
  CinemaMirrors.maintain(r.c,r.catalog);h.assertTrue(!CinemaMirrors.active(r.a)&&!CinemaMirrors.active(r.b)&&!r.a.sharedVideo.configured(),"Broken group detached without altering or fetching media");h.succeed();
 }
}
