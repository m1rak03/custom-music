package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public final class PocketRemoteGameTests {
    private static final InteractionHand HAND=InteractionHand.MAIN_HAND;
    private static final class Participant extends ServerPlayer {
        boolean spectator;
        Participant(ServerLevel level){super(level.getServer(),level,new GameProfile(UUID.randomUUID(),"remoteTest"),ClientInformation.createDefault());}
        @Override public boolean isSpectator(){return spectator;}
        @Override public boolean hasDisconnected(){return false;}
        @Override public void displayClientMessage(Component message,boolean overlay){}
        @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> writer){
            containerMenu=provider.createMenu(41,getInventory(),this);return OptionalInt.of(41);
        }
    }
    private static Participant holder(GameTestHelper h,BlockPos pos){
        var p=new Participant(h.getLevel());p.setPos(pos.getCenter());p.setItemInHand(HAND,new ItemStack(CustomMusic.POCKET_REMOTE.get()));return p;
    }
    private static void pair(GameTestHelper h,Participant p,BlockPos target){
        p.setShiftKeyDown(true);
        var context=new UseOnContext(p,HAND,new BlockHitResult(target.getCenter(),Direction.UP,target,false));
        h.assertTrue(CustomMusic.POCKET_REMOTE.get().useOn(context).consumesAction(),"Native sneak-use pairs current equipment");
        h.assertTrue(PocketRemoteItem.link(p.getItemInHand(HAND))!=null,"Server wrote a binding");
        p.setShiftKeyDown(false);
    }
    private static PocketRemoteMenu open(GameTestHelper h,Participant p){
        CustomMusic.POCKET_REMOTE.get().use(h.getLevel(),p,HAND);
        h.assertTrue(p.containerMenu instanceof PocketRemoteMenu,"Native item use opens remote menu");
        return (PocketRemoteMenu)p.containerMenu;
    }

    @GameTest(template="test_empty")
    public static void speakerRemotePairsAndControlsOnlySelectedDevice(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(),CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var speaker=(SpeakerEntity)level.getBlockEntity(pos);var other=(SpeakerEntity)level.getBlockEntity(pos.east());
        var p=holder(h,pos.south());pair(h,p,pos);var menu=open(h,p);
        h.assertTrue(menu.status()==PocketRemoteMenu.READY&&menu.kind()==PocketRemoteLink.Kind.SPEAKER&&menu.volume()==100,"Menu reports only authorized target state");
        h.assertTrue(menu.clickMenuButton(p,PocketRemoteMenu.VOLUME_DOWN)&&speaker.volumePercent==90&&other.volumePercent==100,"Only paired speaker volume changes");
        h.assertTrue(menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&!speaker.enabled&&other.enabled,"Only paired speaker toggles");
        h.assertTrue(!menu.clickMenuButton(p,99),"Unknown menu action rejected");
        for(int n=0;n<20;n++)menu.clickMenuButton(p,PocketRemoteMenu.VOLUME_DOWN);
        h.assertTrue(speaker.volumePercent==0,"Volume clamps to zero");
        for(int n=0;n<20;n++)menu.clickMenuButton(p,PocketRemoteMenu.VOLUME_UP);
        h.assertTrue(speaker.volumePercent==100,"Volume clamps to 100");
        h.assertTrue(menu.clickMenuButton(p,PocketRemoteMenu.UNPAIR)&&PocketRemoteItem.link(p.getItemInHand(HAND))==null,"Explicit unpair clears held item");
        h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&!speaker.enabled,"Unpaired menu cannot change equipment");
        h.succeed();
    }

    @GameTest(template="test_empty")
    public static void staleHandWrongOwnerOutOfRangeAndReplacementAreRejected(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var speaker=(SpeakerEntity)level.getBlockEntity(pos);
        var p=holder(h,pos.south());pair(h,p,pos);var menu=open(h,p);
        var exact=p.getItemInHand(HAND);p.setItemInHand(HAND,exact.copy());
        h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&speaker.enabled,"Exact held item replacement invalidates stale menu");
        var other=holder(h,pos.south());other.setItemInHand(HAND,exact.copy());var denied=open(h,other);
        h.assertTrue(denied.status()==PocketRemoteMenu.UNAVAILABLE&&denied.volume()==-1&&denied.kind()==null,"Denied menu reveals no device status");
        h.assertTrue(!denied.clickMenuButton(other,PocketRemoteMenu.CONTROL)&&speaker.enabled,"Possessing a copied remote never inherits its owner's control");
        menu=open(h,p);p.setPos(pos.offset(33,0,0).getCenter());
        h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&speaker.enabled,"Out-of-range action fails");
        p.setPos(pos.south().getCenter());p.spectator=true;
        h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&speaker.enabled,"Spectator cannot control equipment");p.spectator=false;
        level.removeBlock(pos,false);level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var replacement=(SpeakerEntity)level.getBlockEntity(pos);
        h.assertTrue(!replacement.placedOutputId().equals(speaker.placedOutputId())&&!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&replacement.enabled,"Replacement at same position is not paired");
        h.succeed();
    }

    @GameTest(template="test_empty")
    public static void pairingRequiresExplicitNearbySupportedDeviceAndClosingMenuRevokesAction(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));var writer=pos.east();
        level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        level.setBlockAndUpdate(writer,CustomMusic.WRITER.get().defaultBlockState());
        var speaker=(SpeakerEntity)level.getBlockEntity(pos);var p=holder(h,pos.south());
        var hit=new UseOnContext(p,HAND,new BlockHitResult(pos.getCenter(),Direction.UP,pos,false));
        h.assertTrue(!CustomMusic.POCKET_REMOTE.get().useOn(hit).consumesAction()&&PocketRemoteItem.link(p.getItemInHand(HAND))==null,"No silent pairing without sneak-use");
        pair(h,p,pos);var bound=PocketRemoteItem.link(p.getItemInHand(HAND));
        p.setShiftKeyDown(true);
        var invalid=new UseOnContext(p,HAND,new BlockHitResult(writer.getCenter(),Direction.UP,writer,false));
        h.assertTrue(!CustomMusic.POCKET_REMOTE.get().useOn(invalid).consumesAction()&&bound.equals(PocketRemoteItem.link(p.getItemInHand(HAND))),"Writer cannot replace a binding");
        p.setPos(pos.offset(9,0,0).getCenter());
        h.assertTrue(!CustomMusic.POCKET_REMOTE.get().useOn(hit).consumesAction()&&bound.equals(PocketRemoteItem.link(p.getItemInHand(HAND))),"Pairing itself requires nearby target");
        p.setPos(pos.south().getCenter());p.setShiftKeyDown(false);var menu=open(h,p);
        p.containerMenu=p.inventoryMenu;
        h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&speaker.enabled,"Closed menu cannot send actions");
        h.succeed();
    }

    @GameTest(template="test_empty")
    public static void wrongDimensionAndUnloadedTargetNeverLoadChunk(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos,CustomMusic.SMALL_SPEAKER.get().defaultBlockState());
        var e=(SpeakerEntity)level.getBlockEntity(pos);var p=holder(h,pos.south());pair(h,p,pos);
        var valid=PocketRemoteItem.link(p.getItemInHand(HAND));
        PocketRemoteItem.writeLink(p.getItemInHand(HAND),new PocketRemoteLink(p.getUUID(),ResourceLocation.parse("minecraft:the_nether"),pos,valid.device(),valid.kind()));
        var menu=open(h,p);h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&e.enabled,"Other dimension is not controlled");
        var far=new BlockPos(900000,70,900000);p.setPos(far.south().getCenter());
        PocketRemoteItem.writeLink(p.getItemInHand(HAND),new PocketRemoteLink(p.getUUID(),level.dimension().location(),far,valid.device(),valid.kind()));
        h.assertTrue(!level.hasChunkAt(far),"Fixture target chunk starts unloaded");
        menu=open(h,p);h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&!level.hasChunkAt(far),"Action never forces unloaded chunk");
        h.succeed();
    }

    @GameTest(template="test_empty")
    public static void sourceRemotePausesNeverStartsAndComputerPowerDoesNotPlaySource(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos,CustomMusic.RADIO.get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(),CustomMusic.COMPUTER.get().defaultBlockState());
        var radio=(MusicEntity)level.getBlockEntity(pos);var pc=(ComputerEntity)level.getBlockEntity(pos.east());
        var p=holder(h,pos.south());pair(h,p,pos);var menu=open(h,p);
        h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&!radio.playing,"Remote cannot start a paused radio");
        radio.playing=true;radio.offsetMs=17;radio.startedTick=level.getGameTime();
        h.assertTrue(menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&!radio.playing&&radio.offsetMs>=17,"Remote only pauses an active source");
        h.assertTrue(menu.clickMenuButton(p,PocketRemoteMenu.VOLUME_DOWN)&&radio.volumePercent==90&&!radio.playing&&radio.radioUrl.isEmpty(),"Volume never selects or starts source");
        var id=radio.remotePlacementId();var save=radio.saveWithoutMetadata(level.registryAccess());
        var persisted=new MusicEntity(pos,radio.getBlockState());persisted.loadWithComponents(save,level.registryAccess());
        h.assertTrue(id.equals(persisted.remotePlacementId())&&!radio.getUpdateTag(level.registryAccess()).hasUUID("RemotePlacementId"),"Stable source identity persists, but is never in tracking data");
        MusicEntity.discardPortablePresetBank(save);h.assertTrue(!save.hasUUID("RemotePlacementId"),"Portable radio data never copies placement identity");
        level.removeBlock(pos,false);level.setBlockAndUpdate(pos,CustomMusic.RADIO.get().defaultBlockState());
        var replacement=(MusicEntity)level.getBlockEntity(pos);
        h.assertTrue(!replacement.remotePlacementId().equals(id)&&!menu.clickMenuButton(p,PocketRemoteMenu.VOLUME_UP)&&replacement.volumePercent==100,"Replacement radio is not still bound");
        pair(h,p,pos.east());menu=open(h,p);h.assertTrue(menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&pc.powered,"Explicit PC power on");
        h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.VOLUME_UP)&&!replacement.playing,"PC remote never changes source volume/playback");
        h.assertTrue(menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&!pc.powered,"Explicit PC power off");
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void retiredDjAndTowerCannotPairOrAct(GameTestHelper h){
        var level=h.getLevel();var pos=h.absolutePos(new BlockPos(1,1,1));
        level.setBlockAndUpdate(pos,CustomMusic.EQUIPMENT.get(AudioEquipment.DJ).get().defaultBlockState());
        level.setBlockAndUpdate(pos.east(),CustomMusic.COMPUTER_TOWER.get().defaultBlockState());
        var dj=(SpeakerEntity)level.getBlockEntity(pos);var tower=(ComputerEntity)level.getBlockEntity(pos.east());
        var p=holder(h,pos.south());p.setShiftKeyDown(true);
        for(var target:List.of(pos,pos.east())){
            var context=new UseOnContext(p,HAND,new BlockHitResult(target.getCenter(),Direction.UP,target,false));
            h.assertTrue(!CustomMusic.POCKET_REMOTE.get().useOn(context).consumesAction()&&PocketRemoteItem.link(p.getItemInHand(HAND))==null,"Retired device cannot pair a remote");
        }
        p.setShiftKeyDown(false);
        PocketRemoteItem.writeLink(p.getItemInHand(HAND),new PocketRemoteLink(p.getUUID(),level.dimension().location(),pos,dj.placedOutputId(),PocketRemoteLink.Kind.SPEAKER));
        var menu=open(h,p);h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL),"Old DJ pairing cannot operate");
        PocketRemoteItem.writeLink(p.getItemInHand(HAND),new PocketRemoteLink(p.getUUID(),level.dimension().location(),pos.east(),tower.deviceId(),PocketRemoteLink.Kind.COMPUTER));
        menu=open(h,p);h.assertTrue(!menu.clickMenuButton(p,PocketRemoteMenu.CONTROL)&&!tower.powered,"Old tower pairing cannot power it");
        h.succeed();
    }
}
