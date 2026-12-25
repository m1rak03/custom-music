package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class WorkshopFaceGameTests {
 private static final class Actor extends FakePlayer{
   int opens,payloadBytes,remaining;boolean spectator;BlockPos openedPos;
   Actor(ServerLevel l){super(l,new GameProfile(UUID.randomUUID(),"workshopFace"));}
   @Override public boolean isSpectator(){return spectator;}
   @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> writer){
     int id=17+(++opens);containerMenu=provider.createMenu(id,getInventory(),this);payloadBytes=remaining=-1;openedPos=null;
     if(writer!=null){
       var buf=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),serverLevel().registryAccess());
       try{writer.accept(buf);payloadBytes=buf.readableBytes();
         if(containerMenu instanceof EngineeringMenu){
           var decoded=EngineeringMenu.readOpening(id,getInventory(),buf);openedPos=decoded.pos;
           remaining=buf.readableBytes();
         }else if(buf.isReadable())openedPos=buf.readBlockPos();
       }finally{buf.release();}
     }return OptionalInt.of(id);
   }
 }
 private static void near(Actor a,BlockPos p,Direction d){a.setPos(p.getX()+.5+1.6*d.getStepX(),p.getY(),p.getZ()+.5+1.6*d.getStepZ());}
 private static BlockHitResult hit(BlockPos p,Direction f,WorkshopGeometry.Point q){return new BlockHitResult(new Vec3(p.getX()+q.x(),p.getY()+q.y(),p.getZ()+q.z()),f,p,false);}
 private static BlockHitResult key(BlockPos p,Direction d,WorkshopGeometry.Key k){return hit(p,d,WorkshopGeometry.front(WorkshopGeometry.Facing.valueOf(d.name()),k.u(),k.y()));}
 @GameTest(template="test_empty",batch="physical_workshop")
 public static void engineeringCoverAndPagesOpenOrdinaryMenu(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var a=new Actor(l);near(a,p,Direction.NORTH);
   var closed=CustomMusic.ENGINEERING.get().defaultBlockState();l.setBlockAndUpdate(p,closed);
   a.getInventory().setItem(1,new ItemStack(Items.IRON_INGOT,3));
   var pages=hit(p,Direction.UP,new WorkshopGeometry.Point(10.5/16.,1,4/16.));
   var clasp=hit(p,Direction.UP,new WorkshopGeometry.Point(12.5/16.,1,5.75/16.));
   closed.useWithoutItem(l,a,pages);var open=l.getBlockState(p);
   h.assertTrue(open.getValue(EngineeringBlock.NOTEBOOK_OPEN)&&a.opens==0,"Physical cover opens without crafting or a GUI");
   open.useWithoutItem(l,a,pages);h.assertTrue(a.opens==1&&a.payloadBytes==Long.BYTES&&a.remaining==0&&p.equals(a.openedPos)&&a.containerMenu instanceof EngineeringMenu,"Open notebook pages enter the same ordinary crafting menu at this exact table");
   h.assertTrue(a.getInventory().getItem(1).getCount()==3&&((EngineeringMenu)a.containerMenu).parts.isEmpty(),"Notebook pages consume nothing");
   open.useWithoutItem(l,a,clasp);h.assertTrue(!l.getBlockState(p).getValue(EngineeringBlock.NOTEBOOK_OPEN),"Clasp closes the physical cover");
   l.getBlockState(p).useWithoutItem(l,a,hit(p,Direction.UP,new WorkshopGeometry.Point(.2,1,.8)));
   h.assertTrue(a.opens==2&&a.payloadBytes==Long.BYTES&&a.remaining==0&&a.containerMenu instanceof EngineeringMenu,"Other tabletop opens the identical position-only ordinary crafting menu");
   var prior=new RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),l.registryAccess());
   try{
     prior.writeBlockPos(p);prior.writeBoolean(true);
     var decoded=EngineeringMenu.readOpening(42,a.getInventory(),prior);
     h.assertTrue(decoded.pos.equals(p)&&prior.readableBytes()==0,"An obsolete one-byte notebook hint is tolerated as an ordinary table");
   }finally{prior.release();}
   a.spectator=true;l.getBlockState(p).useWithoutItem(l,a,pages);h.assertTrue(!l.getBlockState(p).getValue(EngineeringBlock.NOTEBOOK_OPEN),"Spectator cannot move cover");
   h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_workshop")
 public static void engineeringNotebookCanOperateWithOccupiedOffhandOrPlacedTableStack(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var a=new Actor(l);near(a,p,Direction.NORTH);
   var closed=CustomMusic.ENGINEERING.get().defaultBlockState();l.setBlockAndUpdate(p,closed);
   a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new ItemStack(Items.SHIELD));
   var pages=hit(p,Direction.UP,new WorkshopGeometry.Point(10.5/16.,1,4/16.));
   var clasp=hit(p,Direction.UP,new WorkshopGeometry.Point(12.5/16.,1,5.75/16.));
   closed.useWithoutItem(l,a,pages);
   h.assertTrue(l.getBlockState(p).getValue(EngineeringBlock.NOTEBOOK_OPEN)&&a.opens==0,"An offhand shield must not turn physical cover click into ordinary GUI");
   l.getBlockState(p).useWithoutItem(l,a,clasp);h.assertTrue(!l.getBlockState(p).getValue(EngineeringBlock.NOTEBOOK_OPEN),"Close physical cover");
   a.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(CustomMusic.ENGINEERING.get().asItem(),2));
   l.getBlockState(p).useWithoutItem(l,a,pages);
   h.assertTrue(l.getBlockState(p).getValue(EngineeringBlock.NOTEBOOK_OPEN)&&a.opens==0&&a.getMainHandItem().getCount()==2&&a.getOffhandItem().is(Items.SHIELD),"Operate immediately after placement without consuming either hand");
   h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_workshop")
 public static void writerReportsOnlyDiscStateNeverStartsWritesOrConsumes(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var a=new Actor(l);
   // A vanilla off-hand torch must not open the GUI instead of using an empty main hand.
   a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH));
   for(var f:List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST)){
     l.removeBlock(p,false);var st=CustomMusic.WRITER.get().defaultBlockState().setValue(MusicBlock.FACING,f);l.setBlockAndUpdate(p,st);near(a,p,f);
     var e=(MusicEntity)l.getBlockEntity(p);var point=key(p,f,WorkshopGeometry.Key.INSPECT);int n=a.opens;
     h.assertTrue(WorkshopControls.interact(l,st,p,a,e,point)==WorkshopControls.Result.EMPTY,"Empty writer state");
     e.setItem(0,new ItemStack(CustomMusic.DISC.get()));h.assertTrue(WorkshopControls.interact(l,st,p,a,e,point)==WorkshopControls.Result.BLANK,"Blank writer disc");
     var invalid=new ItemStack(CustomMusic.DISC.get());DiscData.write(invalid,"synthetic-metadata-only","",1000);e.setItem(0,invalid);
     var invalidSaved=e.saveWithoutMetadata(l.registryAccess());
     h.assertTrue(WorkshopControls.interact(l,st,p,a,e,point)==WorkshopControls.Result.BLANK&&invalidSaved.equals(e.saveWithoutMetadata(l.registryAccess())),"Malformed metadata is not a recorded disc and inspection remains read-only");
     var recorded=new ItemStack(CustomMusic.DISC.get());var recordedId=UUID.randomUUID().toString();
     DiscData.write(recorded,recordedId,"",1000);e.setItem(0,recorded);
     h.assertTrue(recordedId.equals(DiscData.id(recorded)),"Fixture uses a valid ID but has no media file or source");
     var saved=e.saveWithoutMetadata(l.registryAccess());st.useWithoutItem(l,a,point);
     h.assertTrue(WorkshopControls.interact(l,st,p,a,e,point)==WorkshopControls.Result.RECORDED&&a.opens==n&&saved.equals(e.saveWithoutMetadata(l.registryAccess())),"Status inspection does not mutate any book, item, media, upload or playback field");
     st.useWithoutItem(l,a,hit(p,f,WorkshopGeometry.front(WorkshopGeometry.Facing.valueOf(f.name()),1,1)));
     h.assertTrue(a.opens==n+1&&a.containerMenu instanceof MusicMenu,"Other front area opens existing writer");
   }h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_workshop")
 public static void playerControlsAreOneWayAndIdleTrayNeverAutoplays(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var a=new Actor(l);
   // A vanilla off-hand torch must not open the GUI instead of using an empty main hand.
   a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH));
   for(var f:List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST)){
     l.removeBlock(p,false);var st=CustomMusic.PLAYER.get().defaultBlockState().setValue(MusicBlock.FACING,f);l.setBlockAndUpdate(p,st);near(a,p,f);
     var e=(MusicEntity)l.getBlockEntity(p);var disc=new ItemStack(CustomMusic.DISC.get());var absentId=UUID.randomUUID().toString();DiscData.write(disc,absentId,"",1500);e.setItem(1,disc);h.assertTrue(absentId.equals(DiscData.id(disc)),"Valid recorded metadata without any audio file");
     e.selected=0;e.playing=false;e.volumePercent=40;int opens=a.opens;
     var slot=key(p,f,WorkshopGeometry.Key.SLOT);a.setShiftKeyDown(false);st.useWithoutItem(l,a,slot);
     h.assertTrue(e.selected==1&&!e.playing&&e.offsetMs==0&&e.getItem(1)==disc,"Selecting a recorded slot never starts it");
     a.setShiftKeyDown(true);st.useWithoutItem(l,a,key(p,f,WorkshopGeometry.Key.VOLUME));h.assertTrue(e.volumePercent==35&&!e.playing,"Volume changes while keeping idle");
     // Set only server transport fields. No audio data, source resolver, station, client or decoder is used.
     e.playing=true;e.startedTick=l.getGameTime();e.offsetMs=700;st.useWithoutItem(l,a,slot);
     h.assertTrue(e.playing&&e.selected==1&&e.offsetMs==700,"Slot wheel refuses to change live transport");
     st.useWithoutItem(l,a,key(p,f,WorkshopGeometry.Key.PAUSE));h.assertTrue(!e.playing&&e.offsetMs==700,"Pause preserves position");st.useWithoutItem(l,a,key(p,f,WorkshopGeometry.Key.PAUSE));h.assertTrue(!e.playing,"Pause cannot toggle to Play");
     st.useWithoutItem(l,a,key(p,f,WorkshopGeometry.Key.STOP));h.assertTrue(!e.playing&&e.offsetMs==0&&a.opens==opens,"Stop resets only actual transport");
     a.spectator=true;st.useWithoutItem(l,a,slot);h.assertTrue(e.selected==1,"Spectator cannot change tray");a.spectator=false;near(a,p,f);
     l.removeBlock(p,false);l.setBlockAndUpdate(p,st);var other=(MusicEntity)l.getBlockEntity(p);
     h.assertTrue(WorkshopControls.interact(l,st,p,a,e,slot)==WorkshopControls.Result.DENIED&&other.selected==0,"A captured old player cannot act on replacement");
   }h.succeed();
 }
}
