package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;
import ru.custommusic.network.MediaNetworks;

/** The old arcade objects now have no executable gameplay path. Preserve saved decoration and normal screens. */
@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class GameConsoleGameTests {
 private static final class Actor extends ServerPlayer {
  Actor(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"decorationTest"),ClientInformation.createDefault());}
  @Override public boolean hasDisconnected(){return false;}
  @Override public void displayClientMessage(net.minecraft.network.chat.Component message,boolean overlay){}
  @Override public java.util.OptionalInt openMenu(net.minecraft.world.MenuProvider provider,java.util.function.Consumer<net.minecraft.network.RegistryFriendlyByteBuf> writer){
   containerMenu=provider.createMenu(51,getInventory(),this);return java.util.OptionalInt.of(51);
  }
 }
 @GameTest(template="test_empty",batch="console_decoration")
 public static void bothOldConsolePlacementsAndControllerAreInert(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,1));var actor=new Actor(l);actor.setPos(p.south().getCenter());
  var stack=new ItemStack(CustomMusic.CONSOLE_GAMEPAD.get());
  var legacy=new CompoundTag();var oldLink=new CompoundTag();oldLink.putUUID("Pad",UUID.randomUUID());oldLink.putUUID("Owner",actor.getUUID());
  oldLink.putUUID("Console",UUID.randomUUID());oldLink.putLong("Position",p.asLong());oldLink.putString("Dimension",l.dimension().location().toString());
  legacy.put("CustomMusicGamePad",oldLink);stack.set(DataComponents.CUSTOM_DATA,CustomData.of(legacy));actor.setItemInHand(InteractionHand.MAIN_HAND,stack);
  h.assertTrue(stack.getItem().getClass()==Item.class,"Legacy controller registry ID is now a plain item");
  var initial=actor.containerMenu;
  for(var model:java.util.List.of(CustomMusic.AURORA_CONSOLE.get(),CustomMusic.EMBER_CONSOLE.get())){
   var oldState=model.defaultBlockState().setValue(GameConsoleBlock.FACING,Direction.EAST).setValue(GameConsoleBlock.LIT,true);
   l.setBlockAndUpdate(p,oldState);
   h.assertTrue(l.getBlockEntity(p) instanceof GameConsoleEntity&&model.getTicker(l,oldState,CustomMusic.GAME_CONSOLE_ENTITY.get())==null,
    "Old blockstate, facing and BE load without server ticking");
   var hit=new BlockHitResult(p.getCenter(),Direction.UP,p,false);
   var result=actor.gameMode.useItemOn(actor,l,stack,InteractionHand.MAIN_HAND,hit);
   h.assertTrue(!result.consumesAction()&&actor.containerMenu==initial,"A held decorative controller opens no gameplay menu");
   h.assertTrue(!l.getBlockState(p).useWithoutItem(l,actor,hit).consumesAction(),"Empty-hand console has no behavior");
   h.assertTrue(!stack.use(l,actor,InteractionHand.MAIN_HAND).getResult().consumesAction(),"Controller in air is also inert");
   h.assertTrue(stack.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag().equals(legacy),"Legacy item NBT survives and is not read by gameplay");
  }
  h.succeed();
 }
 @GameTest(template="test_empty",batch="console_decoration")
 public static void oldDurableMetadataRoundTripsWithoutEphemeralGameplay(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,1));l.setBlockAndUpdate(p,CustomMusic.AURORA_CONSOLE.get().defaultBlockState());
  var console=(GameConsoleEntity)l.getBlockEntity(p);var old=new CompoundTag();
  for(String name:java.util.List.of("Id","Owner","Display","GuestPlayer","GuestPad"))old.putUUID(name,UUID.randomUUID());
  old.putLong("DisplayPos",p.east().asLong());old.putIntArray("Records",new int[]{13,21,0,0});
  old.putByteArray("Frame",new byte[]{1,2,3});old.putInt("Game",2);old.putBoolean("GuestConnected",true);
  console.loadWithComponents(old,l.registryAccess());var stored=console.saveWithoutMetadata(l.registryAccess());
  for(String name:java.util.List.of("Id","Owner","Display","DisplayPos","Records","GuestPlayer","GuestPad"))
   h.assertTrue(old.get(name).equals(stored.get(name)),"Previous durable field preserved: "+name);
  h.assertTrue(!stored.contains("Frame")&&!stored.contains("Game")&&!stored.contains("GuestConnected"),"No live game state restored");
  var tracking=console.getUpdateTag(l.registryAccess());
  h.assertTrue(!tracking.contains("Owner")&&!tracking.contains("GuestPad")&&!tracking.contains("Frame"),"Decorations do not track private game metadata");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="console_decoration")
 public static void obsoleteDisplayLeaseCannotObstructStandaloneOrWiredTv(GameTestHelper h){
  var l=h.getLevel();var t=h.absolutePos(new BlockPos(1,1,1));var m=t.east();var tv=t.south(2);
  var actor=new Actor(l);actor.setPos(t.south().getCenter());
  var towerBlock=CustomMusic.COMPUTER.get();var monitorBlock=CustomMusic.COMPUTER_MONITOR.get();
  l.setBlockAndUpdate(t,towerBlock.defaultBlockState());towerBlock.setPlacedBy(l,t,l.getBlockState(t),actor,ItemStack.EMPTY);
  l.setBlockAndUpdate(m,monitorBlock.defaultBlockState().setValue(ComputerMonitorBlock.ON,true));monitorBlock.setPlacedBy(l,m,l.getBlockState(m),actor,ItemStack.EMPTY);
  l.setBlockAndUpdate(t.south(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(tv,CustomMusic.DISPLAYS.get(DisplayType.SMALL).get().defaultBlockState());
  var tower=(ComputerEntity)l.getBlockEntity(t);var monitor=(ComputerMonitorEntity)l.getBlockEntity(m);var display=(DisplayEntity)l.getBlockEntity(tv);
  display.owner=actor.getUUID();
  var monitorTag=monitor.saveWithoutMetadata(l.registryAccess());var displayTag=display.saveWithoutMetadata(l.registryAccess());
  for(var tag:java.util.List.of(monitorTag,displayTag)){tag.putUUID("ConsoleLease",UUID.randomUUID());tag.putLong("ConsolePos",m.east().asLong());}
  monitor.loadWithComponents(monitorTag,l.registryAccess());display.loadWithComponents(displayTag,l.registryAccess());
  h.assertTrue(!monitor.getUpdateTag(l.registryAccess()).contains("ConsoleLease")&&!display.getUpdateTag(l.registryAccess()).contains("ConsoleLease"),"Legacy transient console leases never track again");
  h.assertTrue(!l.getBlockState(m).useWithoutItem(l,actor,new BlockHitResult(m.getCenter(),Direction.NORTH,m,false)).consumesAction(),"Retired monitor cannot open menus");
  l.getBlockState(t).useWithoutItem(l,actor,new BlockHitResult(t.getCenter(),Direction.NORTH,t,false));
  h.assertTrue(actor.containerMenu instanceof ComputerMenu,"Standalone PC opens real desktop without monitor");
  var menu=(ComputerMenu)actor.containerMenu;
  h.assertTrue(menu.clickMenuButton(actor,0)&&tower.isPowered(),"Old display lease does not obstruct the functional standalone PC");
  MediaNetworks.flush(l);
  h.assertTrue(tower.id.equals(display.computerId)&&t.equals(display.computer)&&display.capabilities().contains(MultimediaEndpoint.Capability.VIDEO_OUTPUT),
   "Existing cable-connected TV remains a real video receiver for the standalone computer");
  h.succeed();
 }
}
