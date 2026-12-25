package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class SpeakerFaceGameTests {
 private static final class Actor extends FakePlayer{
   int opened;MenuProvider last;boolean spectator;
   Actor(ServerLevel l){super(l,new GameProfile(UUID.randomUUID(),"speakerPanelTest"));}
   @Override public boolean isSpectator(){return spectator;}
   @Override public OptionalInt openMenu(MenuProvider p,Consumer<RegistryFriendlyByteBuf> out){
     last=p;opened++;containerMenu=p.createMenu(17,getInventory(),this);return OptionalInt.of(17);
   }
 }
 private static void near(Actor a,BlockPos p,Direction d){a.setPos(p.getX()+.5+1.6*d.getStepX(),p.getY(),p.getZ()+.5+1.6*d.getStepZ());}
 private static BlockHitResult hit(BlockPos p,Direction f,SpeakerFaceGeometry.Point pt){
   return new BlockHitResult(new Vec3(p.getX()+pt.x(),p.getY()+pt.y(),p.getZ()+pt.z()),f,p,false);
 }
 @GameTest(template="test_empty",batch="physical_speakers")
 public static void realPowerVolumeAndBassControlsAllFacingsAndMenuFallback(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var a=new Actor(l);
   // A vanilla off-hand torch must not open the GUI instead of using an empty main hand.
   a.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH));
   for(var type:AudioEquipment.values())if(!type.retired())for(var dir:List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST)){
     l.removeBlock(p,false);var block=type==AudioEquipment.SMALL?CustomMusic.SMALL_SPEAKER.get():CustomMusic.EQUIPMENT.get(type).get();
     var state=block.defaultBlockState().setValue(SpeakerBlock.FACING,dir);l.setBlockAndUpdate(p,state);near(a,p,dir);
     var e=(SpeakerEntity)l.getBlockEntity(p);e.volumePercent=40;e.bassDb=0;
     var f=SpeakerFaceGeometry.Facing.valueOf(dir.name());var c=SpeakerFaceGeometry.Cabinet.valueOf(type.name());
     var v=hit(p,dir,SpeakerFaceGeometry.center(c,f,SpeakerFaceGeometry.Control.VOLUME));int opens=a.opened;
     var ray=Vec3.atLowerCornerOf(dir.getNormal());
     var actual=state.getShape(l,p).clip(v.getLocation().add(ray),v.getLocation().subtract(ray.scale(.25)),p);
     h.assertTrue(actual!=null&&actual.getDirection()==dir&&actual.getLocation().distanceToSqr(v.getLocation())<.000001,
       "Visible dial lies on the native rotated block hit shape: "+type+" "+dir);
     a.setShiftKeyDown(false);state.useWithoutItem(l,a,v);h.assertTrue(e.volumePercent==50,"Real front dial increases local volume "+type+" "+dir);
     a.setShiftKeyDown(true);state.useWithoutItem(l,a,v);h.assertTrue(e.volumePercent==40,"Shift reverses local volume");
     state.useWithoutItem(l,a,hit(p,dir,SpeakerFaceGeometry.center(c,f,SpeakerFaceGeometry.Control.BASS)));
     h.assertTrue(e.bassDb==-2,"Bass knob uses the real local EQ");a.setShiftKeyDown(false);
     state.useWithoutItem(l,a,hit(p,dir,SpeakerFaceGeometry.center(c,f,SpeakerFaceGeometry.Control.ENABLE)));
     h.assertTrue(!e.enabled&&e.source==null&&e.preferredSource==null&&a.opened==opens,"Only local state changed, without opening a GUI or touching sources");
     state.useWithoutItem(l,a,hit(p,dir,SpeakerFaceGeometry.point(c,f,6.54,c.y())));
     h.assertTrue(a.opened==opens+1&&a.last==e&&a.containerMenu instanceof SpeakerMenu,"Unassigned front area opens existing menu");
   }h.succeed();
 }
 @GameTest(template="test_empty",batch="physical_speakers")
 public static void currentPlacedEntityReachPermissionAndIdentityRequired(GameTestHelper h){
   var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var a=new Actor(l);var dir=Direction.NORTH;
   var state=CustomMusic.SMALL_SPEAKER.get().defaultBlockState().setValue(SpeakerBlock.FACING,dir);l.setBlockAndUpdate(p,state);
   var old=(SpeakerEntity)l.getBlockEntity(p);near(a,p,dir);
   var v=hit(p,dir,SpeakerFaceGeometry.center(SpeakerFaceGeometry.Cabinet.SMALL,SpeakerFaceGeometry.Facing.NORTH,SpeakerFaceGeometry.Control.ENABLE));
   a.spectator=true;
   h.assertTrue(SpeakerFaceControls.interact(l,state,p,a,old,v)==SpeakerFaceControls.Result.DENIED&&old.enabled,"Spectator cannot switch physical output");
   a.spectator=false;a.getAbilities().mayBuild=false;
   h.assertTrue(SpeakerFaceControls.interact(l,state,p,a,old,v)==SpeakerFaceControls.Result.DENIED&&old.enabled,"No build permission, no panel write");
   a.getAbilities().mayBuild=true;a.setPos(p.getCenter().add(24,0,0));
   h.assertTrue(SpeakerFaceControls.interact(l,state,p,a,old,v)==SpeakerFaceControls.Result.DENIED&&old.enabled,"Distance rejects physical command");
   near(a,p,dir);l.removeBlock(p,false);l.setBlockAndUpdate(p,state);var replacement=(SpeakerEntity)l.getBlockEntity(p);
   h.assertTrue(SpeakerFaceControls.interact(l,state,p,a,old,v)==SpeakerFaceControls.Result.DENIED&&replacement.enabled,"Replaced same-type cabinet cannot inherit a captured operation");
   l.setBlockAndUpdate(p,state.setValue(SpeakerBlock.FACING,Direction.EAST));
   h.assertTrue(SpeakerFaceControls.interact(l,state,p,a,replacement,v)==SpeakerFaceControls.Result.DENIED&&replacement.enabled,"Stale facing rejected");
   h.succeed();
 }
}
