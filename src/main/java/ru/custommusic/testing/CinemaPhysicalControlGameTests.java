package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class CinemaPhysicalControlGameTests{
 private static final class Actor extends FakePlayer{
   MenuProvider opened;boolean spectator;
   Actor(ServerLevel l){super(l,new GameProfile(UUID.randomUUID(),"lensTest"));}
   @Override public boolean isSpectator(){return spectator;}
   @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> out){
      opened=provider;containerMenu=provider.createMenu(17,getInventory(),this);return OptionalInt.of(17);
   }
 }
 private static void near(Actor p,BlockPos b,Direction f){p.setPos(b.getX()+.5+1.6*f.getStepX(),b.getY(),b.getZ()+.5+1.6*f.getStepZ());}
 private static BlockHitResult hit(BlockPos p,Direction d,CinemaPhysicalGeometry.Point q){return new BlockHitResult(new Vec3(p.getX()+q.x(),p.getY()+q.y(),p.getZ()+q.z()),d,p,false);}
 @GameTest(template="test_empty",batch="physical_optics")
 public static void zoomRingRotatesWithRealLensForEveryMountAndFacing(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var a=new Actor(l);a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
   for(var mount:AttachFace.values())for(var d:List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST)){
     l.removeBlock(p,false);var st=CustomMusic.PROJECTOR.get().defaultBlockState().setValue(ProjectorBlock.MOUNT,mount).setValue(ProjectorBlock.FACING,d);l.setBlockAndUpdate(p,st);near(a,p,d);
     var e=(ProjectorEntity)l.getBlockEntity(p);var f=CinemaPhysicalGeometry.Facing.valueOf(d.name());var point=hit(p,d,CinemaPhysicalGeometry.front(f,8,10.25,1));
     var normal=Vec3.atLowerCornerOf(d.getNormal());var actual=st.getShape(l,p).clip(point.getLocation().add(normal),point.getLocation().subtract(normal.scale(.25)),p);
     h.assertTrue(actual!=null&&actual.getDirection()==d&&actual.getLocation().distanceToSqr(point.getLocation())<.000001,"Optical ring is a real selectable surface "+mount+" "+d);
     a.opened=null;a.setShiftKeyDown(false);st.useWithoutItem(l,a,actual);h.assertTrue(e.scale==105&&a.opened==null,"Native click increments actual projector zoom");
     a.setShiftKeyDown(true);st.useWithoutItem(l,a,actual);h.assertTrue(e.scale==100&&!e.sharedVideo.configured(),"Shift reverses without activating a source");
     a.setShiftKeyDown(false);st.useWithoutItem(l,a,hit(p,d,CinemaPhysicalGeometry.front(f,8,8,1)));
     h.assertTrue(a.opened==e&&a.containerMenu instanceof ProjectorMenu,"Lens center opens same projector GUI");
     a.spectator=true;
     h.assertTrue(CinemaPhysicalUse.lens(l,p,st,e,a,actual)==CinemaPhysicalUse.Result.DENIED&&e.scale==100,"Spectator cannot write settings");
     a.spectator=false;a.setPos(p.getCenter().add(16,0,0));h.assertTrue(CinemaPhysicalUse.lens(l,p,st,e,a,actual)==CinemaPhysicalUse.Result.DENIED,"Too far");
     near(a,p,d);l.removeBlock(p,false);l.setBlockAndUpdate(p,st);var other=(ProjectorEntity)l.getBlockEntity(p);
     h.assertTrue(CinemaPhysicalUse.lens(l,p,st,e,a,actual)==CinemaPhysicalUse.Result.DENIED&&other.scale==100,"Captured old device cannot mutate its replacement");
   }h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_optics")
 public static void lampShutterPreservesRedstoneWhileChangingActualEmission(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var power=p.east();var a=new Actor(l);near(a,p,Direction.NORTH);
   var off=CustomMusic.CINEMA_LIGHT.get().defaultBlockState();l.setBlockAndUpdate(p,off);l.setBlockAndUpdate(power,Blocks.REDSTONE_BLOCK.defaultBlockState());
   var on=l.getBlockState(p);h.assertTrue(on.getValue(CinemaLightBlock.LEVEL)==15&&on.getLightEmission()==15&&!on.getValue(CinemaLightBlock.SHUTTER_CLOSED),"Legacy/open lamp reflects power");
   var click=hit(p,Direction.NORTH,new CinemaPhysicalGeometry.Point(12.5/16.,6.5/16.,0));
   var wrong=hit(p,Direction.NORTH,new CinemaPhysicalGeometry.Point(.5,.5,0));
   h.assertTrue(CinemaPhysicalUse.shutter(l,p,on,a,wrong)==CinemaPhysicalUse.Result.PASS&&l.getBlockState(p)==on,"Click outside latch leaves state intact");
   a.getAbilities().mayBuild=false;h.assertTrue(CinemaPhysicalUse.shutter(l,p,on,a,click)==CinemaPhysicalUse.Result.DENIED,"No build permission");a.getAbilities().mayBuild=true;
   on.useWithoutItem(l,a,click);var closed=l.getBlockState(p);
   h.assertTrue(closed.getValue(CinemaLightBlock.LEVEL)==15&&closed.getValue(CinemaLightBlock.SHUTTER_CLOSED)&&closed.getLightEmission()==0,"Shutter closes real light, retaining signal");
   l.removeBlock(power,false);h.assertTrue(l.getBlockState(p).getValue(CinemaLightBlock.LEVEL)==0&&l.getBlockState(p).getLightEmission()==0,"Incoming signal tracked while shut");
   l.setBlockAndUpdate(power,Blocks.REDSTONE_BLOCK.defaultBlockState());h.assertTrue(l.getBlockState(p).getLightEmission()==0,"Restored input does not force shutter open");
   near(a,p,Direction.SOUTH);var back=hit(p,Direction.SOUTH,new CinemaPhysicalGeometry.Point(3.5/16.,6.5/16.,1));
   l.getBlockState(p).useWithoutItem(l,a,back);h.assertTrue(l.getBlockState(p).getLightEmission()==15&&!l.getBlockState(p).getValue(CinemaLightBlock.SHUTTER_CLOSED),"Rear latch restores latest actual power");
   h.succeed();
 }
}
