package ru.custommusic.testing;

import ru.custommusic.*;
import java.util.function.Consumer;

import java.util.*;
import java.nio.file.Files;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.*;

/** Native packet handler and actual world/device identity, no decoder or connected clients. */
@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class LegacyRecordingGameTests {
    private static class Actor extends ServerPlayer {
        Actor(ServerLevel l,String name){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),name),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
    }
    private static Network.Packet exchange(Actor p,Network.Packet packet){
        List<Network.Packet> replies=new ArrayList<>();
        try {
            var handler=Storage.class.getDeclaredMethod("handle",ServerPlayer.class,Network.Packet.class,Consumer.class);
            handler.setAccessible(true);
            handler.invoke(null,p,packet,(Consumer<Network.Packet>)replies::add);
        }catch(ReflectiveOperationException e){throw new IllegalStateException("Native packet test invocation",e);}
        return replies.isEmpty()?null:replies.getLast();
    }
    private static void cancel(Actor p,BlockPos at){exchange(p,Network.packet(5,at,"","",0,new byte[0]));}
    private static Network.Packet start(Actor p,BlockPos at){return exchange(p,Network.packet(1,at,"","Synthetic test data",0,new byte[0]));}
    @GameTest(template="test_empty",batch="legacy_recording_guard")
    public static void twoPlayersCannotOverwriteSameRecordingSlot(GameTestHelper h)throws Exception{
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(1,1,1));var other=at.east(2);
        l.setBlockAndUpdate(at,CustomMusic.WRITER.get().defaultBlockState());
        l.setBlockAndUpdate(other,CustomMusic.WRITER.get().defaultBlockState());
        var first=(MusicEntity)l.getBlockEntity(at);var second=(MusicEntity)l.getBlockEntity(other);
        first.setItem(0,new ItemStack(CustomMusic.DISC.get()));second.setItem(0,new ItemStack(CustomMusic.DISC.get()));
        var alice=new Actor(l,"WriterAlice");var bob=new Actor(l,"WriterBob");
        alice.setPos(at.getCenter());bob.setPos(at.getCenter());
        alice.containerMenu=new MusicMenu(1,alice.getInventory(),first);bob.containerMenu=new MusicMenu(2,bob.getInventory(),first);
        try {
            var a=start(alice,at);h.assertTrue(a!=null&&a.kind()==10,"First player obtains write reservation");
            var part=Storage.root(alice).resolve(a.id()+".part");
            h.assertTrue(Files.isRegularFile(part),"Native partial file exists");
            var denied=start(bob,at);h.assertTrue(denied!=null&&denied.kind()==13,"Second player cannot reserve same recording slot");
            bob.containerMenu=new MusicMenu(3,bob.getInventory(),second);
            var b=start(bob,other);h.assertTrue(b!=null&&b.kind()==10,"Separate recording device can write independently");
            var accepted=exchange(alice,Network.packet(2,at,a.id(),"",0,new byte[]{1,2,3}));
            h.assertTrue(accepted!=null&&accepted.kind()==10&&accepted.offset()==3&&Files.size(part)==3,"Exactly accepted bytes written");
            cancel(bob,other);
            h.assertTrue(Files.isRegularFile(part),"Other player's cancellation cannot release first lease");
            var oversize=exchange(alice,Network.packet(2,at,a.id(),"",3,new byte[Network.CHUNK+1]));
            h.assertTrue(oversize!=null&&oversize.kind()==13&&!Files.exists(part),"Oversized payload cancels and deletes partial file");
            bob.containerMenu=new MusicMenu(4,bob.getInventory(),first);
            var next=start(bob,at);h.assertTrue(next!=null&&next.kind()==10,"Cancelled reservation is immediately reusable");
            h.assertTrue(DiscData.id(first.getItem(0)).isEmpty(),"No media was decoded or recorded");
        }finally{cancel(alice,at);cancel(bob,other);}
        h.succeed();
    }
}
