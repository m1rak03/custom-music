package ru.custommusic;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class PortablePlayerGameTests {
    private static final class Actor extends ServerPlayer{
        boolean disconnected, automated;
        Actor(ServerLevel level){super(level.getServer(),level,new GameProfile(UUID.randomUUID(),"portableTest"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return disconnected;}
        @Override public boolean isFakePlayer(){return automated;}
    }
    @GameTest(template="test_empty")
    public static void carriedPlayerAndPublicationFollowCarrierButStopOnLoss(GameTestHelper h){
        var p=new Actor(h.getLevel());var device=new ItemStack(CustomMusic.PORTABLE_MUSIC_PLAYER.get());var disc=new ItemStack(CustomMusic.DISC.get());
        var id=PortableMusicPlayerItem.ensure(device);var asset=UUID.randomUUID();
        DiscData.writePublished(disc,asset.toString(),"Synthetic test metadata",24000);
        p.getInventory().setItem(4,device);p.setItemInHand(InteractionHand.OFF_HAND,disc);
        h.assertTrue(PortablePlayerSessions.carries(p,id,asset),"Not selected in hotbar still carries the functional player");
        p.getInventory().setItem(4,ItemStack.EMPTY);p.getInventory().setItem(20,device);
        h.assertTrue(PortablePlayerSessions.carries(p,id,asset),"Moving a player into backpack is not dropping it");
        p.getInventory().setItem(24,device.copy());
        h.assertTrue(!PortablePlayerSessions.carries(p,id,asset),"Duplicate device identity fails closed");
        p.getInventory().setItem(24,ItemStack.EMPTY);
        DiscData.write(disc,asset.toString(),"Same metadata without explicit publication",24000);
        h.assertTrue(!PortablePlayerSessions.carries(p,id,asset),"Private disc never authorizes a nearby stream");
        DiscData.writePublished(disc,"malformed-disc-id","Synthetic invalid metadata",24000);
        h.assertTrue(!PortablePlayerSessions.carries(p,id,asset),"Malformed saved disc fails closed without breaking server tick");
        DiscData.writePublished(disc,asset.toString(),"Synthetic test metadata",24000);p.getInventory().setItem(20,ItemStack.EMPTY);
        h.assertTrue(!PortablePlayerSessions.carries(p,id,asset),"Loss of portable device ends eligibility");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void otherPlayersOptInAndStopAtTenBlockBoundary(GameTestHelper h){
        var a=new Actor(h.getLevel());var b=new Actor(h.getLevel());a.setPos(2,70,2);b.setPos(7,70,2);
        h.assertTrue(PortablePlayerSessions.hears(a,a,false),"Own use needs no audience opt-in");
        h.assertTrue(!PortablePlayerSessions.hears(b,a,false)&&PortablePlayerSessions.hears(b,a,true),"Guest must first opt in");
        b.setPos(12,70,2);h.assertTrue(!PortablePlayerSessions.hears(b,a,true),"At ten blocks sound is silent");
        var nether=h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        h.assertTrue(nether!=null,"Nether dimension must exist in test server");
        var elsewhere=new Actor(nether);elsewhere.setPos(2,70,2);
        h.assertTrue(!PortablePlayerSessions.hears(elsewhere,a,true),"Identical coordinates in a different dimension must stay silent");
        b.setPos(3,70,2);b.automated=true;h.assertTrue(!PortablePlayerSessions.hears(b,a,true),"Automation actors cannot receive media");
        b.automated=false;b.disconnected=true;h.assertTrue(!PortablePlayerSessions.hears(b,a,true),"Disconnected listeners have no route");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void onlyConsentingCurrentListenerGetsCueAndTickRevokesItsRoute(GameTestHelper h)throws Exception{
        var level=h.getLevel();var server=level.getServer();
        var owner=new Actor(level);var guest=new Actor(level);var outsider=new Actor(level);
        owner.setPos(2,70,2);guest.setPos(7,70,2);outsider.setPos(3,70,2);
        var people=java.util.Map.of(owner.getUUID(),owner,guest.getUUID(),guest,outsider.getUUID(),outsider);
        var publications=new java.util.HashMap<UUID,ru.custommusic.media.PublishedMediaStore.Item>();
        var received=new java.util.HashMap<UUID,java.util.List<net.minecraft.network.protocol.common.custom.CustomPacketPayload>>();
        var book=new PortablePlayerSessions.Book(people::get,publications::get,(p,msg)->received.computeIfAbsent(p.getUUID(),k->new java.util.ArrayList<>()).add(msg));
        var device=new ItemStack(CustomMusic.PORTABLE_MUSIC_PLAYER.get());var disc=new ItemStack(CustomMusic.DISC.get());
        var id=PortableMusicPlayerItem.ensure(device);var asset=UUID.randomUUID();
        DiscData.writePublished(disc,asset.toString(),"Synthetic fixture",12000);
        owner.getInventory().setItem(20,device);owner.setItemInHand(InteractionHand.OFF_HAND,disc);
        byte[] data=new byte[417*400]; // inert MPEG framing test data; never sent to audio hardware
        for(int at=0;at<data.length;at+=417){data[at]=(byte)255;data[at+1]=(byte)251;data[at+2]=(byte)144;}
        var file=java.nio.file.Files.createTempFile("cm-portable-test-", ".bin");
        try{
            java.nio.file.Files.write(file,data);
            var pub=new ru.custommusic.media.PublishedMediaStore.Item(asset,owner.getUUID(),"Fixture",".mp3",data.length,12000);
            publications.put(asset,pub);
            var src=new PortablePlayerSessions.Source(owner,id,pub,file);
            src.index=PortableTrackIndex.open(file,data.length);src.started=System.nanoTime()-2_000_000_000L;
            book.sources.put(owner.getUUID(),src);book.listeners.add(guest.getUUID());
            PortablePlayerSessions.advance(server,book,true);
            h.assertTrue(book.views.size()==2&&received.containsKey(owner.getUUID())&&received.containsKey(guest.getUUID())&&!received.containsKey(outsider.getUUID()),"Only owner and opted-in audience get a cue");
            var v=book.views.get(guest.getUUID());var cue=(PortablePlayerNetwork.Cue)received.get(guest.getUUID()).getFirst();
            h.assertTrue(!cue.heartbeat()&&cue.start()>0&&PortablePlayerSessions.activeRoute(server,book,guest,v),"Late join gets a current, authorized seek cursor");
            h.assertTrue(!PortablePlayerSessions.activeRoute(server,book,outsider,v),"Another recipient cannot reuse the view");
            guest.setPos(12,70,2);
            h.assertTrue(!PortablePlayerSessions.activeRoute(server,book,guest,v),"Frame authorization observes movement before next tick");
            PortablePlayerSessions.advance(server,book,false);
            h.assertTrue(!book.views.containsKey(guest.getUUID())&&received.get(guest.getUUID()).getLast() instanceof PortablePlayerNetwork.Stop stop&&stop.handle().equals(v.handle),"Range exit stops the exact voice");
            guest.setPos(3,70,2);PortablePlayerSessions.advance(server,book,true);
            var replacement=book.views.get(guest.getUUID());
            h.assertTrue(replacement!=null&&!replacement.handle.equals(v.handle)&&!PortablePlayerSessions.activeRoute(server,book,guest,v),"Reentry gets a fresh handle; prior held reads remain denied");
            publications.remove(asset);
            h.assertTrue(!PortablePlayerSessions.activeRoute(server,book,guest,replacement),"Unpublishing immediately invalidates a pending slice");
            PortablePlayerSessions.advance(server,book,false);
            h.assertTrue(book.sources.isEmpty()&&book.views.isEmpty(),"Revocation removes source and all audience views");
            publications.put(asset,pub);book.sources.put(owner.getUUID(),src);PortablePlayerSessions.advance(server,book,true);
            owner.getInventory().setItem(20,ItemStack.EMPTY);PortablePlayerSessions.advance(server,book,false);
            h.assertTrue(book.sources.isEmpty()&&book.views.isEmpty(),"Actually removing the player from inventory ends owner and audience sessions");
            owner.getInventory().setItem(20,device);PortablePlayerSessions.advance(server,book,true);
            h.assertTrue(book.sources.isEmpty()&&book.views.isEmpty(),"Picking it up does not auto-restart");
        }finally{java.nio.file.Files.deleteIfExists(file);}
        h.succeed();
    }
}
