package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class DisplayMenu extends AbstractContainerMenu {
 private java.util.UUID expected;
 private final Player player;public final BlockPos pos;
 public DisplayMenu(int id,Inventory inv,BlockPos p){super(CustomMusic.DISPLAY_MENU.get(),id);player=inv.player;pos=p.immutable();if(player.level().getBlockEntity(pos) instanceof DisplayEntity e)expected=e.id;}
 public DisplayEntity display(){return player.level().hasChunkAt(pos)&&player.level().getBlockEntity(pos) instanceof DisplayEntity e&&(expected==null||expected.equals(e.id))?e:null;}
 public boolean stillValid(Player p){return p==player&&p.isAlive()&&display()!=null&&display().canView(p)&&p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64;}
 public boolean clickMenuButton(Player p,int command){var e=display();if(p.level().isClientSide||!stillValid(p)||e==null)return false;if(command>=20&&command<=22){if(!e.managesAccess(p))return false;e.access.toggle(DeviceAccess.Right.values()[command-20]);e.sync();return true;}if(command==0?!e.allowed(p):!e.canSettings(p))return false;switch(command){case 0->e.enabled=!e.enabled;case 1->e.brightness=Math.max(0,e.brightness-10);case 2->e.brightness=Math.min(100,e.brightness+10);case 3->e.aspect=(e.aspect+1)%5;case 5->{ru.custommusic.network.MediaNetworks.cycle(e);}case 4->{if(p.level() instanceof net.minecraft.server.level.ServerLevel server)ru.custommusic.network.MediaNetworks.flush(server);}default->{return false;}}e.sync();return true;}
 public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
}
