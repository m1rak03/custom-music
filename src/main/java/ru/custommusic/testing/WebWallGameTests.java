package ru.custommusic.testing;
import ru.custommusic.*;import ru.custommusic.network.*;import net.minecraft.core.*;import net.minecraft.gametest.framework.*;import net.neoforged.neoforge.common.util.FakePlayer;import com.mojang.authlib.GameProfile;import java.util.*;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID) @net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class WebWallGameTests {
 @GameTest(template="test_empty") public static void rectangleIdentitySplitAndNoTickRebuild(GameTestHelper h){var l=h.getLevel();var b=h.absolutePos(new BlockPos(2,1,2));for(int x=0;x<3;x++)for(int y=0;y<2;y++)l.setBlockAndUpdate(b.offset(x,y,0),CustomMusic.WEB_DISPLAY.get().defaultBlockState());WebDisplayNetworks.flush(l);var first=(WebDisplayEntity)l.getBlockEntity(b);h.assertTrue(first.valid&&first.width==3&&first.height==2,"Six panels form one web surface");UUID id=first.surface;var anchor=first.anchor;WebDisplayNetworks.address((WebDisplayEntity)l.getBlockEntity(anchor),"https://example.org/",true);l.setBlockAndUpdate(b.east(3),CustomMusic.WEB_DISPLAY.get().defaultBlockState());l.setBlockAndUpdate(b.east(3).above(),CustomMusic.WEB_DISPLAY.get().defaultBlockState());WebDisplayNetworks.flush(l);h.assertTrue(first.surface.equals(id)&&first.width==4&&first.url.equals("https://example.org/"),"Expanding keeps browser identity and address");long builds=WebDisplayNetworks.rebuilds(l);for(int n=0;n<20;n++)WebDisplayNetworks.flush(l);h.assertTrue(builds==WebDisplayNetworks.rebuilds(l),"No idle topology rebuild");l.removeBlock(b.east(),false);l.removeBlock(b.east().above(),false);WebDisplayNetworks.flush(l);var right=(WebDisplayEntity)l.getBlockEntity(b.east(2));h.assertTrue(first.valid&&right.valid&&!first.surface.equals(right.surface),"Split surfaces get independent IDs");var copy=new WebDisplayEntity(first.getBlockPos(),first.getBlockState());copy.loadWithComponents(first.saveWithoutMetadata(l.registryAccess()),l.registryAccess());h.assertTrue(copy.surface.equals(first.surface)&&copy.url.equals(first.url),"Browser identity and URL persist");h.succeed();}
 // The geometric bottom-left corner need not belong to an incomplete wall.
 private static void missingCorner(GameTestHelper h,boolean foreignEntity){
  var l=h.getLevel();var corner=h.absolutePos(new BlockPos(4,1,4));
  var facing=Direction.NORTH;var right=facing.getCounterClockWise();
  var state=CustomMusic.WEB_DISPLAY.get().defaultBlockState().setValue(WebDisplayBlock.FACING,facing);
  var others=List.of(corner.above(),corner.relative(right),corner.relative(right).above());
  UUID owner=UUID.randomUUID();
  l.setBlockAndUpdate(corner,state);
  for(var p:others)l.setBlockAndUpdate(p,state);
  ((WebDisplayEntity)l.getBlockEntity(corner)).owner=owner;
  WebDisplayNetworks.flush(l);
  for(var p:others){
   var tile=(WebDisplayEntity)l.getBlockEntity(p);
   h.assertTrue(tile.valid&&tile.anchor.equals(corner)&&owner.equals(tile.owner),"Initially all four tiles share the complete, owned rectangle");
  }
  if(foreignEntity){
   l.setBlockAndUpdate(corner,net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState());
   h.assertTrue(l.getBlockEntity(corner) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity,"Missing corner contains a genuine foreign block entity");
  }else l.removeBlock(corner,false);
  // This is the same flush invoked by right-clicking a web display;
  // the old code threw on the chest and silently retained valid=true on air.
  WebDisplayNetworks.flush(l);
  for(var p:others){
   var tile=(WebDisplayEntity)l.getBlockEntity(p);
   h.assertTrue(!tile.valid&&!tile.controller()&&owner.equals(tile.owner),"Every remaining tile invalidates without transferring ownership");
  }
  h.assertTrue(WebDisplayNetworks.controllers(l).stream().noneMatch(w->w.anchor.equals(corner)||others.contains(w.anchor)),"Incomplete wall cannot supply a controller");
  l.setBlockAndUpdate(corner,state);((WebDisplayEntity)l.getBlockEntity(corner)).owner=owner;
  WebDisplayNetworks.flush(l);
  for(var p:others){
   var tile=(WebDisplayEntity)l.getBlockEntity(p);
   h.assertTrue(tile.valid&&tile.anchor.equals(corner)&&tile.width==2&&tile.height==2&&owner.equals(tile.owner),"Restoring the corner reconstitutes the complete rectangle");
  }
  h.succeed();
 }
 @GameTest(template="test_empty") public static void webWallMissingCornerForeignEntity(GameTestHelper h){missingCorner(h,true);}
 @GameTest(template="test_empty") public static void webWallMissingCornerAir(GameTestHelper h){missingCorner(h,false);}
 @GameTest(template="test_empty") public static void keyboardComputerAndValidation(GameTestHelper h){var l=h.getLevel();var b=h.absolutePos(new BlockPos(3,1,3));l.setBlockAndUpdate(b,CustomMusic.WEB_DISPLAY.get().defaultBlockState());l.setBlockAndUpdate(b.north(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(b.north(2),CustomMusic.COMPUTER.get().defaultBlockState());l.setBlockAndUpdate(b.east().north(),CustomMusic.WEB_KEYBOARD.get().defaultBlockState());WebDisplayNetworks.flush(l);MediaNetworks.flush(l);var wall=(WebDisplayEntity)l.getBlockEntity(b);var c=(ComputerEntity)l.getBlockEntity(b.north(2));c.powered=true;var p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"webControl"));p.setPos(c.getBlockPos().getCenter());p.containerMenu=new ComputerMenu(1,p.getInventory(),c.getBlockPos());h.assertTrue(WebWallNetwork.attached(l,c.getBlockPos(),wall)&&WebWallNetwork.canControl(p,wall),"Wired PC controls wall");var keyboard=(WebKeyboardEntity)l.getBlockEntity(b.east().north());keyboard.target=wall.anchor;keyboard.surface=wall.surface;p.setPos(keyboard.getBlockPos().getCenter());p.containerMenu=new WebMenu(2,p.getInventory(),wall.anchor,keyboard.getBlockPos());h.assertTrue(WebWallNetwork.canControl(p,wall),"Paired keyboard controls same surface");keyboard.surface=UUID.randomUUID();h.assertTrue(!WebWallNetwork.canControl(p,wall),"Matching position alone never pairs another surface");h.assertTrue(!WebWallNetwork.validUrl("javascript:alert(1)")&&!WebWallNetwork.validUrl("file:///C:/private.txt")&&WebWallNetwork.validUrl(WebDisplayEntity.HOME)&&WebWallNetwork.validUrl("https://example.org/#section"),"Safe navigation protocols");var bad=new WebWallNetwork.Request(wall.anchor,wall.surface,WebWallNetwork.INPUT,0,Double.NaN,0,0,0,0,"");h.assertTrue(!WebWallNetwork.validInput(bad),"Non-finite input rejected");h.succeed();}
 @GameTest(template="test_empty") public static void panelUsesFiveAdvancedNodesAndEveryNewComponentHasAConsumer(GameTestHelper h){
  var recipes=h.getLevel().getRecipeManager().getAllRecipesFor(CustomMusic.ENGINEERING_TYPE.get());
  var panel=recipes.stream().map(r->r.value()).filter(r->r.result().is(CustomMusic.WEB_DISPLAY_ITEM.get())).findFirst().orElseThrow();
  List<net.minecraft.world.item.ItemStack> kit=new ArrayList<>();
  for(String key:List.of("display_matrix","touch_sensor","control_chipset","advanced_power_supply","reinforced_frame"))
   kit.add(new net.minecraft.world.item.ItemStack(CustomMusic.WEB_COMPONENTS.get(key).get()));
  kit.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GLASS,2));
  kit.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHER_STAR));
  h.assertTrue(Arrays.equals(panel.consumption(kit),new int[]{1,1,1,1,1,2,0}),"Each tile consumes five single advanced nodes and two glass; no boss drop");
  for(var item:CustomMusic.WEB_COMPONENTS.values())h.assertTrue(recipes.stream().map(r->r.value()).anyMatch(r->r.materials().stream().anyMatch(part->part.ingredient().test(new net.minecraft.world.item.ItemStack(item.get())))),"Every new electronic component still has a consumer");
  h.succeed();
 }
 @GameTest(template="test_empty") public static void webWallsRouteIndependentSpeakersAndDisconnect(GameTestHelper h){
  var l=h.getLevel();var a=h.absolutePos(new BlockPos(2,1,3));var b=h.absolutePos(new BlockPos(7,1,3));
  for(var pos:java.util.List.of(a,b)){l.setBlockAndUpdate(pos,CustomMusic.WEB_DISPLAY.get().defaultBlockState());l.setBlockAndUpdate(pos.north(),CustomMusic.MEDIA_CABLE.get().defaultBlockState());l.setBlockAndUpdate(pos.north(2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());}
  WebDisplayNetworks.flush(l);MediaNetworks.flush(l);
  var wa=(WebDisplayEntity)l.getBlockEntity(a);var wb=(WebDisplayEntity)l.getBlockEntity(b);var sa=(SpeakerEntity)l.getBlockEntity(a.north(2));var sb=(SpeakerEntity)l.getBlockEntity(b.north(2));
  h.assertTrue(!wa.surface.equals(wb.surface)&&wa.surface.equals(sa.mediaComputerId)&&wb.surface.equals(sb.mediaComputerId),"Each speaker selects its own wired web wall");
  l.setBlockAndUpdate(a.north(),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());MediaNetworks.changed(l,a.north());MediaNetworks.flush(l);
  h.assertTrue(sa.mediaComputerId==null&&wb.surface.equals(sb.mediaComputerId),"Breaking A leaves B connected");h.succeed();
 }

}
