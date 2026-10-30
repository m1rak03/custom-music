package ru.custommusic;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
public final class WirelessEntity extends BlockEntity implements MenuProvider {
 public UUID network=UUID.randomUUID(),owner,bound;
 public String name="Audio";
 public int range=64;
 public WirelessEntity(BlockPos p,BlockState s){super(CustomMusic.WIRELESS_ENTITY.get(),p,s);}
 public boolean transmitter(){return getBlockState().is(CustomMusic.TRANSMITTER.get());}
 public boolean allowed(Player p){return owner!=null&&owner.equals(p.getUUID());}
 public boolean bind(Player p,WirelessEntity tx){if(!allowed(p)||transmitter()||tx==null||!tx.transmitter()||!tx.allowed(p)||tx.getLevel()!=level)return false;bound=tx.network;sync();return true;}
 public void sync(){setChanged();if(level!=null&&!level.isClientSide){level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);ru.custommusic.network.AudioNetworks.changed(level,worldPosition);}}
 @Override public void onLoad(){super.onLoad();if(level!=null&&!level.isClientSide)ru.custommusic.network.AudioNetworks.changed(level,worldPosition);}
 @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider l){super.saveAdditional(t,l);t.putUUID("Network",network);if(owner!=null)t.putUUID("Owner",owner);if(bound!=null)t.putUUID("Bound",bound);t.putString("Name",name);t.putInt("Range",range);}
 @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider l){super.loadAdditional(t,l);network=t.hasUUID("Network")?t.getUUID("Network"):UUID.randomUUID();owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;bound=t.hasUUID("Bound")?t.getUUID("Bound"):null;name=t.getString("Name");range=t.contains("Range")?Math.clamp(t.getInt("Range"),1,128):64;}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider l){return saveWithoutMetadata(l);}
 @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 public Component getDisplayName(){return Component.translatable(transmitter()?"block.custommusic.wireless_transmitter":"block.custommusic.wireless_receiver");}
 public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return new WirelessMenu(id,inv,worldPosition);}
}
