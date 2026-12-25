package ru.custommusic;

import java.util.Objects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A native container action packet carries only the button number, never a target or a source. */
public final class PocketRemoteMenu extends AbstractContainerMenu {
    public static final int CONTROL=0,VOLUME_DOWN=1,VOLUME_UP=2,UNPAIR=3;
    public static final int UNPAIRED=0,READY=1,UNAVAILABLE=2;
    private final Player owner;
    private final Level origin;
    private final InteractionHand hand;
    private final ItemStack held;
    private PocketRemoteLink expected;
    private final SimpleContainerData data=new SimpleContainerData(4); // status, kind, active, volume

    public PocketRemoteMenu(int id,Inventory inv,InteractionHand hand){
        super(CustomMusic.POCKET_REMOTE_MENU.get(),id);
        owner=inv.player;origin=owner.level();this.hand=hand;held=owner.getItemInHand(hand);expected=PocketRemoteItem.link(held);
        data.set(1,-1);data.set(3,-1);addDataSlots(data);refresh();
    }

    @Override public boolean stillValid(Player p){
        if(p!=owner||p.level()!=origin||!p.isAlive()||p.isSpectator())return false;
        if(origin.isClientSide)return true;
        return p.getItemInHand(hand)==held&&held.is(CustomMusic.POCKET_REMOTE.get())&&Objects.equals(expected,PocketRemoteItem.link(held));
    }

    private BlockEntity target(){
        return owner instanceof ServerPlayer server&&stillValid(owner)?PocketRemoteControl.target(server,expected):null;
    }

    private void refresh(){
        if(origin.isClientSide)return;
        var entity=target();
        data.set(0,expected==null?UNPAIRED:entity==null?UNAVAILABLE:READY);
        data.set(1,entity==null?-1:PocketRemoteControl.kind(entity).ordinal());
        data.set(2,entity!=null&&PocketRemoteControl.active(entity)?1:0);
        data.set(3,entity==null?-1:PocketRemoteControl.volume(entity));
    }

    public int status(){return data.get(0);}
    public PocketRemoteLink.Kind kind(){
        int k=data.get(1);return k>=0&&k<PocketRemoteLink.Kind.values().length?PocketRemoteLink.Kind.values()[k]:null;
    }
    public boolean active(){return data.get(2)!=0;}
    public int volume(){return data.get(3);}

    @Override public boolean clickMenuButton(Player p,int button){
        if(origin.isClientSide||p.containerMenu!=this||!stillValid(p))return false;
        if(button==UNPAIR){
            if(expected==null)return false;
            PocketRemoteItem.writeLink(held,null);expected=null;p.getInventory().setChanged();refresh();return true;
        }
        if(button<CONTROL||button>VOLUME_UP)return false;
        boolean changed=PocketRemoteControl.action(target(),button);refresh();return changed;
    }

    @Override public void broadcastChanges(){refresh();super.broadcastChanges();}
    @Override public ItemStack quickMoveStack(Player p,int slot){return ItemStack.EMPTY;}
}
