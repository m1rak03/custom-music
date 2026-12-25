package ru.custommusic.testing;
import com.mojang.authlib.GameProfile;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.*;
import ru.custommusic.*;

@GameTestHolder(CustomMusic.ID) @PrefixGameTestTemplate(false)
public final class PortableLaptopGameTests {
    private static final class Participant extends ServerPlayer {
        boolean disconnected;
        Participant(ServerLevel l){super(l.getServer(),l,new GameProfile(UUID.randomUUID(),"laptopTester"),ClientInformation.createDefault());}
        @Override public boolean hasDisconnected(){return disconnected;}
        @Override public void displayClientMessage(Component message,boolean overlay){}
        @Override public OptionalInt openMenu(MenuProvider provider,Consumer<RegistryFriendlyByteBuf> writer){
            containerMenu=provider.createMenu(61,getInventory(),this);return OptionalInt.of(61);
        }
    }
    @GameTest(template="test_empty")
    public static void privateHeldSessionRejectsReplacementAndAnotherOwner(GameTestHelper h){
        var l=h.getLevel();var p=new Participant(l);p.setPos(h.absolutePos(new BlockPos(1,1,1)).getCenter());
        var laptop=new ItemStack(CustomMusic.LAPTOP.get());p.setItemInHand(InteractionHand.MAIN_HAND,laptop);
        CustomMusic.LAPTOP.get().use(l,p,InteractionHand.MAIN_HAND);
        h.assertTrue(p.containerMenu instanceof PortableLaptopMenu,"Native held-item menu");
        var m=(PortableLaptopMenu)p.containerMenu;var initial=PortableLaptopItem.state(laptop);
        h.assertTrue(initial!=null&&initial.owner().equals(p.getUUID())&&!m.powered(),"First use assigns private identity, starts off");
        h.assertTrue(!m.clickMenuButton(p,1)&&m.clickMenuButton(p,0)&&m.powered(),"Theme gated by actual power");
        h.assertTrue(m.clickMenuButton(p,1)&&m.theme()==1&&PortableLaptopItem.state(laptop).id().equals(initial.id()),"Theme persists without replacing identity");
        var copied=laptop.copy();p.setItemInHand(InteractionHand.MAIN_HAND,copied);
        h.assertTrue(!m.stillValid(p)&&!m.clickMenuButton(p,0),"Exact held replacement cannot keep prior session");
        CustomMusic.LAPTOP.get().use(l,p,InteractionHand.MAIN_HAND);
        h.assertTrue(p.containerMenu instanceof PortableLaptopMenu&&((PortableLaptopMenu)p.containerMenu).powered(),"Same owner may reopen with persisted state");
        var other=new Participant(l);other.setPos(p.position());other.setItemInHand(InteractionHand.MAIN_HAND,copied.copy());
        h.assertTrue(!CustomMusic.LAPTOP.get().use(l,other,InteractionHand.MAIN_HAND).getResult().consumesAction()&&!(other.containerMenu instanceof PortableLaptopMenu),"Different holder has no access to private device");
        var reopened=(PortableLaptopMenu)p.containerMenu;p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        h.assertTrue(!reopened.stillValid(p)&&!reopened.clickMenuButton(p,0),"Dropping item invalidates active session");
        h.succeed();
    }
    @GameTest(template="test_empty")
    public static void disconnectedHeldUserCannotMutateOrClaimLaptop(GameTestHelper h){
        var l=h.getLevel();var p=new Participant(l);p.setPos(h.absolutePos(new BlockPos(1,1,1)).getCenter());
        var laptop=new ItemStack(CustomMusic.LAPTOP.get());p.setItemInHand(InteractionHand.MAIN_HAND,laptop);CustomMusic.LAPTOP.get().use(l,p,InteractionHand.MAIN_HAND);
        var menu=(PortableLaptopMenu)p.containerMenu;var old=PortableLaptopItem.state(laptop);
        p.disconnected=true;
        h.assertTrue(!menu.stillValid(p)&&!menu.clickMenuButton(p,0)&&old.equals(PortableLaptopItem.state(laptop)),"Disconnect before logout invalidates held menu without changing power");
        var unclaimed=new ItemStack(CustomMusic.LAPTOP.get());p.setItemInHand(InteractionHand.MAIN_HAND,unclaimed);
        h.assertTrue(!CustomMusic.LAPTOP.get().use(l,p,InteractionHand.MAIN_HAND).getResult().consumesAction()&&PortableLaptopItem.state(unclaimed)==null,"Disconnected actor cannot claim new item");
        var other=new Participant(l);other.setPos(p.position());other.setItemInHand(InteractionHand.MAIN_HAND,unclaimed);
        CustomMusic.LAPTOP.get().use(l,other,InteractionHand.MAIN_HAND);
        h.assertTrue(PortableLaptopItem.state(unclaimed).owner().equals(other.getUUID()),"New live player may use the untouched item");h.succeed();
    }
}
