package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class WirelessMenu extends AbstractContainerMenu {
 public final BlockPos pos;private final Player owner;private final net.minecraft.world.level.Level origin;private final WirelessEntity opened;private java.util.UUID expected;
 public WirelessMenu(int id,Inventory inv,BlockPos p){super(CustomMusic.WIRELESS_MENU.get(),id);pos=p.immutable();owner=inv.player;origin=owner.level();opened=origin.hasChunkAt(pos)&&origin.getBlockEntity(pos) instanceof WirelessEntity w?w:null;if(opened!=null)expected=opened.network;}
 public WirelessEntity device(){return owner.level()==origin&&origin.hasChunkAt(pos)&&origin.getBlockEntity(pos) instanceof WirelessEntity w&&!w.isRemoved()&&(origin.isClientSide?(expected==null||expected.equals(w.network)):(opened==w&&expected!=null&&expected.equals(w.network)))?w:null;}
 public boolean stillValid(Player p){return p==owner&&p.level()==origin&&device()!=null&&p.isAlive()&&!p.isSpectator()&&p.distanceToSqr(pos.getCenter())<=64&&(origin.isClientSide||origin.mayInteract(p,pos));}
 public void configure(Player p,String value,int range){var w=device();if(p.level().isClientSide||!stillValid(p)||w==null||!w.allowed(p))return;if(w.transmitter()&&value.startsWith("headphones:remove:")){
  try{w.unpairHeadphones(java.util.UUID.fromString(value.substring("headphones:remove:".length()).strip()));}catch(IllegalArgumentException ignored){}return;
 }if(w.transmitter()&&value.startsWith("headphones:")){
  try{w.pairHeadphones(java.util.UUID.fromString(value.substring("headphones:".length()).strip()));}catch(IllegalArgumentException ignored){}return;
 }if(w.transmitter()){w.name=value.strip().replaceAll("[\\p{Cntrl}]","");w.name=w.name.substring(0,Math.min(48,w.name.length()));w.range=Math.clamp(range,1,128);w.sync();}else{try{java.util.UUID id=java.util.UUID.fromString(value);var tx=ru.custommusic.network.AudioNetworks.transmitters((net.minecraft.server.level.ServerLevel)p.level()).stream().filter(t->t.network.equals(id)).findFirst().orElse(null);w.bind(p,tx);}catch(IllegalArgumentException ignored){}}}
 public boolean clickMenuButton(Player p,int button){var w=device();if(p.level().isClientSide||!stillValid(p)||w==null||!w.allowed(p)||button!=0||w.transmitter())return false;w.bound=null;w.sync();return true;}
 public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
}
