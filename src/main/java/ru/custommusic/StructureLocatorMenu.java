package ru.custommusic;
import java.util.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;
public final class StructureLocatorMenu extends AbstractContainerMenu {
 private final Player owner;private final Level level;private final ItemStack stack;public final InteractionHand hand;public final UUID device,token;
 long sequence=-1;List<String> offered=List.of();String offeredDim="",selectedDim="",filter="";int dimPage,page;
 public StructureLocatorMenu(int id,Inventory inv,InteractionHand hand,UUID device,UUID token){super(CustomMusic.LOCATOR_MENU.get(),id);owner=inv.player;level=owner.level();this.hand=hand;this.device=device;this.token=token;stack=owner.getItemInHand(hand);}
 @Override public boolean stillValid(Player p){return p==owner&&p.level()==level&&p.isAlive()&&!p.isSpectator()&&(level.isClientSide||p instanceof ServerPlayer server&&!server.hasDisconnected()&&!server.isFakePlayer()&&p.getItemInHand(hand)==stack&&device.equals(StructureLocatorItem.device(stack)));}
 @Override public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
}
