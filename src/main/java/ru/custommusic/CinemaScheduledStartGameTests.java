package ru.custommusic;
import java.nio.file.*;
import java.util.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.media.MediaCatalog;
import ru.custommusic.network.MediaNetworks;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class CinemaScheduledStartGameTests {
 private static final class Actor extends ServerPlayer {
  Actor(ServerLevel level){super(level.getServer(),level,new GameProfile(UUID.randomUUID(),"silent-cue"),ClientInformation.createDefault());}
  @Override public boolean hasDisconnected(){return false;}
  @Override public void displayClientMessage(net.minecraft.network.chat.Component m,boolean overlay){}
 }
 private record Rig(CinemaControllerEntity c,DisplayEntity d,ComputerEntity pc,Actor owner,CinemaControllerMenu menu,Path dir,Path file,UUID asset,Map<UUID,MediaCatalog.Entry> cat) implements AutoCloseable{
  boolean action(int a){return menu.autoAction(owner,a,cat,dir);}
  void arm(GameTestHelper h){h.assertTrue(action(47)&&menu.autoLabel().contains("Fixture")&&action(48)&&menu.autoState()==2,"Preview a specific asset and arm it explicitly");}
  boolean due(ServerPlayer who,Map<UUID,MediaCatalog.Entry> catalog){return CinemaProgram.deliverDue(c,who,c.program.due,1000,catalog,dir);}
  public void close()throws Exception {Files.deleteIfExists(file);Files.deleteIfExists(dir);}
 }
 private static Rig rig(GameTestHelper h)throws Exception{
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,2));l.setBlockAndUpdate(at,CustomMusic.CINEMA.get().defaultBlockState());l.setBlockAndUpdate(at.east(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(2),CustomMusic.PROJECTOR.get().defaultBlockState());l.setBlockAndUpdate(at.east(3),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(4),CustomMusic.COMPUTER.get().defaultBlockState());
  var c=(CinemaControllerEntity)l.getBlockEntity(at);var d=(DisplayEntity)l.getBlockEntity(at.east(2));var pc=(ComputerEntity)l.getBlockEntity(at.east(4));var p=new Actor(l);p.setPos(at.getCenter());c.owner=d.owner=pc.owner=p.getUUID();pc.powered=true;
  var menu=new CinemaControllerMenu(4,p.getInventory(),at);p.containerMenu=menu;MediaNetworks.changed(l,at);MediaNetworks.flush(l);c.bindNext(p);
  var dir=Files.createTempDirectory("custommusic-cue-fixture-");var file=Files.writeString(dir.resolve("marker.webm"),"Synthetic text only. No media.");var id=UUID.randomUUID();var cat=Map.of(id,new MediaCatalog.Entry(id,"Fixture",file,false,Set.of(p.getUUID()),10000));
  d.sharedVideo.source("library:"+id,0);d.sharedActive=true;h.assertTrue(menu.clickMenuButton(p,40),"Schedule a silent cue");return new Rig(c,d,pc,p,menu,dir,file,id,cat);
 }
 @GameTest(template="test_empty",batch="single_local_cinema_a") public static void explicitPreviewThenOneLocalStart(GameTestHelper h)throws Exception{
  try(var r=rig(h)){long rev=r.d.sharedVideo.revision();h.assertTrue(!r.action(48),"Never arm a blind confirmation");var synthetic=new FakePlayer(h.getLevel(),new GameProfile(r.owner.getUUID(),"automation"));synthetic.setPos(r.c.getBlockPos().getCenter());var automatedMenu=new CinemaControllerMenu(6,synthetic.getInventory(),r.c.getBlockPos());synthetic.containerMenu=automatedMenu;
   h.assertTrue(!automatedMenu.autoAction(synthetic,47,r.cat,r.dir),"Automation or fake player cannot arm the owner receipt");
   h.assertTrue(r.action(47)&&r.menu.autoState()==1&&r.d.sharedVideo.revision()==rev,"Preview is silent");h.assertTrue(r.action(48)&&r.c.program.automatic!=null,"Explicit owner confirmation");
   h.assertTrue(!CinemaProgram.deliverDue(r.c,r.owner,r.c.program.due-1,999,r.cat,r.dir)&&r.d.sharedVideo.mode()==SharedPlayback.STOPPED,"Not early");
   h.assertTrue(r.due(r.owner,r.cat)&&r.c.program==null&&r.c.running&&r.d.sharedVideo.mode()==SharedPlayback.PLAYING&&r.d.sharedVideo.revision()==rev+1,"One exact timestamp transition, no source/queue replacement");
   h.assertTrue(!CinemaProgram.deliverDue(r.c,r.owner,Long.MAX_VALUE,1001,r.cat,r.dir),"Receipt cannot fire twice");
   var saved=r.d.sharedVideo.save(2000);r.d.sharedVideo.load(saved,9000);h.assertTrue(r.d.sharedVideo.mode()==SharedPlayback.STOPPED&&!r.d.sharedVideo.autoPaused()&&r.d.sharedVideo.position(9000)==1000,"No automatic restart after restore");
  }h.succeed();
 }
 @GameTest(template="test_empty",batch="single_local_cinema_b") public static void expiryOrChangedPermissionFallsBackSilently(GameTestHelper h)throws Exception{
  try(var r=rig(h)){r.arm(h);long rev=r.d.sharedVideo.revision();h.assertTrue(!r.due(r.owner,Map.of())&&r.c.program.ready&&r.c.program.automatic==null&&r.d.sharedVideo.revision()==rev,"Revoked entry: consume once, leave manual cue");
   h.assertTrue(!r.due(r.owner,r.cat),"Restoring access cannot re-arm");}h.succeed();
 }
 @GameTest(template="test_empty",batch="single_local_cinema_c") public static void reloadOrOfflineOwnerCannotResume(GameTestHelper h)throws Exception{
  try(var r=rig(h)){r.arm(h);var save=r.c.saveWithoutMetadata(h.getLevel().registryAccess());r.c.loadWithComponents(save,h.getLevel().registryAccess());
   h.assertTrue(r.c.program!=null&&r.c.program.automatic==null,"Reload retained schedule, dropped authorization");
   h.assertTrue(!r.due(null,r.cat)&&r.c.program.ready&&r.d.sharedVideo.mode()==SharedPlayback.STOPPED,"Offline owner cannot start a session");
  }h.succeed();
 }
 @GameTest(template="test_empty",batch="single_local_cinema_d") public static void changedFileAndQueueInvalidatePreview(GameTestHelper h)throws Exception{
  try(var r=rig(h)){h.assertTrue(r.action(47),"Preview fixture");Files.writeString(r.file,"A replaced synthetic marker");h.assertTrue(!r.action(48)&&r.c.program.automatic==null,"Changed metadata invalidates preview");
   h.assertTrue(r.action(47),"Fresh preview");r.d.sharedVideo.enqueue("library:"+r.asset);h.assertTrue(!r.action(48)&&!r.action(47),"Queue rejects old and new receipts");
  }h.succeed();
 }
 @GameTest(template="test_empty",batch="single_local_cinema_e") public static void changedOwnerOrMenuStaysSilent(GameTestHelper h)throws Exception{
  try(var r=rig(h)){h.assertTrue(r.action(47),"Initial preview");r.owner.containerMenu=r.owner.inventoryMenu;h.assertTrue(!r.action(48)&&r.c.program.automatic==null,"Closed/stale menu cannot arm");
   r.owner.containerMenu=r.menu;r.arm(h);r.pc.owner=UUID.randomUUID();h.assertTrue(!r.due(r.owner,r.cat)&&r.c.program.ready&&r.d.sharedVideo.mode()==SharedPlayback.STOPPED,"Changing ownership even on the still-loaded PC fails closed");
  }h.succeed();
 }
}
