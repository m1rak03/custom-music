package ru.custommusic.testing;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import java.util.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class SharedVideoGameTests {
 private static SharedVideoNetwork.Request request(DisplayEntity d,int action,String url,long position){var s=d.sharedVideo;return new SharedVideoNetwork.Request(d.getBlockPos(),d.id,s.session(),s.revision(),action,url,position,0);}
 @GameTest(template="test_empty",batch="shared_video_two_viewers") public static void twoScreensTwoViewersAndLateJoin(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));for(int x=-1;x<=1;x++)l.setBlockAndUpdate(p.east(x),x==0?CustomMusic.COMPUTER.get().defaultBlockState():CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(p.west(2),CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());l.setBlockAndUpdate(p.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());var a=(DisplayEntity)l.getBlockEntity(p.west(2));var b=(DisplayEntity)l.getBlockEntity(p.east(2));var c=(ComputerEntity)l.getBlockEntity(p);
  var owner=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"shared-owner"));var viewer=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"shared-viewer"));owner.setPos(p.getCenter());viewer.setPos(p.getCenter());c.owner=a.owner=b.owner=owner.getUUID();c.powered=true;for(var access:new DeviceAccess[]{c.access,a.access,b.access})access.toggle(DeviceAccess.Right.VIEW);MediaNetworks.flush(l);h.assertTrue(SharedVideoNetwork.canWatch(owner,a)&&SharedVideoNetwork.canWatch(viewer,b),"Two viewers authorized on both independent endpoints");c.access.toggle(DeviceAccess.Right.VIEW);h.assertTrue(SharedVideoNetwork.canWatch(viewer,a)&&SharedVideoNetwork.canWatch(viewer,b),"Public cinema display VIEW must not depend on private computer VIEW");long now=SharedPlayback.now();
  owner.containerMenu=new DisplayMenu(1,owner.getInventory(),a.getBlockPos());h.assertTrue(SharedVideoNetwork.apply(owner,a,request(a,1,"https://example.org/a.mp4",0),now).isEmpty(),"First URL configured");h.assertTrue(SharedVideoNetwork.apply(owner,a,request(a,2,"",0),now).isEmpty(),"First plays");
  h.assertTrue(SharedVideoNetwork.apply(owner,a,request(a,SharedVideoNetwork.SET_LOOP,"",1),now).isEmpty(),"Enable shared loop");
  h.assertTrue(SharedVideoNetwork.apply(owner,a,request(a,SharedVideoNetwork.SET_MUTED,"",1),now).isEmpty(),"Mute shared cinema");
  var guestView=SharedVideoNetwork.snapshot(viewer,a,0,"",now);
  h.assertTrue(guestView.loop()&&guestView.muted(),"Guest sees shared loop and mute");
  owner.containerMenu=new ProjectorMenu(2,owner.getInventory(),b.getBlockPos());h.assertTrue(SharedVideoNetwork.apply(owner,b,request(b,1,"https://example.org/b.mp4",0),now).isEmpty(),"Second URL configured");h.assertTrue(SharedVideoNetwork.apply(owner,b,request(b,2,"",0),now).isEmpty(),"Second plays");
  var a1=SharedVideoNetwork.snapshot(owner,a,0,"",now+5000);var a2=SharedVideoNetwork.snapshot(viewer,a,0,"",now+5000);var b1=SharedVideoNetwork.snapshot(owner,b,0,"",now+5000);var b2=SharedVideoNetwork.snapshot(viewer,b,0,"",now+5000);h.assertTrue(a1.url().equals(a2.url())&&a1.position()==a2.position()&&b1.url().equals(b2.url())&&b1.position()==b2.position(),"Both viewers get matching per-screen snapshots");h.assertTrue(!a1.session().equals(b1.session())&&!a1.url().equals(b1.url())&&a2.position()==5000,"Independent content and late viewer joins current moment");
  viewer.containerMenu=new DisplayMenu(3,viewer.getInventory(),a.getBlockPos());h.assertTrue(a.allowed(viewer)&&a.canSettings(viewer),"Guest can control collaborative screen without ACL toggles");
  owner.containerMenu=new DisplayMenu(4,owner.getInventory(),a.getBlockPos());var old=request(a,3,"",0);h.assertTrue(SharedVideoNetwork.apply(owner,a,old,now+6000).isEmpty(),"Pause first");h.assertTrue(SharedVideoNetwork.apply(owner,a,old,now+6000).equals("stale"),"Replayed revision rejected");SharedVideoNetwork.apply(owner,a,request(a,5,"",7_200_000),now+6000);h.assertTrue(a.sharedVideo.position(now+10_000)==7_200_000&&b.sharedVideo.position(now+10_000)==10_000,"Seek/pause on first leaves second running");SharedVideoNetwork.apply(owner,a,request(a,4,"",0),now+10_000);h.assertTrue(a.sharedVideo.mode()==0&&a.sharedVideo.position(now+10_000)==0&&b.sharedVideo.mode()==1,"Stop is independent");
  l.getChunkAt(b.getBlockPos()).setUnsaved(false);SharedVideoNetwork.checkpoint(l);h.assertTrue(l.getChunkAt(b.getBlockPos()).isUnsaved(),"Playing timeline is checkpointed without viewers or block update packets");
  var clone=new DisplayEntity(a.getBlockPos(),a.getBlockState());clone.loadWithComponents(a.saveWithoutMetadata(l.registryAccess()),l.registryAccess());h.assertTrue(clone.sharedVideo.session().equals(a.sharedVideo.session())&&clone.sharedVideo.url().equals(a.sharedVideo.url())&&clone.sharedVideo.loop()&&clone.sharedVideo.muted(),"Shared settings persist");h.assertTrue(!a.getUpdateTag(l.registryAccess()).contains("SharedVideo"),"URL is distributed through authorized snapshots, not tracking NBT");
  c.powered=false;h.assertTrue(!SharedVideoNetwork.canWatch(viewer,b),"Power loss removes signal");
  var lost=SharedVideoNetwork.snapshot(viewer,b,0,"",now+11_000);h.assertTrue(lost.url().isEmpty()&&lost.error().equals("signal"),"Unauthorized viewers cannot retain a playable URL");
  c.powered=true;b.access.toggle(DeviceAccess.Right.VIEW);h.assertTrue(SharedVideoNetwork.canWatch(viewer,b),"Old ACL switches cannot revoke shared use");
  var revoked=SharedVideoNetwork.snapshot(viewer,b,0,"",now+11_000);h.assertTrue(!revoked.url().isEmpty(),"Public video remains available after legacy ACL toggle");h.succeed();
 }
}
