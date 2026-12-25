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

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class PhysicalStorageGameTests {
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
