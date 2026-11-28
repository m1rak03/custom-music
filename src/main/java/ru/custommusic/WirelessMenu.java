package ru.custommusic;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
public final class WirelessMenu extends AbstractContainerMenu {
 public final BlockPos pos;private final Player owner;private java.util.UUID expected;
 public WirelessMenu(int id,Inventory inv,BlockPos p){super(CustomMusic.WIRELESS_MENU.get(),id);pos=p.immutable();owner=inv.player;if(owner.level().getBlockEntity(pos) instanceof WirelessEntity w)expected=w.network;}
 public WirelessEntity device(){return owner.level().getBlockEntity(pos) instanceof WirelessEntity w&&(expected==null||expected.equals(w.network))?w:null;}
 public boolean stillValid(Player p){return p==owner&&device()!=null&&p.isAlive()&&p.distanceToSqr(pos.getCenter())<=64;}
 public void configure(Player p,String value,int range){var w=device();if(p.level().isClientSide||!stillValid(p)||w==null||!w.allowed(p))return;if(w.transmitter()&&value.startsWith("headphones:remove:")){
  try{w.unpairHeadphones(java.util.UUID.fromString(value.substring("headphones:remove:".length()).strip()));}catch(IllegalArgumentException ignored){}return;
 }if(w.transmitter()&&value.startsWith("headphones:")){
  try{w.pairHeadphones(java.util.UUID.fromString(value.substring("headphones:".length()).strip()));}catch(IllegalArgumentException ignored){}return;
 }if(w.transmitter()){w.name=value.strip().replaceAll("[\\p{Cntrl}]","");w.name=w.name.substring(0,Math.min(48,w.name.length()));w.range=Math.clamp(range,1,128);w.sync();}else{try{java.util.UUID id=java.util.UUID.fromString(value);var tx=ru.custommusic.network.AudioNetworks.transmitters((net.minecraft.server.level.ServerLevel)p.level()).stream().filter(t->t.network.equals(id)).findFirst().orElse(null);w.bind(p,tx);}catch(IllegalArgumentException ignored){}}}
 public boolean clickMenuButton(Player p,int button){var w=device();if(p.level().isClientSide||!stillValid(p)||w==null||!w.allowed(p)||button!=0||w.transmitter())return false;w.bound=null;w.sync();return true;}
 public ItemStack quickMoveStack(Player p,int index){return ItemStack.EMPTY;}
}
