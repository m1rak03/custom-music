package ru.custommusic.testing;

import ru.custommusic.*;
import ru.custommusic.network.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import java.util.*;

/** Old DJ registry/model still loads, with no transport, routes, GUI or tracking. */
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class DjGameTests {
 @GameTest(template="test_empty",batch="retired_dj")
 public static void oldDjCannotRelayOrRestoreSavedTransport(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(1,1,1));
  var left=p.east();var at=p.east(2);var right=p.east(3);var output=p.east(4);
  l.setBlockAndUpdate(p,CustomMusic.PLAYER.get().defaultBlockState());
  l.setBlockAndUpdate(left,CustomMusic.AUDIO_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(at,CustomMusic.EQUIPMENT.get(AudioEquipment.DJ).get().defaultBlockState());
  l.setBlockAndUpdate(right,CustomMusic.AUDIO_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(output,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
  var source=(MusicEntity)l.getBlockEntity(p);var dj=(SpeakerEntity)l.getBlockEntity(at);var speaker=(SpeakerEntity)l.getBlockEntity(output);
  var disc=new net.minecraft.world.item.ItemStack(CustomMusic.DISC.get());
  DiscData.write(disc,UUID.randomUUID().toString(),"Synthetic test metadata",60000);source.setItem(0,disc);source.playing=true;
  var old=dj.saveWithoutMetadata(l.registryAccess());
  old.putLong("Source",p.asLong());old.putLong("PreferredSource",p.asLong());old.put("SourceData",source.getUpdateTag(l.registryAccess()));
  old.putString("NetworkState","connected");old.putString("MediaState","connected");old.putLong("MediaComputer",p.asLong());old.putUUID("MediaComputerId",UUID.randomUUID());old.putInt("Volume",30);
  dj.loadWithComponents(old,l.registryAccess());dj.onLoad();
  AudioNetworks.flush(l);MediaNetworks.flush(l);
  h.assertTrue(dj.equipment().retired()&&!dj.equipment().transport()&&AudioNetworks.kind(dj.getBlockState())==null&&MediaNetworks.kind(dj.getBlockState())==null,"Retired desk is outside both media graphs");
  h.assertTrue(speaker.sourceEntity()==null&&dj.sourceEntity()==null&&dj.mediaComputerId==null&&dj.source==null,"Old data promises no active relay or audio route");
  var tag=dj.saveWithoutMetadata(l.registryAccess());
  h.assertTrue(tag.getLong("PreferredSource")==p.asLong()&&tag.getInt("Volume")==30&&!tag.contains("Source")&&!tag.contains("SourceData")&&!tag.contains("MediaComputerId"),"Historical preferences survive while active data is discarded");
  h.assertTrue(dj.getUpdateTag(l.registryAccess()).isEmpty()&&dj.getUpdatePacket()==null,"No DJ media or controls in tracking");
  var actor=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"retiredDj"));actor.setPos(at.south().getCenter());
  var previous=actor.containerMenu;
  h.assertTrue(!l.getBlockState(at).useWithoutItem(l,actor,new BlockHitResult(at.getCenter(),Direction.UP,at,false)).consumesAction()
       &&actor.containerMenu==previous&&dj.createMenu(7,actor.getInventory(),actor)==null,"Physical click and direct menu provider are inert");
  var forged=new SpeakerMenu(8,actor.getInventory(),dj);actor.containerMenu=forged;
  for(int button=0;button<=21;button++)h.assertTrue(!forged.clickMenuButton(actor,button),"Former button "+button+" rejected");
  AudioNetworks.transport(dj,0);AudioNetworks.group(dj,x->x.enabled=false);h.assertTrue(source.playing&&speaker.enabled,"No stale group or transport authority");
  // A normal controller can still replace this formerly functional relay.
  l.setBlockAndUpdate(at,CustomMusic.EQUIPMENT.get(AudioEquipment.CONTROLLER).get().defaultBlockState());
  AudioNetworks.flush(l);var controller=(SpeakerEntity)l.getBlockEntity(at);
  h.assertTrue(speaker.sourceEntity()==source&&controller.equipment().transport(),"Real ordinary controller retains wired relay");
  AudioNetworks.transport(controller,0);h.assertTrue(!source.playing,"Ordinary controller transport works");
  h.succeed();
 }
 @GameTest(template="test_empty",batch="retired_dj")
 public static void obsoleteCableArmsDisappearOnEitherWiredGraph(GameTestHelper h){
  var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));
  l.setBlockAndUpdate(p,CustomMusic.EQUIPMENT.get(AudioEquipment.DJ).get().defaultBlockState());
  var a=p.west();var v=p.east();
  l.setBlockAndUpdate(a,CustomMusic.AUDIO_CABLE.get().defaultBlockState());
  l.setBlockAndUpdate(v,CustomMusic.MEDIA_CABLE.get().defaultBlockState());
  l.setBlock(a,l.getBlockState(a).setValue(AudioCableBlock.CONNECTIONS.get(Direction.EAST),true),2);
  l.setBlock(v,l.getBlockState(v).setValue(MediaCableBlock.CONNECTIONS.get(Direction.WEST),true),2);
  AudioNetworks.changed(l,a);MediaNetworks.changed(l,v);AudioNetworks.flush(l);MediaNetworks.flush(l);
  h.assertTrue(!l.getBlockState(a).getValue(AudioCableBlock.CONNECTIONS.get(Direction.EAST))&&!l.getBlockState(v).getValue(MediaCableBlock.CONNECTIONS.get(Direction.WEST)),
     "Old saved arm never points to inert DJ on reindex");
  h.succeed();
 }
}
