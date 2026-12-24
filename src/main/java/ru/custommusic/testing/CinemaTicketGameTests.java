package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class CinemaTicketGameTests{
 private record Rig(CinemaControllerEntity c,FakePlayer owner,CinemaControllerMenu admin,FakePlayer guest,CinemaControllerMenu guestMenu,FakePlayer visitor,CinemaControllerMenu visitorMenu,BlockPos pos){}
 private static FakePlayer actor(GameTestHelper h,BlockPos at,String name){var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),name));p.setPos(at.getCenter());return p;}
 private static CinemaControllerMenu menu(FakePlayer p,BlockPos at){var m=new CinemaControllerMenu(2,p.getInventory(),at);p.containerMenu=m;return m;}
 private static Rig rig(GameTestHelper h){var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,2));l.setBlockAndUpdate(at,CustomMusic.CINEMA.get().defaultBlockState());var c=(CinemaControllerEntity)l.getBlockEntity(at);var owner=actor(h,at,"owner");c.owner=owner.getUUID();var g=actor(h,at,"requester");var v=actor(h,at,"visitor");return new Rig(c,owner,menu(owner,at),g,menu(g,at),v,menu(v,at),at);}
 private static ItemStack paper(FakePlayer p){for(int i=0;i<p.getInventory().getContainerSize();i++)if(p.getInventory().getItem(i).is(Items.PAPER))return p.getInventory().getItem(i);return ItemStack.EMPTY;}
 @GameTest(template="test_empty",batch="cinema_ticket") public static void realPersonalTicketMustBeIssuedClaimedAndLive(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();var ctx=l.registryAccess();
  h.assertTrue(r.guestMenu.clickMenuButton(r.guest,4),"Existing collaborative mode unchanged by default");
  h.assertTrue(r.admin.clickMenuButton(r.owner,50)&&!r.guestMenu.clickMenuButton(r.guest,4),"Owner enables restriction; old menu cannot bypass");
  h.assertTrue(r.guestMenu.clickMenuButton(r.guest,51)&&r.admin.clickMenuButton(r.owner,52)&&r.admin.clickMenuButton(r.owner,53),"Request and owner grant guest ticket");
  h.assertTrue(paper(r.guest).isEmpty()&&!r.guestMenu.clickMenuButton(r.guest,4),"Approval is not automatic insertion or host access");
  h.assertTrue(r.guestMenu.clickMenuButton(r.guest,51)&&!paper(r.guest).isEmpty()&&r.guestMenu.clickMenuButton(r.guest,30),"Real paper ticket grants read-only previews");
  h.assertTrue(!r.guestMenu.clickMenuButton(r.guest,1)&&!r.guestMenu.clickMenuButton(r.guest,2)&&!r.guestMenu.clickMenuButton(r.guest,4)&&!r.guestMenu.clickMenuButton(r.guest,35)&&!r.guestMenu.clickMenuButton(r.guest,36),"Guest cannot command lights, settings or playback");
  r.visitor.getInventory().add(paper(r.guest).copy());h.assertTrue(!r.visitorMenu.clickMenuButton(r.visitor,30),"Transferred ticket cannot be reused");
  var saved=r.c.saveWithoutMetadata(ctx);h.assertTrue(saved.contains("CinemaTickets")&&!r.c.getUpdateTag(ctx).contains("CinemaTickets"),"Private grants persist but never enter tracking updates");
  r.c.loadWithComponents(saved,ctx);h.assertTrue(r.guestMenu.clickMenuButton(r.guest,30),"Ticket valid after save/reload");
  var portable=saved.copy();r.c.removeComponentsFromTag(portable);h.assertTrue(!portable.contains("CinemaTickets"),"Moving controller cannot clone tickets");
  h.assertTrue(r.admin.clickMenuButton(r.owner,52)&&r.admin.clickMenuButton(r.owner,55)&&!r.guestMenu.clickMenuButton(r.guest,30),"Revocation invalidates the held real ticket immediately without reopening menus");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="cinema_host") public static void delegatedHostCannotManageTicketsBindOrUseStaleMenus(GameTestHelper h){
  var r=rig(h);var ctx=h.getLevel().registryAccess();
  h.assertTrue(r.admin.clickMenuButton(r.owner,50)&&r.guestMenu.clickMenuButton(r.guest,51)&&r.admin.clickMenuButton(r.owner,52)&&r.admin.clickMenuButton(r.owner,54)&&r.guestMenu.clickMenuButton(r.guest,51),"Owner explicitly grants host");
  int light=r.c.showLight;h.assertTrue(r.guestMenu.clickMenuButton(r.guest,4)&&r.c.showLight==light+1,"Real host controls only existing light settings");
  h.assertTrue(!r.guestMenu.clickMenuButton(r.guest,0)&&!r.guestMenu.clickMenuButton(r.guest,35)&&!r.guestMenu.clickMenuButton(r.guest,50)&&!r.guestMenu.clickMenuButton(r.guest,52)&&!r.guestMenu.clickMenuButton(r.guest,40),"Host cannot rebind, own presets, manage invites or owner schedule");
  var old=r.guestMenu;var current=menu(r.guest,r.pos);h.assertTrue(!old.clickMenuButton(r.guest,4)&&current.clickMenuButton(r.guest,4),"Only current menu can control block");
  r.guest.setPos(r.pos.getCenter().add(10,0,0));h.assertTrue(!current.clickMenuButton(r.guest,4),"Host must remain in range");r.guest.setPos(r.pos.getCenter());
  var before=r.c.showLight;var saved=r.c.saveWithoutMetadata(ctx);r.c.id=UUID.randomUUID();h.assertTrue(!current.clickMenuButton(r.guest,4)&&r.c.showLight==before,"Stale placement cannot be controlled");
  var replacement=menu(r.guest,r.pos);r.c.loadWithComponents(saved,ctx);h.assertTrue(!replacement.clickMenuButton(r.guest,4),"Loading original placement does not authenticate replacement menu");h.succeed();
 }
 @GameTest(template="test_empty",batch="cinema_host_show") public static void hostStartStopRequiresLivePhysicalTicket(GameTestHelper h){
  var r=rig(h);var l=h.getLevel();var at=r.pos;
  l.setBlockAndUpdate(at.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());l.setBlockAndUpdate(at.east(3),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(4),CustomMusic.COMPUTER.get().defaultBlockState());
  var pc=(ComputerEntity)l.getBlockEntity(at.east(4));var d=(DisplayEntity)l.getBlockEntity(at.east(2));pc.powered=true;
  // Purely opaque, unresolvable storage identifier. No local media, URL, decoder or network stream.
  d.sharedVideo.source("storage:"+UUID.randomUUID(),SharedPlayback.now());d.sharedActive=true;
  ru.custommusic.network.MediaNetworks.changed(l,at);ru.custommusic.network.MediaNetworks.flush(l);
  h.assertTrue(r.admin.clickMenuButton(r.owner,0)&&r.admin.clickMenuButton(r.owner,50)&&r.guestMenu.clickMenuButton(r.guest,51)&&r.admin.clickMenuButton(r.owner,52)&&r.admin.clickMenuButton(r.owner,54),"Prepared wired private controller and delegated host");
  h.assertTrue(!r.guestMenu.clickMenuButton(r.guest,1)&&!r.visitorMenu.clickMenuButton(r.visitor,1)&&r.guestMenu.clickMenuButton(r.guest,51),"No play before claiming ticket");
  h.assertTrue(r.guestMenu.clickMenuButton(r.guest,1)&&r.c.running&&d.sharedVideo.mode()==SharedPlayback.PLAYING,"Host actually commands authorized show");
  h.assertTrue(!r.visitorMenu.clickMenuButton(r.visitor,2)&&r.c.running,"Visitor cannot stop through restricted controller");
  var item=paper(r.guest).copy();paper(r.guest).setCount(0);h.assertTrue(!r.guestMenu.clickMenuButton(r.guest,2)&&r.c.running,"Removing ticket immediately disables authority");
  r.guest.getInventory().add(item);h.assertTrue(r.guestMenu.clickMenuButton(r.guest,2)&&!r.c.running&&d.sharedVideo.mode()==SharedPlayback.STOPPED,"Legitimate ticket allows real stop");
  var ownerBefore=r.c.owner;r.c.owner=UUID.randomUUID();h.assertTrue(!r.guestMenu.clickMenuButton(r.guest,1),"Changed placement owner invalidates previous delegation");r.c.owner=ownerBefore;
  h.succeed();
 }
 @GameTest(template="test_empty",batch="cinema_invite_receipts") public static void newRequestAndNewAccessModeInvalidateReceipts(GameTestHelper h){
  var r=rig(h);var ctx=h.getLevel().registryAccess();
  h.assertTrue(r.admin.clickMenuButton(r.owner,50)&&r.guestMenu.clickMenuButton(r.guest,51)&&r.admin.clickMenuButton(r.owner,52),"Owner reviews one request");
  h.assertTrue(r.guestMenu.clickMenuButton(r.guest,56)&&r.guestMenu.clickMenuButton(r.guest,51),"Requester cancels and creates new receipt");
  h.assertTrue(!r.admin.clickMenuButton(r.owner,54)&&r.admin.clickMenuButton(r.owner,52)&&r.admin.clickMenuButton(r.owner,54)&&r.guestMenu.clickMenuButton(r.guest,51),"Stale selection cannot grant a replacement request");
  h.assertTrue(r.admin.clickMenuButton(r.owner,50)&&r.admin.clickMenuButton(r.owner,50)&&!r.guestMenu.clickMenuButton(r.guest,4),"Re-enabling is a fresh admission book; stale ticket is invalid");
  var nbt=r.c.saveWithoutMetadata(ctx);var malformed=nbt.getCompound("CinemaTickets");malformed.putInt("Schema",999);r.c.loadWithComponents(nbt,ctx);
  h.assertTrue(!r.guestMenu.clickMenuButton(r.guest,4)&&r.c.saveWithoutMetadata(ctx).getCompound("CinemaTickets").equals(malformed),"Unknown schema stays locked and is preserved without destructive migration");h.succeed();
 }
}
