package ru.custommusic.testing;

import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;
import ru.custommusic.network.AudioNetworks;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class PhysicalWirelessStorageGameTests {
    private static final class Participant extends ServerPlayer {
        int opens,messages;boolean spectator;
        Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"panelTest"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return false;}
        @Override public boolean isSpectator(){return spectator;}
        @Override public void displayClientMessage(Component m,boolean overlay){messages++;}
        @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> writer){
            opens++;containerMenu=provider.createMenu(61,getInventory(),this);return OptionalInt.of(61);
        }
    }
    private static BlockHitResult front(BlockPos p,Direction d,double u,double v){
        double x=u/16.,y=1-v/16.;
        Vec3 loc=switch(d){case NORTH->new Vec3(1-x,y,0);case SOUTH->new Vec3(x,y,1);case EAST->new Vec3(1,y,1-x);case WEST->new Vec3(0,y,x);default->throw new IllegalArgumentException();};
        return new BlockHitResult(loc.add(p.getX(),p.getY(),p.getZ()),d,p,false);
    }
    private static void near(Participant p,BlockPos b,Direction d){p.setPos(b.getCenter().add(d.getStepX()*1.5,0,d.getStepZ()*1.5));}
    private static boolean use(ServerLevel l,Participant p,BlockHitResult h){return l.getBlockState(h.getBlockPos()).useWithoutItem(l,p,h).consumesAction();}
    @GameTest(template="test_empty")
    public static void realTransmitterButtonsAndLampAcrossEveryFacing(GameTestHelper h){
        var l=h.getLevel();var b=h.absolutePos(new BlockPos(1,1,1));var p=new Participant(l);
        p.setItemInHand(InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(CustomMusic.TRANSMITTER.get()));
        for(var f:List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST)){
            l.removeBlock(b,false);var state=CustomMusic.TRANSMITTER.get().defaultBlockState().setValue(WirelessBlock.FACING,f);
            l.setBlockAndUpdate(b,state);var tx=(WirelessEntity)l.getBlockEntity(b);near(p,b,f);int before=p.opens;
            h.assertTrue(use(l,p,front(b,f,3,12))&&tx.range==48&&l.getBlockState(b).getValue(WirelessBlock.RANGE_STEP)==3,"Physical minus and range model");
            h.assertTrue(use(l,p,front(b,f,13,12))&&tx.range==64,"Physical plus restores actual range");
            h.assertTrue(use(l,p,front(b,f,8,12))&&tx.pairingOpen()&&l.getBlockState(b).getValue(WirelessBlock.PANEL_STATE)==2,"Physical pairing window and actual lamp");
            tx.pairingUntil=1;tx.refreshPanel();
            h.assertTrue(l.getBlockState(b).getValue(WirelessBlock.PANEL_STATE)==0,"Expiry closes visible lamp without new mutation");
            use(l,p,front(b,f,8,12));use(l,p,front(b,f,8,12));
            h.assertTrue(!tx.pairingOpen()&&tx.headphones.isEmpty()&&p.opens==before,"Open then close; no implicit pairing or menu");
            h.assertTrue(use(l,p,front(b,f,8,5))&&p.opens==before+1&&p.containerMenu instanceof WirelessMenu,"Unused front region retains GUI");
            p.spectator=true;
            h.assertTrue(!use(l,p,front(b,f,8,12))&&!tx.pairingOpen(),"Spectator cannot change pairing");
            p.spectator=false;p.setPos(b.offset(20,0,0).getCenter());
            h.assertTrue(!use(l,p,front(b,f,3,12))&&tx.range==64,"Far click rejected");
        }
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void receiverIndicatorReflectsActualRangeAndExplicitUnpair(GameTestHelper h){
        var l=h.getLevel();var b=h.absolutePos(new BlockPos(1,1,1));var p=new Participant(l);
        l.setBlockAndUpdate(b,CustomMusic.TRANSMITTER.get().defaultBlockState());l.setBlockAndUpdate(b.east(3),CustomMusic.RECEIVER_BLOCK.get().defaultBlockState());
        var tx=(WirelessEntity)l.getBlockEntity(b);var rx=(WirelessEntity)l.getBlockEntity(b.east(3));tx.owner=p.getUUID();near(p,rx.getBlockPos(),Direction.NORTH);
        h.assertTrue(rx.bind(p,tx),"Existing authorized pair");AudioNetworks.flush(l);rx.refreshPanel();
        h.assertTrue(l.getBlockState(rx.getBlockPos()).getValue(WirelessBlock.PANEL_STATE)==2,"Registered in-range graph edge");
        tx.range=1;tx.sync();AudioNetworks.flush(l);rx.refreshPanel();
        h.assertTrue(l.getBlockState(rx.getBlockPos()).getValue(WirelessBlock.PANEL_STATE)==1&&rx.bound.equals(tx.network),"Out-of-range amber preserves remembered UUID");
        tx.range=64;tx.sync();AudioNetworks.flush(l);rx.refreshPanel();
        h.assertTrue(l.getBlockState(rx.getBlockPos()).getValue(WirelessBlock.PANEL_STATE)==2,"Link restores on actual graph");
        use(l,p,front(rx.getBlockPos(),Direction.NORTH,13,12));h.assertTrue(rx.bound.equals(tx.network),"Unpair requires Shift");
        p.setShiftKeyDown(true);use(l,p,front(rx.getBlockPos(),Direction.NORTH,13,12));p.setShiftKeyDown(false);
        h.assertTrue(rx.bound==null&&l.getBlockState(rx.getBlockPos()).getValue(WirelessBlock.PANEL_STATE)==0,"Explicit physical disconnect clears only receiver link");
        h.assertTrue(use(l,p,front(rx.getBlockPos(),Direction.NORTH,8,12))&&p.containerMenu instanceof WirelessMenu,"Center button opens actual discovery list");
        var old=(WirelessMenu)p.containerMenu;l.removeBlock(rx.getBlockPos(),false);l.setBlockAndUpdate(rx.getBlockPos(),CustomMusic.RECEIVER_BLOCK.get().defaultBlockState());
        h.assertTrue(!old.stillValid(p),"Replacement invalidates old wireless menu");h.succeed();
    }
    @GameTest(template="test_empty")
    public static void storageInspectionIsReadOnlyAndKeepsRealMenu(GameTestHelper h){
        var l=h.getLevel();var b=h.absolutePos(new BlockPos(1,1,1));var p=new Participant(l);
        p.setItemInHand(InteractionHand.MAIN_HAND,new net.minecraft.world.item.ItemStack(CustomMusic.STORAGE.get()));
        l.setBlockAndUpdate(b,CustomMusic.STORAGE.get().defaultBlockState().setValue(ServerStorageBlock.FACING,Direction.WEST));
        l.setBlockAndUpdate(b.east(),CustomMusic.STORAGE.get().defaultBlockState());
        var e=(ServerStorageEntity)l.getBlockEntity(b);var before=e.saveWithoutMetadata(l.registryAccess()).copy();
        near(p,b,Direction.WEST);
        h.assertTrue(e.group().size()==2&&use(l,p,front(b,Direction.WEST,3,12))&&p.opens==0&&p.messages==1,"Status button reads actual connected two-block capacity; no menu needed");
        h.assertTrue(before.equals(e.saveWithoutMetadata(l.registryAccess())),"Status leaves identity, owner and persisted data unchanged");
        h.assertTrue(use(l,p,front(b,Direction.WEST,8,12))&&p.containerMenu instanceof ServerStorageMenu,"Ordinary button opens storage GUI");
        var stale=(ServerStorageMenu)p.containerMenu;l.removeBlock(b,false);l.setBlockAndUpdate(b,CustomMusic.STORAGE.get().defaultBlockState());
        h.assertTrue(!stale.stillValid(p),"Replaced storage cannot inherit old upload/read menu");
        p.setPos(b.offset(20,0,0).getCenter());int messages=p.messages;
        h.assertTrue(!use(l,p,front(b,Direction.NORTH,3,12))&&p.messages==messages,"No distant storage inspection");
        h.succeed();
    }
}
