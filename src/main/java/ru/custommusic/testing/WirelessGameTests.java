package ru.custommusic.testing;
import ru.custommusic.*;
import ru.custommusic.network.AudioNetworks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class WirelessGameTests {
 @GameTest(template="test_empty") public static void hybridRightsRangeAndPersistence(GameTestHelper h){
 var l=h.getLevel();BlockPos b=h.absolutePos(new BlockPos(1,1,1));
 l.setBlockAndUpdate(b,CustomMusic.PLAYER.get().defaultBlockState());l.setBlockAndUpdate(b.east(),CustomMusic.TRANSMITTER.get().defaultBlockState());l.setBlockAndUpdate(b.east(8),CustomMusic.RECEIVER_BLOCK.get().defaultBlockState());l.setBlockAndUpdate(b.east(9),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
 var tx=(WirelessEntity)l.getBlockEntity(b.east());var rx=(WirelessEntity)l.getBlockEntity(b.east(8));var speaker=(SpeakerEntity)l.getBlockEntity(b.east(9));var p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"owner"));tx.owner=p.getUUID();rx.owner=p.getUUID();p.setPos(b.getX()+8,b.getY(),b.getZ());tx.name="Same name";rx.name="Same name";AudioNetworks.flush(l);h.assertTrue(speaker.sourceEntity()==null,"Names never grant access");
 var stranger=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"stranger"));h.assertTrue(!rx.bind(stranger,tx),"Closed pairing rejects strangers even with the same network name");tx.openPairing();h.assertTrue(rx.bind(stranger,tx),"Explicitly opened pairing allows nearby devices");h.assertTrue(rx.bind(p,tx),"Owner binds by UUID");AudioNetworks.flush(l);h.assertTrue(b.equals(speaker.source),"Wireless bridge routes original source");
 var copy=new WirelessEntity(rx.getBlockPos(),rx.getBlockState());copy.loadWithComponents(rx.saveWithoutMetadata(l.registryAccess()),l.registryAccess());h.assertTrue(copy.bound.equals(tx.network)&&copy.owner.equals(p.getUUID()),"UUID and ownership persist");
 tx.range=1;tx.sync();AudioNetworks.flush(l);h.assertTrue(speaker.sourceEntity()==null,"Loss of signal disconnects");tx.range=128;tx.sync();AudioNetworks.flush(l);h.assertTrue(speaker.sourceEntity()!=null,"Signal restores automatically");
 var menu=new WirelessMenu(1,p.getInventory(),rx.getBlockPos());menu.configure(stranger,tx.network.toString(),64);h.assertTrue(rx.bound.equals(tx.network),"Menu from another player cannot spoof its menu owner");
 l.setBlockAndUpdate(b.south(),CustomMusic.AUDIO_CABLE.get().defaultBlockState());l.setBlockAndUpdate(b.south(2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());AudioNetworks.flush(l);h.assertTrue(((SpeakerEntity)l.getBlockEntity(b.south(2))).sourceEntity()!=null&&speaker.sourceEntity()!=null,"Wired and wireless outputs coexist");h.succeed();
 }
 @GameTest(template="test_empty") public static void configurationIsOpenAndClampsRange(GameTestHelper h){var l=h.getLevel();BlockPos b=h.absolutePos(new BlockPos(1,1,1));l.setBlockAndUpdate(b,CustomMusic.TRANSMITTER.get().defaultBlockState());var tx=(WirelessEntity)l.getBlockEntity(b);var p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"owner"));tx.owner=p.getUUID();p.setPos(b.getX(),b.getY(),b.getZ());var menu=new WirelessMenu(1,p.getInventory(),b);menu.configure(p,"Renamed",999);h.assertTrue(tx.range==128&&tx.name.equals("Renamed"),"Owner can rename and range is bounded");h.assertTrue(tx.network!=null,"Independent UUID exists");var headset=UUID.randomUUID();menu.configure(p,"headphones:"+headset,tx.range);h.assertTrue(tx.headphones.contains(headset),"Transmitter accepts headset pairing ID");
 var friend=UUID.randomUUID();menu.configure(p,"headphones:"+friend,tx.range);
 h.assertTrue(tx.headphones.contains(headset)&&tx.headphones.contains(friend),"Two listeners retain their individual pairings");var restored=new WirelessEntity(b,tx.getBlockState());restored.loadWithComponents(tx.saveWithoutMetadata(l.registryAccess()),l.registryAccess());h.assertTrue(restored.headphones.contains(headset)&&restored.headphones.size()==2,"Both paired headset IDs persist across world save");
 menu.configure(p,"headphones:remove:"+headset,tx.range);
 h.assertTrue(!tx.headphones.contains(headset)&&tx.headphones.contains(friend),"Unpairing one listener leaves the other connected");h.succeed();}
}
