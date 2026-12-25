package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;
import ru.custommusic.console.*;
/** Server-only fixture: does not launch a client, decode, fetch or open media. */
@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class GameConsoleGameTests {
 private static final InteractionHand HAND=InteractionHand.MAIN_HAND;
 private static final class Participant extends ServerPlayer {
  Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"consoleTest"),ClientInformation.createDefault());}
  @Override public boolean isSpectator(){return false;}
  @Override public boolean hasDisconnected(){return false;}
  @Override public void displayClientMessage(Component message,boolean overlay){}
  @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> writer){containerMenu=provider.createMenu(51,getInventory(),this);return OptionalInt.of(51);}
 }
 private static Participant player(GameTestHelper h,BlockPos pos){
  var p=new Participant(h.getLevel());p.setPos(pos.getCenter());p.setItemInHand(HAND,new ItemStack(CustomMusic.CONSOLE_GAMEPAD.get()));return p;
 }
 private static InteractionResult pair(Participant p,BlockPos pos){
  p.setShiftKeyDown(true);var r=CustomMusic.CONSOLE_GAMEPAD.get().useOn(new UseOnContext(p,HAND,new BlockHitResult(pos.getCenter(),Direction.UP,pos,false)));p.setShiftKeyDown(false);return r;
 }
 private static GameConsoleMenu open(GameTestHelper h,Participant p){
  CustomMusic.CONSOLE_GAMEPAD.get().use(h.getLevel(),p,HAND);h.assertTrue(p.containerMenu instanceof GameConsoleMenu,"Held paired pad opens gameplay menu");
  return (GameConsoleMenu)p.containerMenu;
 }

 // Unlike the older direct-useOn fixtures, let NeoForge decide whether the held pad
 // or the target block's own GUI handles an ordinary, non-sneaking right click.
 private static InteractionResult click(Participant p,BlockPos target){
  return p.gameMode.useItemOn(p,p.serverLevel(),p.getItemInHand(HAND),HAND,new BlockHitResult(target.getCenter(),Direction.UP,target,false));
 }
 private static void ordinarySetup(GameTestHelper h,GameConsoleBlock block,boolean modular){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,1));var target=at.east();var owner=player(h,at.south());
  l.setBlockAndUpdate(at,block.defaultBlockState());block.setPlacedBy(l,at,l.getBlockState(at),owner,ItemStack.EMPTY);
  net.minecraft.world.level.block.Block display=modular?CustomMusic.COMPUTER_MONITOR.get():CustomMusic.DISPLAYS.get(DisplayType.SMALL).get();
  l.setBlockAndUpdate(target,display.defaultBlockState());display.setPlacedBy(l,target,l.getBlockState(target),owner,ItemStack.EMPTY);
  var port=(ConsoleDisplayPort)l.getBlockEntity(target);var c=(GameConsoleEntity)l.getBlockEntity(at);
  owner.setShiftKeyDown(false);
  h.assertTrue(click(owner,at).consumesAction()&&!(owner.containerMenu instanceof GameConsoleMenu),"Plain click pairs the pad first, without opening an empty game");
  h.assertTrue(click(owner,target).consumesAction()&&owner.containerMenu instanceof GameConsoleMenu,"Plain click on the screen opens the game library, not the display settings");
  var menu=(GameConsoleMenu)owner.containerMenu;
  h.assertTrue(port.claimedBy(c)&&port.consoleFrame()!=null&&c.gameId()<0&&l.getBlockState(at).getValue(GameConsoleBlock.LIT),"Console has actually taken the display with signal pixels");
  h.assertTrue(menu.clickMenuButton(owner,10)&&c.gameId()==0,"Signal Rally starts without a second Connect click");
  var first=port.consoleFrame().bytes();
  h.assertTrue(menu.input(owner,menu.nonce(),0,ConsoleGame.UP|ConsoleGame.RIGHT),"Held pad controls the running game");
  h.runAfterDelay(5,()->{
   h.assertTrue(!Arrays.equals(first,port.consoleFrame().bytes())&&c.elapsed()>0,"Input changes the real game frame on the selected screen");
   menu.removed(owner);c.tick();h.assertTrue(port.consoleFrame()==null&&!l.getBlockState(at).getValue(GameConsoleBlock.LIT),"Closing releases only the console signal and turns off its lamp");
   var other=player(h,at.south());h.assertTrue(!click(other,at).consumesAction()&&!(other.containerMenu instanceof GameConsoleMenu),"Another player cannot pair to the private console by normal click");
   h.succeed();
  });
 }
 @GameTest(template="test_empty",batch="game_console")
 public static void auroraOrdinaryPadClicksReachPhysicalTV(GameTestHelper h){ordinarySetup(h,CustomMusic.AURORA_CONSOLE.get(),false);}
 @GameTest(template="test_empty",batch="game_console")
 public static void emberOrdinaryPadClicksReachModularMonitor(GameTestHelper h){ordinarySetup(h,CustomMusic.EMBER_CONSOLE.get(),true);}

 private static void occupiedDisplayNeverDestroysOtherWorkingConsoleBinding(GameTestHelper h,boolean modularTarget){
  var l=h.getLevel();var a=h.absolutePos(new BlockPos(1,1,1));var b=a.south();
  var first=a.east();var second=b.east();
  l.setBlockAndUpdate(a,CustomMusic.AURORA_CONSOLE.get().defaultBlockState());l.setBlockAndUpdate(b,CustomMusic.EMBER_CONSOLE.get().defaultBlockState());
  net.minecraft.world.level.block.Block target=modularTarget?CustomMusic.COMPUTER_MONITOR.get():CustomMusic.DISPLAYS.get(DisplayType.SMALL).get();
  net.minecraft.world.level.block.Block initial=modularTarget?CustomMusic.DISPLAYS.get(DisplayType.SMALL).get():CustomMusic.COMPUTER_MONITOR.get();
  l.setBlockAndUpdate(first,target.defaultBlockState());l.setBlockAndUpdate(second,initial.defaultBlockState());
  var p=player(h,a.west());var q=player(h,b.west());
  var ca=(GameConsoleEntity)l.getBlockEntity(a);var cb=(GameConsoleEntity)l.getBlockEntity(b);
  var d=(ConsoleDisplayPort)l.getBlockEntity(first);var m=(ConsoleDisplayPort)l.getBlockEntity(second);
  ca.placed(p.getUUID());cb.placed(q.getUUID());
  // The target is deliberately unowned, so both actors can configure it. Its
  // exclusive runtime console lease, not a denied owner permission, must protect it.
  h.assertTrue(d.consoleReady(p)&&d.consoleReady(q),"Both may use the free target");
  h.assertTrue(pair(p,a).consumesAction()&&pair(p,first).consumesAction(),"A pairs target screen");
  h.assertTrue(pair(q,b).consumesAction()&&pair(q,second).consumesAction(),"B pairs second screen");
  var am=open(h,p);var bm=open(h,q);
  h.assertTrue(am.clickMenuButton(p,0)&&bm.clickMenuButton(q,0)&&d.claimedBy(ca)&&m.claimedBy(cb),"Both owners have working signals");
  h.assertTrue(cb.bind(q,m)&&bm.stillValid(q)&&m.consoleFrame()!=null,"Explicitly rebinding same screen is idempotent");
  h.assertTrue(!click(q,first).consumesAction(),"B cannot bind A's in-use screen");
  h.assertTrue(q.containerMenu==bm&&bm.stillValid(q)&&d.claimedBy(ca)&&m.claimedBy(cb)&&m.consoleFrame()!=null,"Rejected bind leaves B's old menu and screen untouched");
  am.removed(p);
  h.assertTrue(click(q,first).consumesAction()&&q.containerMenu instanceof GameConsoleMenu&&q.containerMenu!=bm,"A releases: B can explicitly bind now");
  h.assertTrue(d.claimedBy(cb)&&d.consoleFrame()!=null&&m.consoleFrame()==null&&!m.claimedBy(cb),"B now claims free target and releases previous screen");
  ((GameConsoleMenu)q.containerMenu).removed(q);h.succeed();
 }
 @GameTest(template="test_empty",batch="game_console")
 public static void occupiedTvNeverDestroysOtherWorkingConsoleBinding(GameTestHelper h){occupiedDisplayNeverDestroysOtherWorkingConsoleBinding(h,false);}
 @GameTest(template="test_empty",batch="game_console")
 public static void occupiedModularMonitorNeverDestroysOtherWorkingConsoleBinding(GameTestHelper h){occupiedDisplayNeverDestroysOtherWorkingConsoleBinding(h,true);}
 @GameTest(template="test_empty",batch="game_console")
 public static void gamepadAndDisplayPairingAndLease(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,1));
  l.setBlockAndUpdate(at,CustomMusic.AURORA_CONSOLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(),CustomMusic.DISPLAYS.get(DisplayType.MONITOR).get().defaultBlockState());
  var c=(GameConsoleEntity)l.getBlockEntity(at);var d=(DisplayEntity)l.getBlockEntity(at.east());
  var p=player(h,at.south());c.placed(p.getUUID());d.owner=p.getUUID();
  h.assertTrue(pair(p,at).consumesAction()&&pair(p,at.east()).consumesAction(),"Explicit pad and compatible monitor pairing");
  var menu=open(h,p);h.assertTrue(menu.clickMenuButton(p,0)&&d.claimedBy(c)&&d.consoleFrame()!=null,"Connect shows real server-created signal pixels");
  h.assertTrue(!menu.input(p,UUID.randomUUID(),1,ConsoleGame.UP),"Wrong nonce rejected");
  h.assertTrue(menu.input(p,menu.nonce(),1,ConsoleGame.UP)&&!menu.input(p,menu.nonce(),2,ConsoleGame.UP),"At most one input per tick");
  h.assertTrue(d.computerId==null&&!d.hasSharedVideo(),"Console does not rewrite existing media routes");
  var save=d.saveWithoutMetadata(l.registryAccess());h.assertTrue(!save.contains("ConsoleLease")&&d.getUpdateTag(l.registryAccess()).contains("ConsoleLease"),"Only runtime frame pointer tracks");
  menu.removed(p);h.assertTrue(!d.claimedBy(c)&&d.consoleFrame()==null,"Closing releases display");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="game_console")
 public static void stalePadAndReplacedDisplayCannotContinue(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,1));var target=at.east();
  l.setBlockAndUpdate(at,CustomMusic.EMBER_CONSOLE.get().defaultBlockState());l.setBlockAndUpdate(target,CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  var p=player(h,at.south());var c=(GameConsoleEntity)l.getBlockEntity(at);c.placed(p.getUUID());var d=(DisplayEntity)l.getBlockEntity(target);d.owner=p.getUUID();
  h.assertTrue(pair(p,at).consumesAction()&&pair(p,target).consumesAction(),"Pair TV");
  var menu=open(h,p);h.assertTrue(menu.clickMenuButton(p,0),"Connect");
  var saved=p.getItemInHand(HAND).copy();p.setItemInHand(HAND,saved);
  h.assertTrue(!menu.stillValid(p),"Replacement held item invalidates active session");c.tick();h.assertTrue(d.consoleFrame()==null,"Stale session released");
  var other=player(h,at.south());other.setItemInHand(HAND,saved.copy());h.assertTrue(!CustomMusic.CONSOLE_GAMEPAD.get().use(l,other,HAND).getResult().consumesAction(),"Copied pad cannot grant owner role");
  l.removeBlock(target,false);l.setBlockAndUpdate(target,CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  h.assertTrue(!c.pairReady(p),"Same position, new UUID fails binding");h.succeed();
 }
 @GameTest(template="test_empty",batch="game_console")
 public static void twoPadInvitesRequireBothPlayersAndGuestCannotTakeOwnerMenu(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,1));
  l.setBlockAndUpdate(at,CustomMusic.AURORA_CONSOLE.get().defaultBlockState());l.setBlockAndUpdate(at.east(),CustomMusic.DISPLAYS.get(DisplayType.MONITOR).get().defaultBlockState());
  var c=(GameConsoleEntity)l.getBlockEntity(at);var d=(DisplayEntity)l.getBlockEntity(at.east());var owner=player(h,at.south());var guest=player(h,at.south().east());
  c.placed(owner.getUUID());d.owner=owner.getUUID();
  h.assertTrue(pair(owner,at).consumesAction()&&pair(owner,at.east()).consumesAction(),"Owner pad and screen");
  owner.setShiftKeyDown(true);
  h.assertTrue(!CustomMusic.CONSOLE_GAMEPAD.get().interactLivingEntity(owner.getMainHandItem(),owner,guest,HAND).consumesAction(),"Guest must explicitly consent");
  guest.setShiftKeyDown(true);
  h.assertTrue(CustomMusic.CONSOLE_GAMEPAD.get().interactLivingEntity(owner.getMainHandItem(),owner,guest,HAND).consumesAction(),"Owner and guest physical pad invitation");
  owner.setShiftKeyDown(false);guest.setShiftKeyDown(false);
  var om=open(h,owner);h.assertTrue(om.clickMenuButton(owner,0),"Owner console connects");
  h.runAfterDelay(5,()->{
   h.assertTrue(om.clickMenuButton(owner,12),"Owner chooses Relay Workshop");
   var gm=open(h,guest);
   h.assertTrue(gm.guest()&&gm.clickMenuButton(guest,0)&&c.guestConnected(),"Distinct guest menu joins");
   h.assertTrue(!gm.input(guest,om.nonce(),1,ConsoleGame.UP),"Owner nonce cannot authorize guest input");
   h.assertTrue(om.input(owner,om.nonce(),1,ConsoleGame.RIGHT)&&gm.input(guest,gm.nonce(),1,ConsoleGame.LEFT),"Each controller has one independent accepted input");
   h.runAfterDelay(5,()->{
    h.assertTrue(!gm.clickMenuButton(guest,10)&&c.guestConnected()&&c.gameId()==2,"Guest cannot take over game selection");
    var other=player(h,at.south());other.setItemInHand(HAND,guest.getItemInHand(HAND).copy());
    h.assertTrue(!CustomMusic.CONSOLE_GAMEPAD.get().use(l,other,HAND).getResult().consumesAction(),"Copied second pad cannot authorize stranger");
    h.assertTrue(om.clickMenuButton(owner,32)&&!c.guestConnected()&&c.gameId()==2,"Owner revocation returns to solo game");
    h.assertTrue(!gm.input(guest,gm.nonce(),2,ConsoleGame.UP),"Revoked guest cannot keep sending input");
    var tracking=c.getUpdateTag(l.registryAccess());h.assertTrue(!tracking.contains("GuestPlayer")&&!tracking.contains("GuestPad"),"Player and pad guest identity excluded from tracking");
    h.succeed();
   });
  });
 }
 @GameTest(template="test_empty",batch="game_console_reload")
 public static void liveEntityDataReloadNeverRetainsOldSession(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,1));var target=at.east();
  l.setBlockAndUpdate(at,CustomMusic.EMBER_CONSOLE.get().defaultBlockState());l.setBlockAndUpdate(target,CustomMusic.DISPLAYS.get(DisplayType.MONITOR).get().defaultBlockState());
  var c=(GameConsoleEntity)l.getBlockEntity(at);var d=(DisplayEntity)l.getBlockEntity(target);var owner=player(h,at.south());c.placed(owner.getUUID());d.owner=owner.getUUID();
  h.assertTrue(pair(owner,at).consumesAction()&&pair(owner,target).consumesAction(),"Paired");var menu=open(h,owner);
  h.assertTrue(menu.clickMenuButton(owner,0)&&d.consoleFrame()!=null,"Live console");var saved=c.saveWithoutMetadata(l.registryAccess());
  c.loadWithComponents(saved,l.registryAccess());
  h.assertTrue(d.consoleFrame()==null&&!d.claimedBy(c)&&!menu.stillValid(owner)&&!menu.input(owner,menu.nonce(),1,ConsoleGame.UP),"Applying persistent data to existing server entity releases old runtime lease, menu and nonce");
  var fresh=open(h,owner);h.assertTrue(fresh.clickMenuButton(owner,0)&&d.consoleFrame()!=null,"Same persisted owner explicitly starts fresh");
  fresh.removed(owner);h.succeed();
 }
 @GameTest(template="test_empty",batch="game_console_restart")
 public static void restoredSameIdentityNeedsFreshOwnerAndGuestMenus(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,1));var target=at.east();
  l.setBlockAndUpdate(at,CustomMusic.AURORA_CONSOLE.get().defaultBlockState());l.setBlockAndUpdate(target,CustomMusic.DISPLAYS.get(DisplayType.MONITOR).get().defaultBlockState());
  var old=(GameConsoleEntity)l.getBlockEntity(at);var display=(DisplayEntity)l.getBlockEntity(target);var owner=player(h,at.south());var guest=player(h,at.south().east());
  old.placed(owner.getUUID());display.owner=owner.getUUID();
  h.assertTrue(pair(owner,at).consumesAction()&&pair(owner,target).consumesAction(),"Owner exact pad and monitor");
  owner.setShiftKeyDown(true);guest.setShiftKeyDown(true);h.assertTrue(CustomMusic.CONSOLE_GAMEPAD.get().interactLivingEntity(owner.getMainHandItem(),owner,guest,HAND).consumesAction(),"Both authorize named guest");owner.setShiftKeyDown(false);guest.setShiftKeyDown(false);
  var oldOwner=open(h,owner);h.assertTrue(oldOwner.clickMenuButton(owner,0),"First live lease");
  h.runAfterDelay(5,()->{
   h.assertTrue(oldOwner.clickMenuButton(owner,12),"Two-player game selected");var oldGuest=open(h,guest);
   h.assertTrue(oldGuest.clickMenuButton(guest,0)&&old.guestConnected(),"Guest active before unload");
   var saved=old.saveWithoutMetadata(l.registryAccess());
   h.assertTrue(saved.hasUUID("GuestPlayer")&&saved.hasUUID("GuestPad")&&!saved.contains("Frame")&&!saved.contains("Game"),"Durable invitation and records, not live session");
   l.removeBlock(at,false);l.setBlockAndUpdate(at,CustomMusic.AURORA_CONSOLE.get().defaultBlockState());
   var restored=(GameConsoleEntity)l.getBlockEntity(at);restored.loadWithComponents(saved,l.registryAccess());
   h.assertTrue(restored!=old&&restored.id().equals(old.id())&&restored.pairReady(owner)&&!restored.guestConnected()&&display.consoleFrame()==null,"New native entity with identical persisted UUID has no live lease");
   h.assertTrue(!oldOwner.stillValid(owner)&&!oldOwner.clickMenuButton(owner,0),"Old owner's menu must never retarget the same saved console after replacement");
   var freshOwner=open(h,owner);h.assertTrue(freshOwner.clickMenuButton(owner,0),"Owner may explicitly reopen legitimate saved pairing");
   h.runAfterDelay(5,()->{
    h.assertTrue(freshOwner.clickMenuButton(owner,12),"Fresh owner chooses valid two-player game");
    h.assertTrue(!oldGuest.stillValid(guest)&&!oldGuest.clickMenuButton(guest,0)&&!oldGuest.input(guest,oldGuest.nonce(),1,ConsoleGame.LEFT),"Original guest token/menu cannot attach to restored console");
    var stranger=player(h,at.south());stranger.setItemInHand(HAND,guest.getItemInHand(HAND).copy());
    h.assertTrue(!CustomMusic.CONSOLE_GAMEPAD.get().use(l,stranger,HAND).getResult().consumesAction(),"Saved guest credential remains bound to named player");
    var freshGuest=open(h,guest);h.assertTrue(freshGuest.clickMenuButton(guest,0)&&restored.guestConnected(),"Explicit new guest menu uses legitimate saved invitation");
    freshGuest.removed(guest);freshOwner.removed(owner);h.assertTrue(display.consoleFrame()==null,"Fresh session releases normally");h.succeed();
   });
  });
 }
 @GameTest(template="test_empty",batch="game_console")
 public static void modularMonitorAcceptsGameButKeepsStationPriority(GameTestHelper h){
  var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,1));var target=at.east();var tower=target.east();
  l.setBlockAndUpdate(at,CustomMusic.AURORA_CONSOLE.get().defaultBlockState());l.setBlockAndUpdate(target,CustomMusic.COMPUTER_MONITOR.get().defaultBlockState());
  var owner=player(h,at.south());var c=(GameConsoleEntity)l.getBlockEntity(at);var m=(ComputerMonitorEntity)l.getBlockEntity(target);c.placed(owner.getUUID());
  CustomMusic.COMPUTER_MONITOR.get().setPlacedBy(l,target,m.getBlockState(),owner,ItemStack.EMPTY);
  var outsider=player(h,target.south());
  h.assertTrue(!m.consoleReady(outsider),"Module owner/config policy retained");
  h.assertTrue(pair(owner,at).consumesAction()&&pair(owner,target).consumesAction(),"Exact R4 monitor paired via existing gamepad");
  var menu=open(h,owner);h.assertTrue(menu.clickMenuButton(owner,0)&&m.claimedBy(c)&&m.consoleFrame()!=null,"Physical modular monitor exposes console pixels");
  var tag=m.saveWithoutMetadata(l.registryAccess());h.assertTrue(!tag.contains("ConsoleLease")&&m.getUpdateTag(l.registryAccess()).contains("ConsoleLease"),"Console lease is tracking-only");
  l.setBlockAndUpdate(tower,CustomMusic.COMPUTER_TOWER.get().defaultBlockState());var station=(ComputerEntity)l.getBlockEntity(tower);
  CustomMusic.COMPUTER_TOWER.get().setPlacedBy(l,tower,station.getBlockState(),owner,ItemStack.EMPTY);
  h.assertTrue(m.bind(owner)&&m.station()==station,"Original reciprocal station binding still works");
  station.powered=true;station.sync();c.tick();
  h.assertTrue(m.station()==station&&station.powered&&!m.claimedBy(c)&&m.consoleFrame()==null&&!menu.stillValid(owner),"Powered station wins; game lease releases without touching station");
  h.succeed();
 }
}
