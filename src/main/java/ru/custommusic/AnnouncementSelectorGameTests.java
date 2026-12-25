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
  Actor(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"ZoneListener"),ClientInformation.createDefault());}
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
}
