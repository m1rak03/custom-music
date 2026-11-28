package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class ProjectorMenu extends AbstractContainerMenu {
 private java.util.UUID expected;
 private final Player player;public final BlockPos pos;
 public ProjectorMenu(int id,Inventory inv,BlockPos pos){super(CustomMusic.PROJECTOR_MENU.get(),id);player=inv.player;this.pos=pos.immutable();if(player.level().getBlockEntity(pos) instanceof ProjectorEntity e)expected=e.id;}
 public ProjectorEntity projector(){return player.level().hasChunkAt(pos)&&player.level().getBlockEntity(pos) instanceof ProjectorEntity e&&(expected==null||expected.equals(e.id))?e:null;}
 public boolean stillValid(Player p){return p==player&&p.isAlive()&&projector()!=null&&projector().canView(p)&&p.distanceToSqr(pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5)<=64;}
 public boolean clickMenuButton(Player p,int command){var e=projector();if(p.level().isClientSide||!stillValid(p)||e==null)return false;if(command>=20&&command<=22){if(!e.managesAccess(p))return false;e.access.toggle(DeviceAccess.Right.values()[command-20]);e.sync();return true;}if(command==0?!e.allowed(p):!e.canSettings(p))return false;switch(command){case 0->e.enabled=!e.enabled;case 1->e.aspect=(e.aspect+1)%5;case 2->e.distance=Math.max(3,e.distance-1);case 3->e.distance=Math.min(32,e.distance+1);case 4->e.scale=Math.max(25,e.scale-5);case 5->e.scale=Math.min(200,e.scale+5);case 6->e.offsetX=Math.max(-32,e.offsetX-1);case 7->e.offsetX=Math.min(32,e.offsetX+1);case 8->e.offsetY=Math.max(-32,e.offsetY-1);case 9->e.offsetY=Math.min(32,e.offsetY+1);case 10->e.brightness=Math.max(0,e.brightness-10);case 11->e.brightness=Math.min(100,e.brightness+10);case 12->{e.scale=100;e.offsetX=e.offsetY=0;}case 13->{}case 14->{ru.custommusic.network.MediaNetworks.cycle(e);}default->{return false;}}e.sync();return true;}
 public ItemStack quickMoveStack(Player p,int i){return ItemStack.EMPTY;}
}
