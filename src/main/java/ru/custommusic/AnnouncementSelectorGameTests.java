package ru.custommusic;
import java.util.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import ru.custommusic.network.MediaNetworks;
import ru.custommusic.AnnouncementSelectionNetwork.*;
import static ru.custommusic.AnnouncementSelectionNetwork.*;

/** Ordinary authorized server menu, two named groups and silent block-state fixtures. No player/audio/HTTP client. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class AnnouncementSelectorGameTests{
 private static class Actor extends ServerPlayer {
  Actor(ServerLevel l){this(l,UUID.randomUUID());}
  Actor(ServerLevel l,UUID id){super(l.getServer(),l,new GameProfile(id,"ZoneListener"),ClientInformation.createDefault());}
  @Override public boolean hasDisconnected(){return false;}
  @Override public void displayClientMessage(net.minecraft.network.chat.Component m,boolean overlay){}
 }
 private record Rig(Actor p,ComputerMenu menu,ComputerEntity pc,SpeakerEntity a,SpeakerEntity b,NamedOutputGroups.Ledger ledger){
  Reply send(int action,long token,int mask,int source){return AnnouncementSelectionNetwork.apply(p,new Request(menu.pos,pc.id,menu.containerId,7,token,action,mask,source));}
  Reply query(){return send(QUERY,0,0,-1);}
 }
 private static Rig setup(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,1,2));l.setBlockAndUpdate(at,CustomMusic.COMPUTER.get().defaultBlockState());l.setBlockAndUpdate(at.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());l.setBlockAndUpdate(at.east().north(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  var pc=(ComputerEntity)l.getBlockEntity(at);var a=(SpeakerEntity)l.getBlockEntity(at.east(2));var b=(SpeakerEntity)l.getBlockEntity(at.east().north());var p=new Actor(l);p.setPos(at.getCenter());pc.owner=p.getUUID();pc.powered=pc.presenting=true;
  var m=new ComputerMenu(45,p.getInventory(),at);p.containerMenu=m;MediaNetworks.changed(l,at);MediaNetworks.flush(l);MediaNetworks.selectSpeaker(a,pc,p.getUUID());MediaNetworks.selectSpeaker(b,pc,p.getUUID());
  String dim=l.dimension().location().toString();var left=new NamedOutputGroups.Member(dim,a.getBlockPos().asLong(),a.placedOutputId(),NamedOutputGroups.Kind.SPEAKER);var right=new NamedOutputGroups.Member(dim,b.getBlockPos().asLong(),b.placedOutputId(),NamedOutputGroups.Kind.SPEAKER);
  var missing=new NamedOutputGroups.Member(dim,at.east(1000).asLong(),UUID.randomUUID(),NamedOutputGroups.Kind.SPEAKER);
  var ledger=new NamedOutputGroups.Ledger(1,List.of(new NamedOutputGroups.Group(UUID.randomUUID(),"Main",List.of(left,right)),new NamedOutputGroups.Group(UUID.randomUUID(),"Rear",List.of(right,missing))));NamedOutputGroupStore.write(p,ledger);return new Rig(p,m,pc,a,b,ledger);
 }
 @GameTest(template="test_empty",batch="announcement_select_one") public static void realZonesPreviewAndConfirmOnlyLocalOperator(GameTestHelper h){
  var r=setup(h);var page=r.query();h.assertTrue(page!=null&&page.phase()==PICK&&page.groups().equals(List.of("Main","Rear"))&&page.sources().size()==1,"Bounded snapshot of two actual groups and one already-active route");
  var preview=r.send(PREVIEW,page.token(),3,0);h.assertTrue(preview.phase()==REVIEW&&preview.speakers().size()==2&&preview.excluded()==1&&!AnnouncementDuckingNetwork.activeScoped(r.p,r.menu),"Deduplicated preview; no lease, missing location never returned");
  var other=new Actor(h.getLevel());other.setPos(r.menu.pos.getCenter());var om=new ComputerMenu(45,other.getInventory(),r.menu.pos);other.containerMenu=om;
  var ok=r.send(CONFIRM,preview.token(),0,-1);h.assertTrue(ok.phase()==ACTIVE&&AnnouncementDuckingNetwork.activeScoped(r.p,r.menu)&&!AnnouncementDuckingNetwork.activeScoped(other,om)&&r.a.volumePercent==100&&r.b.volumePercent==100,"Real operator-only lease; untouched world gains");
  var stop=r.send(STOP,ok.token(),0,-1);h.assertTrue(stop.phase()==ENDED&&!AnnouncementDuckingNetwork.activeScoped(r.p,r.menu)&&r.pc.presenting,"Stopping leaves the presentation untouched");h.succeed();
 }
 @GameTest(template="test_empty",batch="announcement_select_stale") public static void staleGroupsAndPowerFailClosed(GameTestHelper h){
  var r=setup(h);var page=r.query();var prev=r.send(PREVIEW,page.token(),1,0);h.assertTrue(prev.phase()==REVIEW,"Prepared real group");var g=r.ledger.groups().getFirst();NamedOutputGroupStore.write(r.p,r.ledger.replace(g,new NamedOutputGroups.Group(g.id(),"Changed",g.members())));
  h.assertTrue(r.send(CONFIRM,prev.token(),0,-1).phase()==DENIED&&!AnnouncementDuckingNetwork.activeScoped(r.p,r.menu),"Cannot confirm a changed group");page=r.query();prev=r.send(PREVIEW,page.token(),1,0);
  r.pc.command(27);h.assertTrue(r.send(CONFIRM,prev.token(),0,-1).phase()==DENIED&&r.query().sources().isEmpty()&&!r.pc.presenting,"Inactive source disappears and is never restarted");h.succeed();
 }
 @GameTest(template="test_empty",batch="announcement_select_replay") public static void actorOrReusedTokenCannotTriggerNewLease(GameTestHelper h){
  var r=setup(h);var p=r.query();var prepared=r.send(PREVIEW,p.token(),3,0);h.assertTrue(prepared.phase()==REVIEW,"Valid preview");
  h.assertTrue(r.send(CONFIRM,p.token(),0,-1).phase()==DENIED&&!AnnouncementDuckingNetwork.activeScoped(r.p,r.menu),"Stale selection token cannot confirm");
  var p2=r.query();prepared=r.send(PREVIEW,p2.token(),3,0);r.p.containerMenu=r.p.inventoryMenu;h.assertTrue(r.send(CONFIRM,prepared.token(),0,-1)==null&&!AnnouncementDuckingNetwork.activeScoped(r.p,r.menu),"Stale menu cannot start a mix");h.succeed();
 }
 private static Actor visitor(Rig r,GameTestHelper h){var a=new Actor(h.getLevel());a.setPos(r.menu.pos.getCenter());return a;}
 private static Reply publish(Rig r,GameTestHelper h){
  var query=r.query();var prev=r.send(PREVIEW,query.token(),3,0);
  h.assertTrue(prev.phase()==REVIEW&&prev.speakers().size()==2,"Preview exactly two real named-zone speakers");
  var ok=r.send(CONFIRM_SHARED,prev.token(),0,-1);
  h.assertTrue(ok.phase()==SHARED&&ok.listeners()==0,"Owner explicitly publishes, no audience without personal consent");
  return ok;
 }
 private static AnnouncementAudienceNetwork.Reply query(Actor p,long n){return AnnouncementAudienceNetwork.apply(p,AnnouncementAudienceNetwork.Request.query(n));}
 private static boolean join(Actor p,long n,UUID token){return AnnouncementAudienceNetwork.apply(p,AnnouncementAudienceNetwork.Request.join(n,token)).state()==AnnouncementAudienceNetwork.LISTENING;}
 private static void stop(Rig r){AnnouncementDuckingNetwork.stopScoped(r.p,r.menu);}
 @GameTest(template="test_empty",batch="announcement_audience_two") public static void twoConsentingPlayersGetIndependentServerMembershipAndLeave(GameTestHelper h){
  var r=setup(h);publish(r,h);var alice=visitor(r,h);var bob=visitor(r,h);var silent=visitor(r,h);
  h.assertTrue(!AnnouncementAudienceNetwork.listening(alice)&&!AnnouncementAudienceNetwork.listening(bob)&&!AnnouncementAudienceNetwork.listening(silent),"Default everyone opts out");
  var a=query(alice,1);var b=query(bob,1);h.assertTrue(a.offers().size()==1&&b.offers().size()==1&&a.offers().getFirst().speakers()==2,"Only eligible actual local offers returned; no route graph");
  UUID stolen=a.offers().getFirst().token();h.assertTrue(!join(bob,2,stolen)&&!AnnouncementAudienceNetwork.listening(bob),"Recipient-bound offer cannot transfer");
  h.assertTrue(join(alice,2,stolen)&&AnnouncementAudienceNetwork.listening(alice),"Alice explicitly opts in");
  h.assertTrue(!join(alice,3,stolen),"Consumed receipt cannot replay");
  b=query(bob,3);h.assertTrue(join(bob,4,b.offers().getFirst().token())&&AnnouncementAudienceNetwork.listening(bob)&&AnnouncementAudienceNetwork.listeners(r.p)==2,"Independent Bob opt-in joins same real scope");
  AnnouncementAudienceNetwork.apply(bob,AnnouncementAudienceNetwork.Request.leave(5));
  h.assertTrue(!AnnouncementAudienceNetwork.listening(bob)&&AnnouncementAudienceNetwork.listening(alice)&&AnnouncementAudienceNetwork.listeners(r.p)==1&&!AnnouncementAudienceNetwork.listening(silent),"Leaving Bob does not affect Alice or silent player");
  var replacement=new Actor(h.getLevel(),alice.getUUID());replacement.setPos(r.menu.pos.getCenter());
  h.assertTrue(!AnnouncementAudienceNetwork.listening(replacement),"Same account replacement is not same player identity");
  h.assertTrue(r.a.volumePercent==100&&r.b.volumePercent==100&&r.pc.presenting,"No world gains or playback mutation");
  stop(r);h.assertTrue(!AnnouncementAudienceNetwork.listening(alice)&&AnnouncementAudienceNetwork.listeners(r.p)==-1&&r.pc.presenting,"Host revocation releases all consenting listeners, not source");h.succeed();
 }
 @GameTest(template="test_empty",batch="announcement_audience_acl") public static void staleGroupsNoOwnerAndDistantActorsCannotJoin(GameTestHelper h){
  var r=setup(h);var guest=visitor(r,h);var far=visitor(r,h);far.setPos(r.menu.pos.getCenter().add(128,0,0));publish(r,h);
  h.assertTrue(query(far,1).offers().isEmpty(),"Distant actor receives no source, group or route metadata");
  var old=query(guest,1).offers().getFirst();var group=r.ledger.groups().getFirst();NamedOutputGroupStore.write(r.p,r.ledger.replace(group,new NamedOutputGroups.Group(group.id(),"Revoked",group.members())));
  h.assertTrue(!join(guest,2,old.token())&&!AnnouncementAudienceNetwork.listening(guest),"Stale group revision revokes pending consent");
  stop(r);r.pc.owner=null;r.pc.sync();MediaNetworks.selectSpeaker(r.a,r.pc,r.p.getUUID());MediaNetworks.selectSpeaker(r.b,r.pc,r.p.getUUID());MediaNetworks.flush(h.getLevel());
  // Rate budget permits a second personal lease only after ten level ticks; test ownerless event separately after delay.
  h.runAfterDelay(12,()->{
   var current=r.query();var prev=r.send(PREVIEW,current.token(),3,0);
   h.assertTrue(prev.phase()==REVIEW&&r.send(CONFIRM_SHARED,prev.token(),0,-1).phase()==DENIED&&query(guest,3).offers().isEmpty(),"Collaborative ownerless endpoint cannot publish to third parties");
   stop(r);h.succeed();
  });
 }
 @GameTest(template="test_empty",batch="announcement_audience_replacement") public static void replacedOutputAndExpiryRevokeWholeScopedAudience(GameTestHelper h){
  var r=setup(h);var guest=visitor(r,h);publish(r,h);var a=query(guest,1);
  var pos=r.a.getBlockPos();h.getLevel().setBlockAndUpdate(pos,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
  h.getLevel().setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());MediaNetworks.flush(h.getLevel());
  h.assertTrue(!join(guest,2,a.offers().getFirst().token()),"Output replacement cannot inherit pending generation receipt");stop(r);h.succeed();
 }
 @GameTest(template="test_empty",batch="announcement_audience_expiry") public static void serverLifetimeDoesNotRefreshOnQueries(GameTestHelper h){
  var r=setup(h);var guest=visitor(r,h);publish(r,h);var a=query(guest,1);h.assertTrue(join(guest,2,a.offers().getFirst().token()),"Guest explicitly joins");
  h.assertTrue(query(guest,3).state()==AnnouncementAudienceNetwork.LISTENING,"Active query reads but never extends deadline");
  AnnouncementAudienceNetwork.advance(h.getLevel().getServer(),(long)h.getLevel().getServer().getTickCount()+600);
  h.assertTrue(!AnnouncementAudienceNetwork.listening(guest)&&AnnouncementAudienceNetwork.listeners(r.p)==-1&&r.pc.presenting,"Deadline revokes audience independently of playback");
  stop(r);h.succeed();
 }
 @GameTest(template="test_empty",batch="announcement_audience_library_acl") public static void unbackedPrivateLibraryNeverBecomesAnAudienceSource(GameTestHelper h){
  var r=setup(h);var level=h.getLevel();var at=r.menu.pos.east().south();level.setBlockAndUpdate(at,CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  var d=(DisplayEntity)level.getBlockEntity(at);d.owner=r.p.getUUID();d.enabled=true;
  // Metadata-only private library ID; no library service, file bytes, source URL or request.
  d.sharedVideo.source("library:"+UUID.randomUUID(),0);d.sharedVideo.command(SharedPlayback.PLAYING,0,1);d.sharedActive=true;d.sync();
  MediaNetworks.selectDisplay(d,r.pc);MediaNetworks.selectSpeaker(r.a,d,r.p.getUUID());MediaNetworks.selectSpeaker(r.b,d,r.p.getUUID());MediaNetworks.flush(level);
  h.assertTrue(r.query().sources().isEmpty()&&query(visitor(r,h),1).offers().isEmpty(),"A source without actual permitted library ACL remains invisible and cannot share");h.succeed();
 }
}
