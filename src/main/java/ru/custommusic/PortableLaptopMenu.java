package ru.custommusic;

import java.util.UUID;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;

/** Native held-item session. No position, ComputerEntity or world-network packet permission. */
public final class PortableLaptopMenu extends AbstractContainerMenu {
    private final Player owner;
    private final Level origin;
    private final InteractionHand hand;
    private final ItemStack held;
    private final UUID id;
    private final SimpleContainerData data=new SimpleContainerData(2);
    public PortableLaptopMenu(int index,Inventory inv,InteractionHand hand,UUID id){
        super(CustomMusic.LAPTOP_MENU.get(),index);owner=inv.player;origin=owner.level();this.hand=hand;this.id=id;held=owner.getItemInHand(hand);addDataSlots(data);refresh();
    }
    public UUID laptopId(){return id;}
    public boolean powered(){return data.get(0)==1;}public int theme(){return data.get(1);}
    @Override public boolean stillValid(Player p){
        if(p!=owner||p.level()!=origin||p.isSpectator()||!p.isAlive())return false;
        if(origin.isClientSide){
            // The first-use owner tag may arrive on a later inventory sync than the menu-open payload.
            var s=p.getItemInHand(hand);var v=PortableLaptopItem.state(s);
            return s.is(CustomMusic.LAPTOP.get())&&(v==null&&!PortableLaptopItem.hasState(s)||v!=null&&id.equals(v.id())&&v.mayUse(p.getUUID()));
        }
        if(!(p instanceof ServerPlayer server)||server.hasDisconnected()||p.getItemInHand(hand)!=held)return false;
        var v=PortableLaptopItem.state(held);return v!=null&&id.equals(v.id())&&v.mayUse(p.getUUID());
    }
    private void refresh(){
        if(origin.isClientSide)return;
        var v=PortableLaptopItem.state(held);
        if(v==null||!stillValid(owner)){data.set(0,0);data.set(1,0);return;}
        data.set(0,v.powered()?1:0);data.set(1,v.theme());
    }
    @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
    @Override public boolean clickMenuButton(Player p,int button){
        if(origin.isClientSide||p.containerMenu!=this||!stillValid(p))return false;
        var v=PortableLaptopItem.state(held);
        if(button==0)v=v.togglePower();else if(button==1&&v.powered())v=v.cycleTheme();else return false;
        PortableLaptopItem.write(held,v);p.getInventory().setChanged();refresh();return true;
    }
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
