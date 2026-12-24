package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class CinemaTicketRpcGameTests{
 private static FakePlayer actor(GameTestHelper h,BlockPos at,String n){var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),n));p.setPos(at.getCenter());return p;}
 private static CinemaControllerMenu menu(FakePlayer p,BlockPos at){var m=new CinemaControllerMenu(5,p.getInventory(),at);p.containerMenu=m;return m;}
 private static SharedVideoNetwork.Request request(DisplayEntity d,int action,String data){return new SharedVideoNetwork.Request(d.getBlockPos(),d.id,d.sharedVideo.session(),d.sharedVideo.revision(),action,data,0,0);}
 @GameTest(template="test_empty",batch="cinema_ticket_rpc") public static void directVideoPayloadCannotBypassRestrictedConsole(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,2));l.setBlockAndUpdate(at,CustomMusic.CINEMA.get().defaultBlockState());l.setBlockAndUpdate(at.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());l.setBlockAndUpdate(at.east(3),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(4),CustomMusic.COMPUTER.get().defaultBlockState());
  var c=(CinemaControllerEntity)l.getBlockEntity(at);var d=(DisplayEntity)l.getBlockEntity(at.east(2));var pc=(ComputerEntity)l.getBlockEntity(at.east(4));var owner=actor(h,at,"owner");var guest=actor(h,at,"outside");var host=actor(h,at,"host");var om=menu(owner,at);var gm=menu(guest,at);var hm=menu(host,at);c.owner=owner.getUUID();pc.powered=true;
  // Opaque unbacked identifier; no real asset, bytes, stream, browser or audio.
  d.sharedVideo.source("storage:"+UUID.randomUUID(),SharedPlayback.now());d.sharedActive=true;MediaNetworks.changed(l,at);MediaNetworks.flush(l);
  h.assertTrue(om.clickMenuButton(owner,0)&&om.clickMenuButton(owner,50),"Owner prepares restricted console");
  long rev=d.sharedVideo.revision();
  h.assertTrue(!SharedVideoNetwork.apply(guest,d,request(d,SharedVideoNetwork.PLAY,""),SharedPlayback.now()).isEmpty()&&d.sharedVideo.revision()==rev,"Direct guest PLAY cannot bypass ticket gate");
  h.assertTrue(!SharedVideoNetwork.apply(guest,d,request(d,SharedVideoNetwork.SOURCE,"storage:"+UUID.randomUUID()),SharedPlayback.now()).isEmpty()&&d.sharedVideo.revision()==rev,"Direct guest SOURCE forbidden");
  h.assertTrue(hm.clickMenuButton(host,51)&&om.clickMenuButton(owner,52)&&om.clickMenuButton(owner,54)&&hm.clickMenuButton(host,51),"Explicit host ticket");
  h.assertTrue(!SharedVideoNetwork.apply(host,d,request(d,SharedVideoNetwork.CLEAR,""),SharedPlayback.now()).isEmpty()&&d.sharedVideo.revision()==rev,"Host cannot bypass controls to clear the source");
  SharedVideoNetwork.handle(host,request(d,SharedVideoNetwork.PLAY,""));
  h.assertTrue(d.sharedVideo.revision()==rev&&!c.running,"External media payload cannot bypass the cinema button state machine even for host");
  h.assertTrue(hm.clickMenuButton(host,1)&&c.running&&d.sharedVideo.mode()==SharedPlayback.PLAYING,"Authorized normal Host button starts");
  SharedVideoNetwork.handle(guest,request(d,SharedVideoNetwork.STOP,""));
  h.assertTrue(c.running&&d.sharedVideo.mode()==SharedPlayback.PLAYING,"Guest packet cannot stop cinema");
  h.assertTrue(om.clickMenuButton(owner,2)&&!c.running&&d.sharedVideo.mode()==SharedPlayback.STOPPED,"Owner button still works");h.succeed();
 }
}
