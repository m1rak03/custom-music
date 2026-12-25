package ru.custommusic.testing;

import ru.custommusic.*;
import ru.custommusic.network.AudioNetworks;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.util.FakePlayer;
import com.mojang.authlib.GameProfile;
import java.util.*;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class WirelessGameTests {
    @GameTest(template="test_empty",batch="retired_wireless")
    public static void savedPairCannotBridgeButRealWireReconnects(GameTestHelper h){
        var l=h.getLevel();var b=h.absolutePos(new BlockPos(1,1,1));var txPos=b.east();var rxPos=b.east(4);var remotePos=b.east(5);
        l.setBlockAndUpdate(b,CustomMusic.PLAYER.get().defaultBlockState());
        l.setBlockAndUpdate(txPos,CustomMusic.TRANSMITTER.get().defaultBlockState().setValue(WirelessBlock.PANEL_STATE,2));
        l.setBlockAndUpdate(rxPos,CustomMusic.RECEIVER_BLOCK.get().defaultBlockState().setValue(WirelessBlock.PANEL_STATE,2));
        l.setBlockAndUpdate(remotePos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        l.setBlockAndUpdate(b.south(),CustomMusic.AUDIO_CABLE.get().defaultBlockState());
        l.setBlockAndUpdate(b.south(2),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var tx=(WirelessEntity)l.getBlockEntity(txPos);var rx=(WirelessEntity)l.getBlockEntity(rxPos);
        var remote=(SpeakerEntity)l.getBlockEntity(remotePos);var wired=(SpeakerEntity)l.getBlockEntity(b.south(2));
        var id=UUID.randomUUID();var owner=UUID.randomUUID();var headset=UUID.randomUUID();
        var txTag=new CompoundTag();txTag.putUUID("Network",id);txTag.putUUID("Owner",owner);txTag.putInt("Range",128);
        txTag.putString("Name","Old transmitter");txTag.putLong("PairingUntil",Long.MAX_VALUE);
        txTag.putUUID("HeadphonesId",headset);var list=new ListTag();var row=new CompoundTag();row.putUUID("Id",headset);list.add(row);txTag.put("HeadphonesIds",list);txTag.putLong("HeadphonesSource",b.asLong());
        var rxTag=new CompoundTag();rxTag.putUUID("Network",UUID.randomUUID());rxTag.putUUID("Bound",id);rxTag.putUUID("Owner",owner);
        rxTag.putString("Name","Old receiver");rxTag.putInt("Range",64);
        tx.loadWithComponents(txTag,l.registryAccess());rx.loadWithComponents(rxTag,l.registryAccess());
        tx.onLoad();rx.onLoad();
        h.assertTrue(tx.getUpdateTag(l.registryAccess()).isEmpty()&&rx.getUpdateTag(l.registryAccess()).isEmpty(),"Historical radio/pair metadata never enters tracking packets");
        for(String key:txTag.getAllKeys())h.assertTrue(txTag.get(key).equals(tx.saveWithoutMetadata(l.registryAccess()).get(key)),"Old transmitter field remains opaque: "+key);
        for(String key:rxTag.getAllKeys())h.assertTrue(rxTag.get(key).equals(rx.saveWithoutMetadata(l.registryAccess()).get(key)),"Old receiver field remains opaque: "+key);
        var copied=remote.saveWithoutMetadata(l.registryAccess());copied.putLong("Source",b.asLong());copied.putString("NetworkState","connected");copied.put("SourceData",l.getBlockEntity(b).getUpdateTag(l.registryAccess()));
        remote.loadWithComponents(copied,l.registryAccess());remote.onLoad();
        h.assertTrue(remote.source==null,"On world load stale saved source is cleared before graph validation");
        AudioNetworks.flush(l);
        h.assertTrue(AudioNetworks.kind(l.getBlockState(txPos))==null&&AudioNetworks.kind(l.getBlockState(rxPos))==null
            &&remote.sourceEntity()==null&&remote.source==null&&"no_source".equals(remote.networkState),
            "Stored pairing, range, source and active lamp do not restore any wireless or adjacent relay route");
        h.assertTrue(wired.sourceEntity()!=null&&b.equals(wired.source),"Independent wired branch still routes its actual source");
        // Cable shape and graph exclude the retired endpoint; it is not even a local relay.
        var beside=b.east(2);l.setBlockAndUpdate(beside,CustomMusic.AUDIO_CABLE.get().defaultBlockState());
        var cable=l.getBlockState(beside);
        // Simulate a persisted old shape which still points at the now-inert block.
        l.setBlock(beside,cable.setValue(AudioCableBlock.CONNECTIONS.get(Direction.WEST),true),2);
        AudioNetworks.changed(l,beside);AudioNetworks.flush(l);
        h.assertTrue(!l.getBlockState(beside).getValue(AudioCableBlock.CONNECTIONS.get(Direction.WEST)),"Saved cable arm is removed when a cable chunk reindexes after the retired device");
        l.setBlock(beside,l.getBlockState(beside).setValue(AudioCableBlock.CONNECTIONS.get(Direction.WEST),true),2);
        tx.onLoad();
        h.runAfterDelay(3,()->{
            h.assertTrue(!l.getBlockState(beside).getValue(AudioCableBlock.CONNECTIONS.get(Direction.WEST)),"Loading the retired device after its adjacent cable also clears the saved arm");
            h.assertTrue(l.getBlockState(txPos).getValue(WirelessBlock.PANEL_STATE)==0&&l.getBlockState(rxPos).getValue(WirelessBlock.PANEL_STATE)==0,"Old active lamp switches off once; no background activity");
            for(int x=1;x<5;x++)l.setBlockAndUpdate(b.east(x),CustomMusic.AUDIO_CABLE.get().defaultBlockState());
            AudioNetworks.flush(l);h.assertTrue(remote.sourceEntity()!=null&&b.equals(remote.source),"Only an actual copper cable reconnects former receiver's speaker");
            l.removeBlock(b.east(3),false);AudioNetworks.flush(l);
            h.assertTrue(remote.sourceEntity()==null&&wired.sourceEntity()!=null,"Wire cut clears exact output without affecting separate branch");
            h.succeed();
        });
    }
    @GameTest(template="test_empty",batch="retired_wireless")
    public static void retiredBlockClicksCannotOpenMenuOrChangeSavedData(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,1,2));var p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"retiredWireless"));
        for(var block:List.of(CustomMusic.TRANSMITTER.get(),CustomMusic.RECEIVER_BLOCK.get()))for(var facing:Direction.Plane.HORIZONTAL){
            l.removeBlock(at,false);var s=block.defaultBlockState().setValue(WirelessBlock.FACING,facing);l.setBlockAndUpdate(at,s);
            var e=(WirelessEntity)l.getBlockEntity(at);var saved=new CompoundTag();saved.putUUID("Bound",UUID.randomUUID());e.loadWithComponents(saved,l.registryAccess());
            var before=e.saveWithoutMetadata(l.registryAccess());var menu=p.containerMenu;p.setPos(at.getCenter().add(facing.getStepX()*1.5,0,facing.getStepZ()*1.5));
            var hit=new BlockHitResult(at.getCenter().add(facing.getStepX()*.5,0,facing.getStepZ()*.5),facing,at,false);
            for(boolean shift:new boolean[]{false,true}){
                p.setShiftKeyDown(shift);
                h.assertTrue(!s.useWithoutItem(l,p,hit).consumesAction()&&p.containerMenu==menu,"Retired blocks no longer present pairing, unlink or configuration actions");
                h.assertTrue(before.equals(e.saveWithoutMetadata(l.registryAccess())),"Interaction leaves the legacy values untouched");
            }
        }
        h.succeed();
    }
}
