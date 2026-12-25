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
import ru.custommusic.TechnologyProgression.Actor;
import ru.custommusic.TechnologyProgression.Fact;
import ru.custommusic.TechnologyProgression.FactKind;
import ru.custommusic.TechnologyProgression.GateStatus;
import ru.custommusic.TechnologyProgression.Ledger;
import ru.custommusic.TechnologyProgression.Mode;

import java.util.*;
import java.util.function.Consumer;

/** Actual engineering menu/recipe manager and authoritative progression persistence.
 * Standalone native synthetic players/world fixtures; no client or media service is used. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class EngineeringProgressionGameTests {
 private static final String AMPLIFIER="custommusic:audio_amplifier",SMALL="custommusic:small_speaker",COIL="custommusic:coil",LEDGER_KEY="custommusic:engineering_progression";
 private static ResourceLocation id(String key){return ResourceLocation.parse(key);}
 private static Item item(String key){return BuiltInRegistries.ITEM.get(id(key));}
 /** Genuine ServerPlayer (not FakePlayer); client menu delivery is replaced by local construction.
  * Default actor is genuinely non-fake; the explicit automation flag exercises providers that opt into NeoForge's fake-player contract. */
 private static final class Participant extends ServerPlayer {
  boolean creative,spectator,automation;
  Participant(ServerLevel level,UUID uuid){super(level.getServer(),level,new GameProfile(uuid,"progressTest"),ClientInformation.createDefault());}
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
 private static Ledger ledger(GameTestHelper h,ServerPlayer p){var ledger=ProgressionService.ledger(p);h.assertTrue(ledger!=null,"Fixture ledger is valid");return ledger;}
 private static boolean fact(Ledger ledger,FactKind kind,String subject){return ledger.facts().contains(new Fact(kind,subject));}
 private static GateStatus gate(ServerPlayer player,String result){return ProgressionService.gate(player,result).status();}
 private static ProgressionNetwork.Snapshot snapshot(GameTestHelper h,ServerPlayer player,int menu,long nonce){
  var source=ProgressionNetwork.snapshot(player,new ProgressionNetwork.Request(menu,nonce));
  h.assertTrue(source!=null&&source.menuId()==menu&&source.nonce()==nonce,"Actual self-only progress response correlates to requested menu/nonce");
  var buffer=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
  try{ProgressionNetwork.Snapshot.CODEC.encode(buffer,source);var decoded=ProgressionNetwork.Snapshot.CODEC.decode(buffer);
   h.assertTrue(decoded.equals(source)&&buffer.readableBytes()==0,"Actual bounded native progression codec round trip");return decoded;
  }finally{buffer.release();}
 }
 private static void mode(GameTestHelper h,Mode chosen,Runnable test){
  var server=h.getLevel().getServer();var storage=server.overworld().getDataStorage();var old=ProgressionWorldMode.current(server);
  // Synchronous fixture only: restore the exact original saved-data instance even if assertions throw.
  storage.set(ProgressionWorldMode.DATA_NAME,ProgressionWorldMode.create(chosen));
  try{h.assertTrue(ProgressionWorldMode.current(server).mode()==chosen,"Actual world mode is latched for this fixture");test.run();}
  finally{storage.set(ProgressionWorldMode.DATA_NAME,old);}
 }
 private static void deniedUnchanged(GameTestHelper h,ServerPlayer p,EngineeringMenu menu,BlockPos pos,String result){
  var before=copyResources(menu);int count=outputCount(p,result);long drops=outputDrops(h.getLevel(),pos,result);
  var previous=ledger(h,p);
  h.assertTrue(!menu.clickMenuButton(p,0),"Denied craft must return false");
  h.assertTrue(sameResources(menu,before)&&outputCount(p,result)==count&&outputDrops(h.getLevel(),pos,result)==drops,"Denied craft consumes no staged/inventory stack and grants/drops no output");
  var after=ledger(h,p);
  h.assertTrue(after.facts().containsAll(previous.facts())&&after.completed().containsAll(previous.completed())&&after.unlocked().containsAll(previous.unlocked())
       &&after.facts().stream().filter(f->f.kind()==FactKind.ITEM_CRAFTED).allMatch(previous.facts()::contains),
       "Denied attempt creates no crafted evidence and loses no existing knowledge; legitimate owned-item discovery may still occur");
 }

 @GameTest(template="test_empty",batch="engineering_progression")
 public static void genuinePriorCraftUnlocksFullMaterialGateAndPlayersRemainSeparate(GameTestHelper h){
  mode(h,Mode.GATED,()->{
   var l=h.getLevel();var pos=table(h);var a=new Participant(l);var b=new Participant(l);
   h.assertTrue(ProgressionService.actor(a)==Actor.SURVIVAL&&ProgressionService.actor(b)==Actor.SURVIVAL,"Both actual ServerPlayer fixtures are survival participants");
   var ma=open(h,a,pos);
   h.assertTrue(fact(ledger(h,a),FactKind.TABLE_USED,"custommusic:engineering_table")&&ledger(h,a).completed().contains("custommusic:workshop"),
        "Opening the actual valid engineering menu records a real workshop visit");
   var amplifier=select(h,a,ma,AMPLIFIER);fill(ma,amplifier);
   h.assertTrue(amplifier.consumption(ma.resources())!=null,"Full actual amplifier material requirements are satisfied");
   var lockedMaterials=copyResources(ma);
   deniedUnchanged(h,a,ma,pos,AMPLIFIER);
   var before=ledger(h,a);
   h.assertTrue(gate(a,AMPLIFIER)==GateStatus.LOCKED&&ProgressionService.gate(a,AMPLIFIER).missingMilestones().contains("custommusic:personal_sound")&&!fact(before,FactKind.ITEM_CRAFTED,AMPLIFIER)
        &&!before.completed().contains("custommusic:personal_sound"),"Missing personal sound milestone locks real amplifier output, even with full materials");
   h.assertTrue(sameResources(ma,lockedMaterials),"Every original full-material stack survived the locked attempt");
   var lockedView=snapshot(h,a,ma.containerId,1001);
   h.assertTrue(lockedView.progressAvailable()&&lockedView.mode()==ProgressionNetwork.Mode.GATED&&lockedView.stages().size()==30&&lockedView.gates().size()==48
        &&lockedView.gate(AMPLIFIER).status()==GateStatus.LOCKED,"Actual native self-view reports exact bounded manifest and authoritative locked status");
   h.assertTrue(ProgressionNetwork.snapshot(a,new ProgressionNetwork.Request(ma.containerId+1,1002))==null,"Wrong current table menu yields no progression snapshot");

   // Keep the exact original amplifier materials physically in the player's inventory.
   // Separate real small-speaker ingredients go into staged slots for the earlier craft.
   Map<Item,Integer> originalCounts=new HashMap<>();
   for(int i=0;i<6;i++){
    var stack=ma.parts.removeItemNoUpdate(i);if(stack.isEmpty())continue;
    originalCounts.merge(stack.getItem(),stack.getCount(),Integer::sum);
    h.assertTrue(a.getInventory().add(stack)&&stack.isEmpty(),"Move existing full amplifier stack to inventory without recreating it");
   }
   ma.parts.setChanged();
   // A real successful earlier engineering craft, not a forged evidence packet or seeded ledger.
   var speaker=select(h,a,ma,SMALL);fill(ma,speaker);
   h.assertTrue(speaker.consumption(ma.resources())!=null&&ma.clickMenuButton(a,0)&&outputCount(a,SMALL)==1,"Eligible real small speaker craft grants output");
   var earned=ledger(h,a);
   h.assertTrue(fact(earned,FactKind.ITEM_CRAFTED,SMALL)&&fact(earned,FactKind.ITEM_DISCOVERED,SMALL)&&earned.completed().contains("custommusic:personal_sound")
        &&gate(a,AMPLIFIER)==GateStatus.AVAILABLE,"Actual prior craft and discovered materials earn the missing milestone");
   deniedUnchanged(h,a,ma,pos,SMALL); // Duplicate click cannot create another result without the full small-speaker materials.
   h.assertTrue(originalCounts.entrySet().stream().allMatch(row->a.getInventory().countItem(row.getKey())==row.getValue()),
        "The earlier craft and denied repeat leave every originally locked amplifier material stack intact");

   // Same physical materials remain in the actor's inventory; no fixture refill or seeded ledger.
   amplifier=select(h,a,ma,AMPLIFIER);
   h.assertTrue(amplifier.consumption(ma.resources())!=null&&ma.clickMenuButton(a,0)&&outputCount(a,AMPLIFIER)==1,"Newly unlocked real amplifier crafts from previously locked materials");
   h.assertTrue(fact(ledger(h,a),FactKind.ITEM_CRAFTED,AMPLIFIER),"Actual granted amplifier creates a crafted fact");
   deniedUnchanged(h,a,ma,pos,AMPLIFIER);
   var unlockedView=snapshot(h,a,ma.containerId,1003);
   h.assertTrue(unlockedView.gate(AMPLIFIER).status()==GateStatus.AVAILABLE&&unlockedView.stages().stream().anyMatch(stage->stage.id().equals("custommusic:personal_sound")&&stage.completed()),"Post-craft own snapshot exposes actual newly earned stage and availability");

   var mb=open(h,b,pos);var peerAmp=select(h,b,mb,AMPLIFIER);fill(mb,peerAmp);deniedUnchanged(h,b,mb,pos,AMPLIFIER);
   h.assertTrue(gate(b,AMPLIFIER)==GateStatus.LOCKED&&!fact(ledger(h,b),FactKind.ITEM_CRAFTED,SMALL),
        "Player A's engineering progress is not leaked to B, despite their sharing a table");
   var peerView=snapshot(h,b,mb.containerId,1003);
   h.assertTrue(peerView.gate(AMPLIFIER).status()==GateStatus.LOCKED&&!peerView.stages().stream().anyMatch(stage->stage.id().equals("custommusic:personal_sound")&&stage.completed())
        &&!peerView.toString().contains(a.getUUID().toString())&&!peerView.toString().contains(b.getUUID().toString()),
        "Even equal menu IDs/nonces on different players are scoped to only their own progress and omit raw player identities");
   // The P2 amplifier contains no diaphragm. B must gain acoustics independently;
   // their untouched amplifier parts remain staged while they build one real membrane batch.
   h.assertTrue(!fact(ledger(h,b),FactKind.ITEM_DISCOVERED,"custommusic:membrane"),"Holding the amplifier kit does not invent a membrane discovery");
   var membrane=select(h,b,mb,"custommusic:membrane");
   for(var part:membrane.materials())h.assertTrue(b.getInventory().add(part.ingredient().getItems()[0].copyWithCount(part.count())),"Grant only the membrane raw materials");
   int membranes=membrane.result().getCount();
   h.assertTrue(mb.clickMenuButton(b,0)&&outputCount(b,"custommusic:membrane")==membranes
        &&fact(ledger(h,b),FactKind.ITEM_CRAFTED,"custommusic:membrane"),"B actually crafts and receives the full membrane batch");
   select(h,b,mb,AMPLIFIER);
   h.assertTrue(peerAmp.consumption(mb.resources())!=null,"B's original amplifier kit is still intact");
   deniedUnchanged(h,b,mb,pos,AMPLIFIER);
   h.assertTrue(gate(b,AMPLIFIER)==GateStatus.LOCKED&&fact(ledger(h,b),FactKind.ITEM_DISCOVERED,"custommusic:membrane")
        &&!ledger(h,b).completed().contains("custommusic:personal_sound"),"B's membrane alone does not grant earlier speaker research");
   ItemStack transferred=ItemStack.EMPTY;
   for(int i=0;i<36;i++)if(a.getInventory().getItem(i).is(item(SMALL))){transferred=a.getInventory().removeItem(i,1);break;}
   h.assertTrue(!transferred.isEmpty()&&outputCount(a,SMALL)==0&&b.getInventory().add(transferred)&&outputCount(b,SMALL)==1,"A genuinely transfers the crafted item from own inventory to B");
   mb.broadcastChanges();
   h.assertTrue(mb.clickMenuButton(b,0)&&outputCount(b,AMPLIFIER)==1,"Actual held traded prerequisite is legitimately discovered and opens B's engineering path");
   var acquired=ledger(h,b);
   h.assertTrue(fact(acquired,FactKind.ITEM_DISCOVERED,SMALL)&&!fact(acquired,FactKind.ITEM_CRAFTED,SMALL)&&fact(acquired,FactKind.ITEM_CRAFTED,AMPLIFIER),
        "Cooperative discovery grants knowledge without falsely claiming B personally crafted the traded speaker");
  });
  h.succeed();
 }

 @GameTest(template="test_empty",batch="engineering_progression")
 public static void legacyCreativeAutomationSpectatorAndWrongMenuRespectEligibility(GameTestHelper h){
  var l=h.getLevel();var pos=table(h);
  h.assertTrue(ProgressionConfig.ENGINEERING_PROGRESSION.getDefault()==Mode.LEGACY&&ProgressionWorldMode.current(l.getServer()).mode()==Mode.LEGACY,
       "Default fresh legacy world remains ungated without explicit opt-in");
  for(var selected:Mode.values()){
   var tag=ProgressionWorldMode.create(selected).save(new CompoundTag(),l.registryAccess());
   h.assertTrue(ProgressionWorldMode.load(tag,l.registryAccess()).mode()==selected,"Actual world SavedData schema retains its explicit latched mode");
  }
  var strange=new CompoundTag();strange.putInt("schema",987);strange.putString("preserve","unknown world latch");
  var invalid=ProgressionWorldMode.load(strange,l.registryAccess());
  h.assertTrue(invalid.mode()==null&&!invalid.isDirty()&&strange.equals(invalid.save(new CompoundTag(),l.registryAccess())),
       "Unknown saved world mode is not inferred, rewritten, or silently switched to GATED");
  mode(h,Mode.LEGACY,()->{
   var p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"progressLegacy"));at(p,pos);
   var menu=new EngineeringMenu(32,p.getInventory(),pos);p.containerMenu=menu;
   var recipe=select(h,p,menu,AMPLIFIER);fill(menu,recipe);
   h.assertTrue(menu.clickMenuButton(p,0)&&outputCount(p,AMPLIFIER)==1,"Legacy automation and existing recipes remain compatible");
   h.assertTrue(ledger(h,p).facts().isEmpty(),"Fake legacy craft cannot become survival progress");
   var legacyPlayer=new Participant(l);var legacyMenu=open(h,legacyPlayer,pos);fill(legacyMenu,select(h,legacyPlayer,legacyMenu,AMPLIFIER));
   h.assertTrue(legacyMenu.clickMenuButton(legacyPlayer,0)&&outputCount(legacyPlayer,AMPLIFIER)==1&&fact(ledger(h,legacyPlayer),FactKind.ITEM_CRAFTED,AMPLIFIER),
        "Ordinary legacy survival crafting remains available even before personal sound research, while actual craft can still be learned");
  });
  mode(h,Mode.GATED,()->{
   var creative=new Participant(l);creative.creative=true;var cm=open(h,creative,pos);fill(cm,select(h,creative,cm,AMPLIFIER));
   h.assertTrue(ProgressionService.actor(creative)==Actor.CREATIVE&&cm.clickMenuButton(creative,0)&&outputCount(creative,AMPLIFIER)==1,"Real creative bypasses research gate");
   var creativeView=snapshot(h,creative,cm.containerId,9988);
   h.assertTrue(ledger(h,creative).facts().isEmpty()&&creativeView.creative()&&creativeView.gate(AMPLIFIER).status()==GateStatus.AVAILABLE,
        "Creative bypass is shown explicitly but does not earn discovery or craft evidence");
   var fake=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"progressFake"));at(fake,pos);var fm=new EngineeringMenu(33,fake.getInventory(),pos);fake.containerMenu=fm;
   fill(fm,select(h,fake,fm,AMPLIFIER));h.assertTrue(ProgressionService.actor(fake)==Actor.AUTOMATION,"Actual FakePlayer stays non-survival automation");
   deniedUnchanged(h,fake,fm,pos,AMPLIFIER);fill(fm,select(h,fake,fm,COIL));deniedUnchanged(h,fake,fm,pos,COIL);
   h.assertTrue(ledger(h,fake).facts().isEmpty()&&ProgressionNetwork.snapshot(fake,new ProgressionNetwork.Request(-1,987))==null,
        "Blocked fake actor cannot gain survival progress or request a personal progression view");
   var flagged=new Participant(l);flagged.automation=true;var flaggedMenu=open(h,flagged,pos);fill(flaggedMenu,select(h,flagged,flaggedMenu,COIL));
   h.assertTrue(ProgressionService.actor(flagged)==Actor.AUTOMATION,"Non-FakePlayer provider declaring NeoForge isFakePlayer is also automation");
   deniedUnchanged(h,flagged,flaggedMenu,pos,COIL);
   h.assertTrue(ledger(h,flagged).facts().isEmpty()&&ProgressionNetwork.snapshot(flagged,new ProgressionNetwork.Request(-1,988))==null,
        "Flagged automation cannot gain survival research or request a private self progression view");

   var spectator=new Participant(l);spectator.spectator=true;at(spectator,pos);var sm=new EngineeringMenu(34,spectator.getInventory(),pos);spectator.containerMenu=sm;
   var defaultRecipe=sm.selected();h.assertTrue(defaultRecipe!=null,"Default recipe exists before attempted spectator click");
   fill(sm,defaultRecipe);String spectatorResult=ProgressionService.itemId(defaultRecipe.result());
   h.assertTrue(ProgressionService.actor(spectator)==Actor.SPECTATOR,"Spectator is not a survival actor");
   h.assertTrue(ledger(h,spectator).facts().isEmpty(),"Spectator fixture starts without any prior survival credit");
   deniedUnchanged(h,spectator,sm,pos,spectatorResult);
   h.assertTrue(ledger(h,spectator).facts().isEmpty(),"Spectator attempt adds no research or craft credit");

   var p=new Participant(l);var m=open(h,p,pos);fill(m,select(h,p,m,COIL));var stacks=copyResources(m);var guest=new Participant(l);at(guest,pos);
   h.assertTrue(!m.clickMenuButton(guest,0)&&sameResources(m,stacks)&&outputCount(guest,COIL)==0,"Wrong actor cannot use another participant's engineering menu");
   p.containerMenu=p.inventoryMenu;deniedUnchanged(h,p,m,pos,COIL);
   h.assertTrue(ProgressionNetwork.snapshot(p,new ProgressionNetwork.Request(m.containerId,654))==null
        &&snapshot(h,p,-1,655).menuId()==-1,"Closed table view is denied while own handbook view remains available");
   p.containerMenu=m;p.setPos(pos.getX()+20,pos.getY(),pos.getZ());deniedUnchanged(h,p,m,pos,COIL);at(p,pos);
   h.assertTrue(!fact(ledger(h,p),FactKind.ITEM_CRAFTED,COIL),"Wrong current menu and remote actor never grant craft evidence");

   // Gating is about new engineering recipes, not the right to use existing equipment.
   var existing=pos.east(2);l.setBlockAndUpdate(existing,CustomMusic.COMPUTER.get().defaultBlockState());var c=(ComputerEntity)l.getBlockEntity(existing);c.owner=p.getUUID();
   at(p,existing);var current=new ComputerMenu(36,p.getInventory(),existing);p.containerMenu=current;
   h.assertTrue(!c.powered&&current.clickMenuButton(p,0)&&c.powered,"Unresearched participant can still use an existing computer in a gated world");
  });
  h.succeed();
 }

 @GameTest(template="test_empty",batch="engineering_progression")
 public static void playerLedgerSurvivesActualNbtAndCloneWhileCorruptionIsPreserved(GameTestHelper h){
  mode(h,Mode.GATED,()->{
   var l=h.getLevel();var pos=table(h);var p=new Participant(l);var menu=open(h,p,pos);
   var coil=select(h,p,menu,COIL);fill(menu,coil);int batch=coil.result().getCount();
   h.assertTrue(menu.clickMenuButton(p,0)&&menu.parts.isEmpty()&&outputCount(p,COIL)==batch,"Eligible starter craft consumes exactly one kit and grants the entire batch before persistence");
   deniedUnchanged(h,p,menu,pos,COIL);
   var original=ledger(h,p);h.assertTrue(fact(original,FactKind.ITEM_CRAFTED,COIL)&&original.completed().contains("custommusic:wirework"),"Actual starter craft establishes persisted wirework knowledge");
   var data=p.saveWithoutId(new CompoundTag());
   h.assertTrue(data.getCompound("NeoForgeData").contains(LEDGER_KEY,10),"Actual player serialization includes the server-owned progression compound");
   var loaded=new Participant(l,p.getUUID());loaded.load(data.copy());
   h.assertTrue(original.equals(ledger(h,loaded)),"Real player NBT serialization and load preserve all immutable earned progression");
   for(boolean death:new boolean[]{true,false}){
    var clone=new Participant(l,p.getUUID());
    NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(clone,p,death));
    h.assertTrue(original.equals(ledger(h,clone)),"Actual player clone event preserves earned knowledge for "+(death?"death":"dimension return"));
   }
   var fresh=new Participant(l);h.assertTrue(ledger(h,fresh).facts().isEmpty(),"Unrelated new player with no ledger starts empty, not another player's progress");

   var bad=new CompoundTag();bad.putInt("schema",999);bad.putString("preserve","unrecognized schema fixture");
   var corrupt=new Participant(l);corrupt.getPersistentData().put(LEDGER_KEY,bad.copy());
   var unavailable=open(h,corrupt,pos);var r=select(h,corrupt,unavailable,AMPLIFIER);fill(unavailable,r);
   var unavailableView=snapshot(h,corrupt,unavailable.containerId,7654);
   h.assertTrue(ProgressionService.ledger(corrupt)==null&&ProgressionService.gate(corrupt,AMPLIFIER).status()==GateStatus.PROGRESS_UNAVAILABLE
        &&!unavailableView.progressAvailable()&&unavailableView.stages().isEmpty()&&unavailableView.gates().isEmpty(),
        "Unknown ledger is explicitly unavailable in actual self snapshot, rather than an invented new player or silently reset research");
   h.assertTrue(unavailable.clickMenuButton(corrupt,0)&&outputCount(corrupt,AMPLIFIER)==1,
        "Documented compatibility fallback preserves crafting with an unavailable ledger, not proof of an earned unlock");
   h.assertTrue(bad.equals(corrupt.getPersistentData().getCompound(LEDGER_KEY))&&ProgressionService.ledger(corrupt)==null,
        "Compatibility craft preserves malformed/unknown raw ledger instead of overwriting it or forging new knowledge");
   NeoForge.EVENT_BUS.post(new PlayerEvent.Clone(corrupt,p,true));
   h.assertTrue(bad.equals(corrupt.getPersistentData().getCompound(LEDGER_KEY)),"Clone must not overwrite an existing unknown target ledger");
  });
  h.succeed();
 }

 @GameTest(template="test_empty",batch="engineering_progression")
 public static void staleRecipeIdCannotBypassActualResultGateAfterReload(GameTestHelper h){
  mode(h,Mode.GATED,()->{
   var l=h.getLevel();var pos=table(h);var p=new Participant(l);var menu=open(h,p,pos);var starter=select(h,p,menu,COIL);fill(menu,starter);
   var manager=l.getRecipeManager();List<RecipeHolder<?>> original=List.copyOf(manager.getRecipes());
   try{
    List<RecipeHolder<?>> replacement=new ArrayList<>(original);replacement.removeIf(r->r.id().equals(id(COIL)));
    // Same cached recipe id, same sufficient materials, but a new genuinely gated result.
    replacement.add(new RecipeHolder<>(id(COIL),new EngineeringRecipe(starter.category(),starter.materials(),new ItemStack(item(AMPLIFIER)))));
    manager.replaceRecipes(replacement);
    deniedUnchanged(h,p,menu,pos,AMPLIFIER);
    h.assertTrue(outputCount(p,COIL)==0,"Stale holder cannot craft its removed original output either");
    menu.parts.clearContent();menu=open(h,p,pos);var real=select(h,p,menu,COIL);fill(menu,real);
    h.assertTrue(real.result().is(item(AMPLIFIER))&&real.consumption(menu.resources())!=null,"Fresh menu uses changed actual result and full actual materials from current RecipeManager");
    deniedUnchanged(h,p,menu,pos,AMPLIFIER);
    h.assertTrue(gate(p,AMPLIFIER)==GateStatus.LOCKED,"Gating applies to resolved result item, never a formerly starter recipe id");
    replacement.removeIf(r->r.id().equals(id(COIL)));manager.replaceRecipes(replacement);
    deniedUnchanged(h,p,menu,pos,AMPLIFIER);
    h.assertTrue(menu.selected()==null,"Removed recipe yields no stale current recipe");
    // Compatibility: a custom datapack result outside the manifest must remain available, even in GATED.
    replacement.add(new RecipeHolder<>(id(COIL),new EngineeringRecipe(starter.category(),starter.materials(),new ItemStack(Items.COMPASS))));manager.replaceRecipes(replacement);
    menu.parts.clearContent();menu=open(h,p,pos);fill(menu,select(h,p,menu,COIL));
    h.assertTrue(menu.clickMenuButton(p,0)&&p.getInventory().countItem(Items.COMPASS)==1,"Unknown current output stays compatible rather than inheriting an unrelated recipe-id restriction");
    h.assertTrue(!fact(ledger(h,p),FactKind.ITEM_CRAFTED,COIL)&&!fact(ledger(h,p),FactKind.ITEM_CRAFTED,AMPLIFIER),"Reloaded custom recipe cannot manufacture evidence for unrelated original or gated output");
   }finally{manager.replaceRecipes(original);}
  });
  h.succeed();
 }

 @GameTest(template="test_empty",batch="engineering_progression")
 public static void realFullInventoryOutputDropStillCreditsSuccessfulCraft(GameTestHelper h){
  mode(h,Mode.GATED,()->{
   var l=h.getLevel();var pos=table(h);var p=new Participant(l);var menu=open(h,p,pos);var coil=select(h,p,menu,COIL);fill(menu,coil);int batch=coil.result().getCount();
   for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.COBBLESTONE,64));
   long before=outputDrops(l,pos,COIL);
   h.assertTrue(menu.clickMenuButton(p,0)&&menu.parts.isEmpty()&&outputCount(p,COIL)==0&&outputDrops(l,pos,COIL)==before+batch,
        "Actual successful engineering craft with full inventory drops exactly one full recipe batch");
   h.assertTrue(fact(ledger(h,p),FactKind.ITEM_CRAFTED,COIL),"Successful dropped output receives real craft evidence, without inventory insertion");
   deniedUnchanged(h,p,menu,pos,COIL);
  });
  h.succeed();
 }
}
