package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import ru.custommusic.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.*;
import java.util.function.Consumer;

/** Actual native crafting without a research layer; legacy save data remains opaque.
 * Standalone native synthetic players/world fixtures; no client or media service is used. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class EngineeringSimplificationGameTests {
 private static final String AMPLIFIER="custommusic:audio_amplifier",COIL="custommusic:coil",LEDGER_KEY="custommusic:engineering_progression",MODE_KEY="custommusic_progression_mode";
 private static ResourceLocation id(String key){return ResourceLocation.parse(key);}
 private static Item item(String key){return BuiltInRegistries.ITEM.get(id(key));}
 /** Genuine ServerPlayer (not FakePlayer); client menu delivery is replaced by local construction.
  * Default actor is genuinely non-fake; the explicit automation flag exercises providers that opt into NeoForge's fake-player contract. */
 private static final class Participant extends ServerPlayer {
  boolean creative,spectator,automation;
  Participant(ServerLevel level,UUID uuid){super(level.getServer(),level,new GameProfile(uuid,"engineeringTest"),ClientInformation.createDefault());}
  Participant(ServerLevel level){this(level,UUID.randomUUID());}
  @Override public boolean isCreative(){return creative;}
  @Override public boolean isSpectator(){return spectator;}
  @Override public boolean isFakePlayer(){return automation;}
  @Override public boolean hasDisconnected(){return false;}
  @Override public void displayClientMessage(net.minecraft.network.chat.Component message,boolean overlay){}
  @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> writer){
   if(provider==null)return OptionalInt.empty();
   containerMenu=provider.createMenu(31,getInventory(),this);return OptionalInt.of(31);
  }
 }
 private static void at(ServerPlayer p,BlockPos pos){p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+.5);}
 private static BlockPos table(GameTestHelper h){var p=h.absolutePos(new BlockPos(1,1,1));h.getLevel().setBlockAndUpdate(p,CustomMusic.ENGINEERING.get().defaultBlockState());return p;}
 private static EngineeringMenu open(GameTestHelper h,Participant p,BlockPos pos){
  at(p,pos);var l=h.getLevel();var hit=new BlockHitResult(pos.getCenter(),Direction.UP,pos,false);
  h.assertTrue(l.getBlockState(pos).useWithoutItem(l,p,hit).consumesAction()&&p.containerMenu instanceof EngineeringMenu,"Actual block use opens the native engineering table menu");
  var menu=(EngineeringMenu)p.containerMenu;h.assertTrue(menu.pos.equals(pos)&&menu.stillValid(p),"Actual menu belongs to the current loaded table and participant");return menu;
 }
 private static EngineeringRecipe select(GameTestHelper h,ServerPlayer p,EngineeringMenu menu,String recipeId){
  int selection=-1;
  for(int i=0;i<menu.recipes.size();i++)if(menu.recipes.get(i).id().equals(id(recipeId))){selection=i;break;}
  h.assertTrue(selection>=0&&menu.clickMenuButton(p,selection+1),"Actual recipe selection is accepted: "+recipeId);
  var recipe=menu.selected();h.assertTrue(recipe!=null,"Selected recipe resolves from actual RecipeManager: "+recipeId);return recipe;
 }
 private static void fill(EngineeringMenu menu,EngineeringRecipe recipe){
  menu.parts.clearContent();int i=0;
  for(var part:recipe.materials()){var stack=part.ingredient().getItems()[0].copy();stack.setCount(part.count());menu.parts.setItem(i++,stack);}
  menu.broadcastChanges();
 }
 private static List<ItemStack> copyResources(EngineeringMenu menu){return menu.resources().stream().map(ItemStack::copy).toList();}
 private static boolean sameResources(EngineeringMenu menu,List<ItemStack> before){var after=menu.resources();
  if(after.size()!=before.size())return false;for(int i=0;i<after.size();i++)if(!ItemStack.matches(after.get(i),before.get(i)))return false;return true;
 }
 private static int outputCount(ServerPlayer p,String result){return p.getInventory().countItem(item(result));}
 private static long outputDrops(ServerLevel l,BlockPos p,String result){return l.getEntitiesOfClass(ItemEntity.class,new AABB(p).inflate(3)).stream().filter(e->e.getItem().is(item(result))).mapToLong(e->e.getItem().getCount()).sum();}
 private static void deniedUnchanged(GameTestHelper h,ServerPlayer p,EngineeringMenu menu,BlockPos pos,String result){
  var before=copyResources(menu);int count=outputCount(p,result);long drops=outputDrops(h.getLevel(),pos,result);
  var data=p.getPersistentData().copy();
  h.assertTrue(!menu.clickMenuButton(p,0),"Denied craft must return false");
  h.assertTrue(sameResources(menu,before)&&outputCount(p,result)==count&&outputDrops(h.getLevel(),pos,result)==drops,
      "Denied craft consumes nothing and grants/drops nothing");
  h.assertTrue(data.equals(p.getPersistentData()),"Denied craft does not mutate persistent data");
 }

 /** Loaded SavedData fixture representing an older world's explicitly latched GATED mode.
  * Test uses no world-file writes or runtime research decoder. */
 private static final class OldWorldMode extends SavedData {
  private final CompoundTag original;
  OldWorldMode(CompoundTag raw){original=raw.copy();}
  @Override public CompoundTag save(CompoundTag unused,HolderLookup.Provider lookup){return original.copy();}
 }
 @GameTest(template="test_empty",batch="engineering_simplification")
 public static void oldGatedWorldAndFreshPlayersCraftWithMaterialsOnly(GameTestHelper h){
  var l=h.getLevel();var storage=l.getServer().overworld().getDataStorage();
  var raw=new CompoundTag();raw.putInt("schema",1);raw.putString("mode","GATED");raw.putString("future_field","retain");
  var factory=new SavedData.Factory<SavedData>(()->new OldWorldMode(raw),(tag,lookup)->new OldWorldMode(tag));
  var previous=storage.get(factory,MODE_KEY);var historic=new OldWorldMode(raw);storage.set(MODE_KEY,historic);
  try{
   var pos=table(h);
   for(boolean creative:new boolean[]{false,true}){
    var p=new Participant(l);p.creative=creative;var menu=open(h,p,pos);
    var recipe=select(h,p,menu,AMPLIFIER);
    deniedUnchanged(h,p,menu,pos,AMPLIFIER);
    fill(menu,recipe);
    var old=menu.parts.getItem(0).copy();menu.parts.getItem(0).shrink(1);
    deniedUnchanged(h,p,menu,pos,AMPLIFIER);menu.parts.setItem(0,old);
    h.assertTrue(menu.ready()&&menu.clickMenuButton(p,0)&&menu.parts.isEmpty()&&outputCount(p,AMPLIFIER)==recipe.result().getCount(),
      "Fresh survival or creative player with exactly enough real materials can assemble formerly research-locked amplifier in old GATED world");
    deniedUnchanged(h,p,menu,pos,AMPLIFIER);
    h.assertTrue(!p.getPersistentData().contains(LEDGER_KEY),"Ordinary crafting no longer creates research data");
   }
   var fake=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"engineeringFake"));at(fake,pos);
   var fm=new EngineeringMenu(33,fake.getInventory(),pos);fake.containerMenu=fm;
   fill(fm,select(h,fake,fm,AMPLIFIER));
   h.assertTrue(fm.clickMenuButton(fake,0)&&outputCount(fake,AMPLIFIER)==1,
     "Existing engineering automation can craft solely with the material requirements");
   h.assertTrue(!fake.getPersistentData().contains(LEDGER_KEY),"Automation creates no research data");
   h.assertTrue(storage.get(factory,MODE_KEY)==historic&&!historic.isDirty()&&raw.equals(historic.save(new CompoundTag(),l.registryAccess())),
     "Existing opaque GATED mode record remains unchanged and not dirty");
  }finally{if(previous!=null)storage.set(MODE_KEY,previous);}
  h.succeed();
 }

 @GameTest(template="test_empty",batch="engineering_simplification")
 public static void ordinaryCraftDoesNotBypassActorMenuDistanceOrExistingDeviceRules(GameTestHelper h){
  var l=h.getLevel();var pos=table(h);
  var spectator=new Participant(l);spectator.spectator=true;at(spectator,pos);var sm=new EngineeringMenu(34,spectator.getInventory(),pos);spectator.containerMenu=sm;
  var defaultRecipe=sm.selected();h.assertTrue(defaultRecipe!=null,"Default recipe exists before spectator attempt");
  fill(sm,defaultRecipe);String result=BuiltInRegistries.ITEM.getKey(defaultRecipe.result().getItem()).toString();
  deniedUnchanged(h,spectator,sm,pos,result);
  var p=new Participant(l);var m=open(h,p,pos);fill(m,select(h,p,m,COIL));var stacks=copyResources(m);
  var guest=new Participant(l);at(guest,pos);
  h.assertTrue(!m.clickMenuButton(guest,0)&&sameResources(m,stacks)&&outputCount(guest,COIL)==0,"Wrong actor cannot use another participant's engineering menu");
  h.assertTrue(!m.clickMenuButton(p,-99)&&!m.clickMenuButton(p,m.recipes.size()+1)&&sameResources(m,stacks),"Invalid command IDs cannot consume parts");
  p.containerMenu=p.inventoryMenu;deniedUnchanged(h,p,m,pos,COIL);
  p.containerMenu=m;p.setPos(pos.getX()+20,pos.getY(),pos.getZ());deniedUnchanged(h,p,m,pos,COIL);at(p,pos);
  l.removeBlock(pos,false);deniedUnchanged(h,p,m,pos,COIL);
  var existing=pos.east(2);l.setBlockAndUpdate(existing,CustomMusic.COMPUTER.get().defaultBlockState());
  var c=(ComputerEntity)l.getBlockEntity(existing);c.owner=p.getUUID();at(p,existing);
  var current=new ComputerMenu(36,p.getInventory(),existing);p.containerMenu=current;
  h.assertTrue(!c.powered&&current.clickMenuButton(p,0)&&c.powered,"An already placed legacy PC remains usable");
  h.succeed();
 }

 @GameTest(template="test_empty",batch="engineering_simplification")
 public static void opaqueOldPlayerNbtSurvivesCraftSaveAndClone(GameTestHelper h){
  var l=h.getLevel();var pos=table(h);var p=new Participant(l);
  var old=new CompoundTag();old.putInt("schema",1);old.putString("unknown_future_data","do not parse or rewrite");
  p.getPersistentData().put(LEDGER_KEY,old.copy());var m=open(h,p,pos);fill(m,select(h,p,m,AMPLIFIER));
  h.assertTrue(m.clickMenuButton(p,0)&&old.equals(p.getPersistentData().get(LEDGER_KEY)),
      "Real materials unlock the recipe without reading, replacing or advancing saved research");
  var data=p.saveWithoutId(new CompoundTag());
  h.assertTrue(old.equals(data.getCompound("NeoForgeData").get(LEDGER_KEY)),"Actual player serialization retains opaque key");
  var loaded=new Participant(l,p.getUUID());loaded.load(data.copy());
  h.assertTrue(old.equals(loaded.getPersistentData().get(LEDGER_KEY)),"Actual player NBT load retains opaque old value");
  for(boolean death:new boolean[]{true,false}){
   var clone=new Participant(l,p.getUUID());NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(clone,p,death));
   h.assertTrue(old.equals(clone.getPersistentData().get(LEDGER_KEY)),"Legacy data survives respawn/End return without a research decoder");
  }
  var target=new Participant(l);target.getPersistentData().putString(LEDGER_KEY,"Unknown legacy storage format");
  NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(target,p,true));
  h.assertTrue(target.getPersistentData().getString(LEDGER_KEY).equals("Unknown legacy storage format"),"Existing unknown target value is never overwritten");
  var fresh=new Participant(l);NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(fresh,new Participant(l),true));
  h.assertTrue(!fresh.getPersistentData().contains(LEDGER_KEY),"Fresh players receive no new ledger");
  h.succeed();
 }

 @GameTest(template="test_empty",batch="engineering_simplification")
 public static void recipeReloadRejectsStaleMenusAndRetiredOutputAliases(GameTestHelper h){
  var l=h.getLevel();var pos=table(h);var p=new Participant(l);var menu=open(h,p,pos);var starter=select(h,p,menu,COIL);fill(menu,starter);
  var manager=l.getRecipeManager();List<RecipeHolder<?>> original=List.copyOf(manager.getRecipes());
  try{
   List<RecipeHolder<?>> replacement=new ArrayList<>(original);replacement.removeIf(r->r.id().equals(id(COIL)));
   replacement.add(new RecipeHolder<>(id(COIL),new EngineeringRecipe(starter.category(),starter.materials(),new ItemStack(item(AMPLIFIER)))));
   manager.replaceRecipes(replacement);
   deniedUnchanged(h,p,menu,pos,AMPLIFIER);
   h.assertTrue(outputCount(p,COIL)==0,"Stale holder cannot craft removed original result");
   menu.parts.clearContent();menu=open(h,p,pos);var real=select(h,p,menu,COIL);fill(menu,real);
   h.assertTrue(real.result().is(item(AMPLIFIER))&&menu.clickMenuButton(p,0)&&outputCount(p,AMPLIFIER)==1,
      "Fresh menu uses actual replacement recipe with real costs and output");
   replacement.removeIf(r->r.id().equals(id(COIL)));manager.replaceRecipes(replacement);
   deniedUnchanged(h,p,menu,pos,AMPLIFIER);
   h.assertTrue(menu.selected()==null,"Removed recipe yields no stale selected recipe");
   replacement.add(new RecipeHolder<>(id(COIL),new EngineeringRecipe(starter.category(),starter.materials(),new ItemStack(Items.COMPASS))));manager.replaceRecipes(replacement);
   menu.parts.clearContent();menu=open(h,p,pos);fill(menu,select(h,p,menu,COIL));
   h.assertTrue(menu.clickMenuButton(p,0)&&p.getInventory().countItem(Items.COMPASS)==1,"Ordinary custom datapack output remains usable");
   h.assertTrue(menu.recipes.stream().filter(r->r.value().result().is(CustomMusic.COMPUTER_ITEM.get())).count()==2,
       "Both reviewed standalone PC recipes are available again");
   for(String name:List.of("computer_tower", "computer_monitor", "portable_laptop", "dj_controller", "cinema_light", "schedule_controller", "wireless_transmitter", "wireless_receiver")){
    String retired="custommusic:"+name;
    // Start from a real affordable recipe each time. Its stale menu must not use
    // either its old output or an arbitrary replacement with a retired result.
    replacement.removeIf(r->r.id().equals(id(COIL)));
    replacement.add(new RecipeHolder<>(id(COIL),new EngineeringRecipe(starter.category(),starter.materials(),new ItemStack(Items.COMPASS))));
    manager.replaceRecipes(replacement);
    menu.parts.clearContent();p.getInventory().clearContent();menu=open(h,p,pos);fill(menu,select(h,p,menu,COIL));
    h.assertTrue(menu.ready(),"Actual payable recipe before reload: "+name);
    replacement.removeIf(r->r.id().equals(id(COIL)));
    replacement.add(new RecipeHolder<>(id(COIL),new EngineeringRecipe(starter.category(),starter.materials(),new ItemStack(item(retired)))));
    manager.replaceRecipes(replacement);
    deniedUnchanged(h,p,menu,pos,retired);
    h.assertTrue(menu.selected()==null,"Old selected recipe cannot resolve retired alias: "+name);
    menu.parts.clearContent();menu=open(h,p,pos);
    h.assertTrue(menu.recipes.stream().noneMatch(r->r.id().equals(id(COIL))||r.value().result().is(item(retired))),
       "Known recipe and arbitrary output alias hidden: "+name);
   }
  }finally{manager.replaceRecipes(original);}
  h.succeed();
 }

 @GameTest(template="test_empty",batch="engineering_simplification")
 public static void fullInventoryOutputDropExactlyOnce(GameTestHelper h){
  var l=h.getLevel();var pos=table(h);var p=new Participant(l);var menu=open(h,p,pos);var coil=select(h,p,menu,COIL);fill(menu,coil);int batch=coil.result().getCount();
  for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
  long before=outputDrops(l,pos,COIL);
  h.assertTrue(menu.clickMenuButton(p,0)&&menu.parts.isEmpty()&&outputCount(p,COIL)==0&&outputDrops(l,pos,COIL)==before+batch,
     "Actual craft with full inventory drops exactly one full batch");
  deniedUnchanged(h,p,menu,pos,COIL);
  h.succeed();
 }
}
