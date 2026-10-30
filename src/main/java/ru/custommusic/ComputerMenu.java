package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class ComputerMenu extends AbstractContainerMenu {
 public final BlockPos pos;private final Player owner;
 public ComputerMenu(int id,Inventory inv,BlockPos pos){super(CustomMusic.COMPUTER_MENU.get(),id);this.pos=pos.immutable();owner=inv.player;}
 public ComputerEntity computer(){return owner.level().getBlockEntity(pos) instanceof ComputerEntity c?c:null;}
 public boolean stillValid(Player p){return p==owner&&p.isAlive()&&computer()!=null&&ru.custommusic.compat.MovingAudio.worldPosition(p.level(),p.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(p.level(),pos))<=64;}
 public boolean canControl(Player p){return !p.level().isClientSide&&stillValid(p)&&computer().allowed(p);}
 public boolean clickMenuButton(Player p,int button){if(!canControl(p)||button<0||button>19)return false;computer().command(button);return true;}
 public void broadcastChanges(){super.broadcastChanges();if(!owner.level().isClientSide&&computer()!=null&&computer().powered&&owner.level().getGameTime()%20==0)computer().refresh();}
 public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
}
