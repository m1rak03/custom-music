package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import ru.custommusic.*;
import ru.custommusic.network.AudioNetworks;
import ru.custommusic.network.MediaNetworks;

@net.neoforged.neoforge.gametest.GameTestHolder(CustomMusic.ID)
@net.neoforged.neoforge.gametest.PrefixGameTestTemplate(false)
public final class SpeakerWireProbeGameTests {
    private static FakePlayer actor(ServerLevel l, BlockPos p){var a=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"wireInspector"));a.setPos(p.getCenter());return a;}
    private static BlockState media(Direction... faces){var s=CustomMusic.MEDIA_CABLE.get().defaultBlockState();for(var f:faces)s=s.setValue(MediaCableBlock.CONNECTIONS.get(f),true);return s;}
    private static BlockState audio(Direction... faces){var s=CustomMusic.AUDIO_CABLE.get().defaultBlockState();for(var f:faces)s=s.setValue(AudioCableBlock.CONNECTIONS.get(f),true);return s;}
    @GameTest(template="test_empty",batch="speaker_wire_probe")
    public static void readsCurrentPhysicalLineAndAssignedChannelWithoutPlayingOrWriting(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));
        l.setBlockAndUpdate(p,CustomMusic.EQUIPMENT.get(AudioEquipment.HOME).get().defaultBlockState());
        l.setBlockAndUpdate(p.east(2),media(Direction.WEST));l.setBlockAndUpdate(p.east(),media(Direction.WEST,Direction.EAST));
        l.setBlockAndUpdate(p.west(),audio(Direction.EAST));
        var s=(SpeakerEntity)l.getBlockEntity(p);s.mediaRole=AudioChannelRole.LEFT;s.enabled=false;
        var a=actor(l,p);var m=new SpeakerMenu(17,a.getInventory(),s);a.containerMenu=m;
        var nbt=s.saveWithoutMetadata(l.registryAccess());var e=l.getBlockState(p.east());var w=l.getBlockState(p.west());
        long mt=MediaNetworks.traversals(l),at=AudioNetworks.traversals(l);
        var result=SpeakerWiringProbe.read(a,m,s,WireContinuity.Face.EAST);
        h.assertTrue(result!=null&&result.trace().state()==WireContinuity.State.CONTACT&&result.trace().family()==WireContinuity.Family.MEDIA
                &&result.trace().segments()==2&&result.channel()==AudioChannelRole.LEFT&&!result.enabled(),"Media cable arms and current assigned LEFT channel, even when off");
        var other=SpeakerWiringProbe.read(a,m,s,WireContinuity.Face.WEST);
        h.assertTrue(other!=null&&other.trace().family()==WireContinuity.Family.AUDIO&&other.trace().segments()==1,"Independent audio cable branch");
        h.assertTrue(nbt.equals(s.saveWithoutMetadata(l.registryAccess()))&&e.equals(l.getBlockState(p.east()))&&w.equals(l.getBlockState(p.west()))
            &&mt==MediaNetworks.traversals(l)&&at==AudioNetworks.traversals(l),"Inspection must not change NBT, block states or route graph traversal count");
        l.removeBlock(p.east(),false);s.mediaRole=AudioChannelRole.RIGHT;
        result=SpeakerWiringProbe.read(a,m,s,WireContinuity.Face.EAST);
        h.assertTrue(result!=null&&result.trace().state()==WireContinuity.State.NO_CABLE&&result.channel()==AudioChannelRole.RIGHT,"Cut and changed channel visible in next check, no stale results");
        h.succeed();
    }
    @GameTest(template="test_empty",batch="speaker_wire_probe")
    public static void staleMenuReachReplacementAndNonEmitterReturnNoResult(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,1,2));var block=CustomMusic.EQUIPMENT.get(AudioEquipment.HOME).get().defaultBlockState();
        l.setBlockAndUpdate(p,block);var old=(SpeakerEntity)l.getBlockEntity(p);var a=actor(l,p);var m=new SpeakerMenu(9,a.getInventory(),old);
        h.assertTrue(SpeakerWiringProbe.read(a,m,old,WireContinuity.Face.UP)==null,"Unopened menu has no observation");a.containerMenu=m;
        a.setPos(p.east(14).getCenter());h.assertTrue(SpeakerWiringProbe.read(a,m,old,WireContinuity.Face.UP)==null,"Out of reach read rejected");a.setPos(p.getCenter());
        l.removeBlock(p,false);l.setBlockAndUpdate(p,block);var replacement=(SpeakerEntity)l.getBlockEntity(p);
        h.assertTrue(SpeakerWiringProbe.read(a,m,old,WireContinuity.Face.UP)==null,"Old target isn't silently substituted at the same location");
        a.containerMenu=new SpeakerMenu(10,a.getInventory(),replacement);h.assertTrue(SpeakerWiringProbe.read(a,m,replacement,WireContinuity.Face.UP)==null,"Closed view can't access replacement");
        l.removeBlock(p,false);l.setBlockAndUpdate(p,CustomMusic.EQUIPMENT.get(AudioEquipment.AMPLIFIER).get().defaultBlockState());
        var amp=(SpeakerEntity)l.getBlockEntity(p);var ampMenu=new SpeakerMenu(11,a.getInventory(),amp);a.containerMenu=ampMenu;
        h.assertTrue(SpeakerWiringProbe.read(a,ampMenu,amp,WireContinuity.Face.UP)==null,"Non-emitting amplifier cannot claim a stereo output");
        h.succeed();
    }
}
