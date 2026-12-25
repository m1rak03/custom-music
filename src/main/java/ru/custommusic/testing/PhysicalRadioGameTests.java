package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.network.AudioNetworks;

import java.util.*;
import java.util.function.Consumer;

/** Dedicated-server native physical-radio regressions. URLs are reserved, synthetic text only;
 * no client, decoder, web request, or actual playback is invoked. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class PhysicalRadioGameTests {
 private static final String A_URL="https://example.invalid/r1-station-a",B_URL="https://example.invalid/r1-station-b";
 private static final String A_NAME="R1 synthetic active A",B_NAME="R1 synthetic inactive B";
 // FakePlayer suppresses real client menus. Capture the actual block's menu request,
 // decode its position payload, and construct the production menu locally.
 private static final class Actor extends FakePlayer {
  int opens;MenuProvider opened;BlockPos openedPos;boolean spectator;
  Actor(ServerLevel level){super(level,new GameProfile(UUID.randomUUID(),"radioTest"));}
  @Override public boolean isSpectator(){return spectator;}
  @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> writer){
   if(provider==null)return OptionalInt.empty();
   opened=provider;openedPos=null;opens++;
   if(writer!=null){var b=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),serverLevel().registryAccess());
    try{writer.accept(b);if(b.isReadable())openedPos=b.readBlockPos();}finally{b.release();}}
   int id=20+opens;containerMenu=provider.createMenu(id,getInventory(),this);return OptionalInt.of(id);
  }
 }
 private static final List<Direction> FACINGS=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
 private static void near(Actor actor,BlockPos p,Direction front){
  actor.setPos(p.getX()+.5+1.6*front.getStepX(),p.getY(),p.getZ()+.5+1.6*front.getStepZ());
 }
 private static MusicEntity placeRadio(ServerLevel l,BlockPos p,Direction facing){
  l.setBlockAndUpdate(p,CustomMusic.RADIO.get().defaultBlockState().setValue(MusicBlock.FACING,facing));
  return (MusicEntity)l.getBlockEntity(p);
 }
 private static BlockHitResult point(BlockPos p,Direction face,double x,double y,double z){
  return new BlockHitResult(new Vec3(p.getX()+x,p.getY()+y,p.getZ()+z),face,p,false);
 }
 // Independent pixel-to-world mapping: do not use the target classifier itself
 // to generate these targets, or a mirrored classifier could validate its own bug.
 private static BlockHitResult front(BlockPos p,Direction facing,double uPx,double vPx){double u=uPx/32,y=1-vPx/32;
  return switch(facing){
   case NORTH->point(p,facing,1-u,y,0);case EAST->point(p,facing,1,y,1-u);
   case SOUTH->point(p,facing,u,y,1);case WEST->point(p,facing,0,y,u);
   default->throw new IllegalArgumentException("Not a radio front");
  };
 }
 private static BlockHitResult antenna(BlockPos p,Direction facing){double u=27/32d,d=27/32d;
  return switch(facing){
   case NORTH->point(p,Direction.UP,1-u,1,d);case EAST->point(p,Direction.UP,1-d,1,1-u);
   case SOUTH->point(p,Direction.UP,u,1,1-d);case WEST->point(p,Direction.UP,d,1,u);
   default->throw new IllegalArgumentException("Not a radio front");
  };
 }
 private static BlockHitResult preset(BlockPos p,Direction facing,int slot){return front(p,facing,6+7*slot,23);}
 private static InteractionResult click(ServerLevel l,Actor actor,BlockHitResult hit){
  return l.getBlockState(hit.getBlockPos()).useWithoutItem(l,actor,hit);
 }
 private static void physical(GameTestHelper h,Actor actor,BlockHitResult hit){int opens=actor.opens;
  h.assertTrue(click(h.getLevel(),actor,hit).consumesAction()&&actor.opens==opens,"Physical control consumes interaction without opening a different menu");
 }
 private static void fallback(GameTestHelper h,Actor actor,MusicEntity radio,BlockHitResult hit){int opens=actor.opens;
  h.assertTrue(click(h.getLevel(),actor,hit).consumesAction()&&actor.opens==opens+1&&actor.opened==radio&&radio.getBlockPos().equals(actor.openedPos)
       &&actor.containerMenu instanceof MusicMenu menu&&menu.entity==radio,"Fallback opens exact existing MusicMenu for the current block");
 }
 private record Transport(boolean playing,String url,String name,int frequency,int revision,long offset,long started){
  static Transport of(MusicEntity e){return new Transport(e.playing,e.radioUrl,e.radioName,e.radioFrequency,e.revision,e.offsetMs,e.startedTick);}
 }
 private static CompoundTag saved(ServerLevel l,MusicEntity e){return e.saveWithoutMetadata(l.registryAccess()).copy();}

 @GameTest(template="test_empty",batch="physical_radio")
 public static void realPanelClicksRotateWithEveryFrontAndKeepMenuFallback(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var actor=new Actor(l);
  for(var facing:FACINGS){
   l.removeBlock(p,false);var radio=placeRadio(l,p,facing);near(actor,p,facing);
   radio.action(5,50);var transport=Transport.of(radio);int opens=actor.opens;
   physical(h,actor,front(p,facing,5.5,15));
   h.assertTrue(radio.volumePercent==45&&transport.equals(Transport.of(radio)),"Viewer-left knob lowers volume without changing playback in "+facing);
   physical(h,actor,front(p,facing,9.5,15));
   h.assertTrue(radio.volumePercent==50&&transport.equals(Transport.of(radio)),"Viewer-right knob raises volume without restart in "+facing);
   h.assertTrue(actor.opens==opens,"No menu opened by assigned controls");
   radio.action(5,0);physical(h,actor,front(p,facing,5.5,15));
   h.assertTrue(radio.volumePercent==0&&transport.equals(Transport.of(radio)),"Lower volume limit is a no-op, not a reconnect");
   radio.action(5,100);physical(h,actor,front(p,facing,9.5,15));
   h.assertTrue(radio.volumePercent==100&&transport.equals(Transport.of(radio)),"Upper volume limit is a no-op, not a reconnect");
   physical(h,actor,front(p,facing,16,15));physical(h,actor,preset(p,facing,0));
   h.assertTrue(!radio.playing&&transport.equals(Transport.of(radio)),"Untuned power and empty preset cannot start a source or advance revision");
   h.assertTrue(!radio.radioAntennaExtended(),"Fresh radio has retracted antenna");
   physical(h,actor,antenna(p,facing));
   h.assertTrue(radio.radioAntennaExtended()&&transport.equals(Transport.of(radio)),"Top back-right latch extends only cosmetic state in "+facing);
   physical(h,actor,antenna(p,facing));
   h.assertTrue(!radio.radioAntennaExtended()&&transport.equals(Transport.of(radio)),"Same latch retracts without touching source");

   var before=saved(l,radio);
   fallback(h,actor,radio,front(p,facing,1,1));
   fallback(h,actor,radio,front(p,facing.getOpposite(),5.5,15));
   fallback(h,actor,radio,front(p,FACINGS.get((FACINGS.indexOf(facing)+1)%FACINGS.size()),5.5,15));
   fallback(h,actor,radio,point(p,Direction.UP,.5,1,.5));
   actor.setShiftKeyDown(true);fallback(h,actor,radio,front(p,facing,5.5,15));actor.setShiftKeyDown(false);
   actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STICK,3));
   fallback(h,actor,radio,front(p,facing,5.5,15));
   h.assertTrue(actor.getMainHandItem().is(Items.STICK)&&actor.getMainHandItem().getCount()==3,"Existing held items are never consumed by menu fallback");
   actor.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
   h.assertTrue(before.equals(saved(l,radio)),"Blank/back/side/top/non-preset sneaking and held-item clicks never modify radio NBT");
  }
  // Shared MusicBlock still opens old interfaces on player/writer, even in a radio control's coordinates.
  for(var block:List.of(CustomMusic.PLAYER.get(),CustomMusic.WRITER.get())){
   l.removeBlock(p,false);l.setBlockAndUpdate(p,block.defaultBlockState());var music=(MusicEntity)l.getBlockEntity(p);near(actor,p,Direction.NORTH);
   var before=saved(l,music);fallback(h,actor,music,front(p,Direction.NORTH,5.5,15));
   h.assertTrue(before.equals(saved(l,music))&&!music.radio(),"Physical radio controls never change a player or writer");
  }
  h.succeed();
 }


 @GameTest(template="test_empty",batch="physical_radio")
 public static void frontLeadDoesNotCullCabinetControls(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,2,2));var actor=new Actor(l);
  for(var f:FACINGS){
   var r=placeRadio(l,p,f);var n=p.relative(f);near(actor,p,f);
   l.setBlockAndUpdate(n,CustomMusic.AUDIO_CABLE.get().defaultBlockState().setValue(AudioCableBlock.CONNECTIONS.get(f.getOpposite()),true));
   h.assertTrue(ExteriorPanelSpace.visible(l,p,f),"Front cable leaves the rest of the panel visible "+f);
   // Tap the volume knob away from the cable's footprint using a world ray, not a constructed hit.
   var target=front(p,f,5.5,15).getLocation();
   var normal=Vec3.atLowerCornerOf(f.getNormal());
   var ray=l.clip(new net.minecraft.world.level.ClipContext(target.add(normal.scale(1.8)),target.subtract(normal.scale(.1)),net.minecraft.world.level.ClipContext.Block.OUTLINE,net.minecraft.world.level.ClipContext.Fluid.NONE,actor));
   h.assertTrue(ray.getBlockPos().equals(p)&&ray.getDirection()==f,"Adjacent lead does not steal this physical hit "+f);
   r.action(5,50);physical(h,actor,ray);h.assertTrue(r.volumePercent==45,"Actual world ray turns the knob behind cable "+f);
   l.setBlockAndUpdate(n,Blocks.STONE.defaultBlockState());
   h.assertTrue(!ExteriorPanelSpace.visible(l,p,f),"Opaque full stone still hides the panel "+f);
   l.removeBlock(n,false);l.removeBlock(p,false);
  }
  h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_radio")
 public static void adjustFreshlyPlacedRadioWithoutSwitchingTheCreativeHotbar(GameTestHelper h){
  var l=h.getLevel();var pos=h.absolutePos(new BlockPos(2,1,2));var actor=new Actor(l);
  actor.getAbilities().instabuild=true;
  actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(CustomMusic.RADIO_ITEM.get(),4));
  for(var dir:FACINGS){
   var radio=placeRadio(l,pos,dir);near(actor,pos,dir);
   radio.action(5,50);physical(h,actor,front(pos,dir,5.5,15));
   h.assertTrue(radio.volumePercent==45&&actor.getMainHandItem().getCount()==4,"Matching block in main hand turns knob without consuming/placing "+dir);
   actor.setShiftKeyDown(true);
   h.assertTrue(!ExteriorControlHand.canOperate(actor,radio.getBlockState()),"Sneak-with-block is reserved for normal placement");
   actor.setShiftKeyDown(false);l.removeBlock(pos,false);
  }h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_radio")
 public static void freshTunerAndRaisedTopButtonsWorkFromAllFourSides(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var actor=new Actor(l);
  for(var f:FACINGS){
   l.removeBlock(p,false);var r=placeRadio(l,p,f);near(actor,p,f);
   var old=Transport.of(r);physical(h,actor,front(p,f,27,16));
   h.assertTrue(r.radioFrequency==876&&r.getUpdateTag(l.registryAccess()).getInt("radioFrequency")==876,"Fresh knob updates tracked frequency "+f);
   physical(h,actor,front(p,f,16,7));
   h.assertTrue(r.radioFrequency==978&&!r.playing&&r.radioUrl.isEmpty()&&r.revision==old.revision(),"Clicking the glass moves the needle without inventing a station "+f);
   // One installed station, two independently addressed buttons. Hit via the stock full-cube ray shape.
   r.tuneRadio(A_URL,A_NAME,910);r.action(7,0);actor.setShiftKeyDown(true);
   double u=13/32d,d=5/32d;
   var top=switch(f){case NORTH->point(p,Direction.UP,1-u,1,d);case EAST->point(p,Direction.UP,1-d,1,1-u);
      case SOUTH->point(p,Direction.UP,u,1,1-d);case WEST->point(p,Direction.UP,d,1,u);default->throw new AssertionError();};
   physical(h,actor,top);actor.setShiftKeyDown(false);
   r.tuneRadio(B_URL,B_NAME,1010);r.action(7,0);physical(h,actor,top);
   h.assertTrue(r.radioFrequency==910&&r.radioSelectedPreset()==1&&!r.playing,"Top key recalls actual saved source and stays depressed "+f);
  }
  h.succeed();
 }
 private static void store(GameTestHelper h,Actor actor,MusicEntity radio,int slot,String url,String name,int frequency){
  radio.tuneRadio(url,name,frequency);radio.action(7,0); // Server metadata only, no client playback.
  var transport=Transport.of(radio);actor.setShiftKeyDown(true);physical(h,actor,preset(radio.getBlockPos(),radio.getBlockState().getValue(MusicBlock.FACING),slot));actor.setShiftKeyDown(false);
  h.assertTrue((radio.radioPresetMask()&(1<<slot))!=0&&transport.equals(Transport.of(radio)),"Explicit save changes only bounded slot state, not requested power or playback revision/timeline");
 }
 private static void recall(GameTestHelper h,Actor actor,MusicEntity radio,int slot){physical(h,actor,preset(radio.getBlockPos(),radio.getBlockState().getValue(MusicBlock.FACING),slot));}

 @GameTest(template="test_empty",batch="physical_radio")
 public static void physicalPresetsTuneOnlyStoredMetadataAndPreserveTransport(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var actor=new Actor(l);near(actor,p,Direction.NORTH);
  var radio=placeRadio(l,p,Direction.NORTH);
  store(h,actor,radio,0,A_URL,A_NAME,900);
  store(h,actor,radio,2,B_URL,B_NAME,1050);
  h.assertTrue(radio.radioPresetMask()==0b0101&&!radio.playing,"Only two explicitly saved presets exist, no automatic catalog access or playback");
  var b=Transport.of(radio);recall(h,actor,radio,1);
  h.assertTrue(b.equals(Transport.of(radio))&&radio.radioPresetMask()==0b0101,"Empty key cannot discover, tune or start another station");
  recall(h,actor,radio,0);
  h.assertTrue(radio.radioUrl.equals(A_URL)&&radio.radioName.equals(A_NAME)&&radio.radioFrequency==900&&radio.radioSelectedPreset()==0
       &&!radio.playing&&radio.revision==b.revision()+1,"Stored A recall changes source once while preserving stopped state");
  var a=Transport.of(radio);recall(h,actor,radio,0);
  h.assertTrue(a.equals(Transport.of(radio)),"Repeated recall of current source is not an implicit retry/reconnect");
  physical(h,actor,front(p,Direction.NORTH,26,15));
  h.assertTrue(radio.radioUrl.equals(B_URL)&&radio.radioSelectedPreset()==2&&!radio.playing&&radio.revision==a.revision()+1,"Tuning knob skips empty slot to next stored preset only");
  var next=Transport.of(radio);physical(h,actor,front(p,Direction.NORTH,22,15));
  h.assertTrue(radio.radioUrl.equals(A_URL)&&radio.radioSelectedPreset()==0&&!radio.playing&&radio.revision==next.revision()+1,"Other knob half selects previous occupied preset");
  var previous=Transport.of(radio);physical(h,actor,front(p,Direction.NORTH,25.5,7));
  h.assertTrue(radio.radioUrl.equals(B_URL)&&radio.radioFrequency==1050&&radio.radioSelectedPreset()==2&&!radio.playing&&radio.revision==previous.revision()+1,"Dial chooses nearest saved virtual station, not a fabricated live stream");
  var stopped=Transport.of(radio);physical(h,actor,front(p,Direction.NORTH,16,15));
  h.assertTrue(radio.playing&&radio.revision==stopped.revision()+1,"Only explicit power action requests playback of already configured metadata");
  var playing=Transport.of(radio);recall(h,actor,radio,0);
  h.assertTrue(radio.playing&&radio.radioUrl.equals(A_URL)&&radio.revision==playing.revision()+1,"Recall while enabled preserves enabled state, one source-change revision");
  var active=Transport.of(radio);physical(h,actor,antenna(p,Direction.NORTH));physical(h,actor,front(p,Direction.NORTH,5.5,15));
  h.assertTrue(radio.radioAntennaExtended()&&active.equals(Transport.of(radio)),"Cosmetics and mixer cannot restart a requested stream or alter its clock");
  physical(h,actor,front(p,Direction.NORTH,16,15));
  h.assertTrue(!radio.playing&&radio.revision==active.revision()+1,"Explicit power off pauses and updates revision once");
  // Distinct virtual labels/frequencies for the same source must not reconnect a decoder.
  store(h,actor,radio,3,A_URL,"R1 same source alternate label",940);
  var same=Transport.of(radio);recall(h,actor,radio,0);
  h.assertTrue(radio.radioUrl.equals(A_URL)&&radio.radioName.equals(A_NAME)&&radio.radioFrequency==900&&radio.radioSelectedPreset()==0
       &&radio.revision==same.revision()&&radio.offsetMs==same.offset()&&radio.startedTick==same.started()&&radio.playing==same.playing(),
       "Same-URL preset with different saved metadata changes only label/dial/selection without reconnecting");
  h.assertTrue(radio.radioPresetMask()==0b1101,"Four-button world bank retains the third occupied slot independently");

  // Preserve ordinary GUI tuning: query-bearing existing live addresses may still be current,
  // but must not be copied into the new durable preset bank. No URL is fetched.
  fallback(h,actor,radio,front(p,Direction.NORTH,1,1));
  String queryUrl="https://example.invalid/r1-legacy?synthetic_token=not_a_real_token";
  Storage.handle(actor,new Network.Packet(6,p,"",queryUrl,995,0,"R1 legacy queried address".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
  h.assertTrue(radio.radioUrl.equals(queryUrl)&&radio.radioFrequency==995&&radio.playing,"Existing authorized MusicMenu tune behavior remains unchanged");
  var queried=saved(l,radio);actor.setShiftKeyDown(true);
  for(int slot:new int[]{1,0})h.assertTrue(MusicBlock.interactRadio(l.getBlockState(p),l,p,actor,preset(p,Direction.NORTH,slot))==MusicEntity.PanelResult.INVALID_PRESET
       &&queried.equals(saved(l,radio))&&radio.radioPresetMask()==0b1101,"Query-bearing current address cannot populate an empty slot or overwrite a private saved slot");
  actor.setShiftKeyDown(false);radio.action(7,0);recall(h,actor,radio,0);
  h.assertTrue(radio.radioUrl.equals(A_URL)&&!radio.playing&&radio.radioSelectedPreset()==0,"Previously saved station remains available and does not auto-play after invalid save");
  h.succeed();
 }

 @GameTest(template="test_empty",batch="physical_radio")
 public static void worldSaveAndPortableDropRespectPresetPrivacy(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var actor=new Actor(l);near(actor,p,Direction.NORTH);
  var radio=placeRadio(l,p,Direction.NORTH);
  // Existing speaker route receives only the ordinary tracking update, not server-only preset URLs.
  l.setBlockAndUpdate(p.east(),CustomMusic.AUDIO_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(p.east(2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  var speaker=(SpeakerEntity)l.getBlockEntity(p.east(2));
  store(h,actor,radio,0,A_URL,A_NAME,900);store(h,actor,radio,2,B_URL,B_NAME,1050);recall(h,actor,radio,0);
  radio.action(5,37);radio.action(6,6);physical(h,actor,antenna(p,Direction.NORTH));AudioNetworks.flush(l);
  h.assertTrue(p.equals(speaker.source)&&"connected".equals(speaker.networkState),"Real audio cable route fixtures expose only existing source metadata, without starting audio");
  var full=saved(l,radio);
  h.assertTrue(full.getList("radioPresets",10).size()==2&&full.toString().contains(A_URL)&&full.toString().contains(B_URL)
       &&full.toString().contains(B_NAME)&&full.getInt("radioPresetSelected")==0&&full.getBoolean("radioAntennaExtended"),
       "World persistence contains the complete bounded bank and selected slot");
  var update=radio.getUpdateTag(l.registryAccess());
  h.assertTrue(!update.contains("radioPresets")&&update.getInt("radioPresetMask")==0b0101&&update.getInt("radioPresetSelected")==0
       &&update.getBoolean("radioAntennaExtended")&&update.getString("radioUrl").equals(A_URL)&&update.getString("radioName").equals(A_NAME)
       &&!update.toString().contains(B_URL)&&!update.toString().contains(B_NAME),
       "Tracking update keeps current source as before, visual mask/selection and antenna only; inactive station address and name never synced");
  var routed=speaker.getUpdateTag(l.registryAccess()).getCompound("SourceData");
  h.assertTrue(routed.getString("radioUrl").equals(A_URL)&&!routed.contains("radioPresets")&&!routed.toString().contains(B_URL)&&!routed.toString().contains(B_NAME),
       "Actual speaker's relayed source update also omits inactive preset metadata");

  var copyPos=p.south();var copy=placeRadio(l,copyPos,Direction.SOUTH);copy.loadWithComponents(full,l.registryAccess());near(actor,copyPos,Direction.SOUTH);
  h.assertTrue(copy.radioPresetMask()==0b0101&&copy.radioSelectedPreset()==0&&copy.radioAntennaExtended()&&copy.volumePercent==37&&copy.bassDb==6
       &&copy.radioUrl.equals(A_URL)&&!copy.playing,"World save/load restores bank, mixer, selected station and antenna without activating playback");
  int revision=copy.revision;recall(h,actor,copy,2);
  h.assertTrue(copy.radioUrl.equals(B_URL)&&copy.radioName.equals(B_NAME)&&copy.radioFrequency==1050&&copy.revision==revision+1&&!copy.playing,
       "Actually reloaded placed radio can recall a private saved station, preserving off state");

  // Invalid saved rows cannot create a slot or steal an existing selected slot. No actual request is made.
  var invalid=full.copy();var bank=invalid.getList("radioPresets",10);
  bank.add(presetRow(1,"https://example.invalid/"+"a".repeat(300),"oversize",1000));
  bank.add(presetRow(3,"https://synthetic-user:synthetic-password@example.invalid/invalid","invalid",1010));
  copy.loadWithComponents(invalid,l.registryAccess());
  h.assertTrue(copy.radioPresetMask()==0b0101&&copy.radioSelectedPreset()==0&&!copy.playing,"Malformed/overlong persisted preset addresses are rejected without damaging valid slots");
  bank.add(presetRow(4,"https://example.invalid/extra-row","out of bounds",1010));
  copy.loadWithComponents(invalid,l.registryAccess());
  h.assertTrue(copy.radioPresetMask()==0&&copy.radioSelectedPreset()==-1&&!copy.playing,"Oversized malformed bank is discarded rather than expanding slots");
  var legacy=full.copy();legacy.remove("radioPresets");legacy.remove("radioPresetSelected");legacy.remove("radioPresetMask");legacy.remove("radioAntennaExtended");
  copy.loadWithComponents(legacy,l.registryAccess());
  h.assertTrue(copy.radioPresetMask()==0&&copy.radioSelectedPreset()==-1&&!copy.radioAntennaExtended()&&copy.radioUrl.equals(A_URL)
       &&copy.volumePercent==37&&copy.bassDb==6&&!copy.playing,"Legacy world saves default new fields without changing existing station/mixer");

  // The actual vanilla loot/BlockItem path: private preset bank does not become portable client-visible data.
  var drops=Block.getDrops(radio.getBlockState(),l,p,radio);
  var drop=drops.stream().filter(s->s.is(CustomMusic.RADIO_ITEM.get())).findFirst().orElseThrow();
  var data=drop.get(DataComponents.BLOCK_ENTITY_DATA);
  h.assertTrue(data!=null,"Existing radio item retains its block-entity data component");
  var portable=data.copyTag();
  h.assertTrue(!portable.contains("radioPresets")&&!portable.contains("radioPresetMask")&&!portable.contains("radioPresetSelected")
       &&!portable.toString().contains(B_URL)&&!portable.toString().contains(B_NAME)&&portable.getString("radioUrl").equals(A_URL)&&portable.getString("radioName").equals(A_NAME)
       &&portable.getBoolean("radioAntennaExtended")&&portable.getInt("volumePercent")==37&&!portable.getBoolean("playing"),
       "Portable drop redacts the saved bank entirely while preserving legacy active source, paused state, mixer and antenna");
  h.assertTrue(full.equals(saved(l,radio)),"Generating portable loot does not clear the placed world's own preset bank");
  l.removeBlock(p,false);
  var target=p.south(2);var support=target.below();l.removeBlock(target,false);l.setBlockAndUpdate(support,Blocks.STONE.defaultBlockState());
  near(actor,target,Direction.WEST);actor.setItemInHand(InteractionHand.MAIN_HAND,drop);
  var supportHit=point(support,Direction.UP,.5,1,.5);
  var result=((BlockItem)drop.getItem()).place(new BlockPlaceContext(actor,InteractionHand.MAIN_HAND,drop,supportHit));
  h.assertTrue(result.consumesAction()&&l.getBlockEntity(target) instanceof MusicEntity,"Actual BlockItem places the dropped radio into the world");
  var moved=(MusicEntity)l.getBlockEntity(target);actor.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
  h.assertTrue(moved.radio()&&moved.radioPresetMask()==0&&moved.radioSelectedPreset()==-1&&moved.radioAntennaExtended()
       &&moved.radioUrl.equals(A_URL)&&moved.radioName.equals(A_NAME)&&moved.radioFrequency==900&&moved.volumePercent==37&&moved.bassDb==6&&!moved.playing,
       "Placed portable radio restores safe legacy state, never the private preset bank or new playback intent");
  near(actor,target,moved.getBlockState().getValue(MusicBlock.FACING));var before=Transport.of(moved);recall(h,actor,moved,2);
  h.assertTrue(before.equals(Transport.of(moved))&&moved.radioPresetMask()==0,"Former inactive preset is empty on moved radio; no hidden source reuse");
  h.succeed();
 }
 private static CompoundTag presetRow(int slot,String url,String name,int frequency){var row=new CompoundTag();
  row.putInt("slot",slot);row.putString("url",url);row.putString("name",name);row.putInt("frequency",frequency);return row;
 }

 @GameTest(template="test_empty",batch="physical_radio")
 public static void malformedRemoteAndStalePanelHitsCannotMutateRadio(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var actor=new Actor(l);near(actor,p,Direction.NORTH);
  var radio=placeRadio(l,p,Direction.NORTH);radio.action(5,50);var state=l.getBlockState(p);var before=saved(l,radio);
  var valid=front(p,Direction.NORTH,5.5,15);
  for(var invalid:List.of(
       point(p,Direction.NORTH,.3,.5,.5),point(p,Direction.NORTH,-.2,.5,0),point(p,Direction.NORTH,Double.NaN,.5,0),
       new BlockHitResult(valid.getLocation(),Direction.NORTH,p.east(),false),
       new BlockHitResult(valid.getLocation(),Direction.NORTH,p,true))){
   h.assertTrue(MusicBlock.interactRadio(state,l,p,actor,invalid)==MusicEntity.PanelResult.DENIED,"Invalid coordinates or mismatched block cannot become a radio operation");
   h.assertTrue(before.equals(saved(l,radio)),"Malformed hit leaves all device state unchanged");
  }
  actor.setShiftKeyDown(false);actor.setPos(p.getCenter().add(32,0,0));
  h.assertTrue(MusicBlock.interactRadio(state,l,p,actor,valid)==MusicEntity.PanelResult.DENIED&&before.equals(saved(l,radio)),"Far-away actor cannot control radio");
  near(actor,p,Direction.NORTH);actor.spectator=true;
  h.assertTrue(MusicBlock.interactRadio(state,l,p,actor,valid)==MusicEntity.PanelResult.DENIED&&before.equals(saved(l,radio)),"Spectator cannot modify radio controls");
  actor.spectator=false;
  l.setBlockAndUpdate(p,state.setValue(MusicBlock.FACING,Direction.EAST));var rotated=(MusicEntity)l.getBlockEntity(p);var rotatedBefore=saved(l,rotated);near(actor,p,Direction.EAST);
  var stale=MusicBlock.interactRadio(state,l,p,actor,valid);
  h.assertTrue(stale==MusicEntity.PanelResult.DENIED&&rotatedBefore.equals(saved(l,rotated)),"Stale block-state/front cannot mutate rotated radio");
  l.removeBlock(p,false);l.setBlockAndUpdate(p,CustomMusic.PLAYER.get().defaultBlockState());var replacement=(MusicEntity)l.getBlockEntity(p);
  var replacementBefore=saved(l,replacement);
  h.assertTrue(MusicBlock.interactRadio(state,l,p,actor,valid)==MusicEntity.PanelResult.DENIED&&replacementBefore.equals(saved(l,replacement)),"Old radio hit cannot act on replacement nonradio block");
  h.succeed();
 }
}
