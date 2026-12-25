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
 public final HeadphonePairings headphones=new HeadphonePairings();
 public BlockPos headphonesSource;
 public String name="Audio";
 public int range=64;public long pairingUntil;public boolean pairingOpen(){return System.currentTimeMillis()<pairingUntil;}public void openPairing(){pairingUntil=System.currentTimeMillis()+60000;sync();}public void closePairing(){pairingUntil=0;sync();}
 public WirelessEntity(BlockPos p,BlockState s){super(CustomMusic.WIRELESS_ENTITY.get(),p,s);}
 public boolean transmitter(){return getBlockState().is(CustomMusic.TRANSMITTER.get());}
 public boolean allowed(Player p){return p!=null;}
 public boolean bind(Player p,WirelessEntity tx){if(!allowed(p)||transmitter()||tx==null||!tx.transmitter()||tx.getLevel()!=level||ru.custommusic.compat.MovingAudio.worldPosition(level,worldPosition).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,tx.worldPosition))>tx.range*(double)tx.range||!(tx.pairingOpen()||p.hasPermissions(2)||p.getUUID().equals(tx.owner)))return false;bound=tx.network;sync();return true;}
 public boolean pairHeadphones(UUID id){if(!headphones.add(id))return false;sync();return true;}
 public boolean unpairHeadphones(UUID id){if(!headphones.remove(id))return false;sync();return true;}
 public void setHeadphonesSource(BlockPos pos){if(java.util.Objects.equals(headphonesSource,pos))return;headphonesSource=pos;setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
 /** The lamp is a link/availability indicator, not an audio signal meter. */
 public void refreshPanel(){
    if(!(level instanceof net.minecraft.server.level.ServerLevel server)||isRemoved()||!level.hasChunkAt(worldPosition)||level.getBlockEntity(worldPosition)!=this)return;
    int state=transmitter()?(pairingOpen()?2:0):EquipmentPanelLayout.linkState(bound!=null,ru.custommusic.network.AudioNetworks.hasWirelessLink(server,this));
    int step=EquipmentPanelLayout.rangeStep(range);
    var old=getBlockState();var next=old.setValue(WirelessBlock.PANEL_STATE,state).setValue(WirelessBlock.RANGE_STEP,step);
    if(old!=next)level.setBlock(worldPosition,next,3);
 }
 public void sync(){setChanged();if(level!=null&&!level.isClientSide){level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);ru.custommusic.network.AudioNetworks.changed(level,worldPosition);refreshPanel();}}
 @Override public void onLoad(){super.onLoad();MediaDeviceHooks.loaded.accept(this);if(level!=null&&!level.isClientSide)ru.custommusic.network.AudioNetworks.changed(level,worldPosition);}
 @Override public void setRemoved(){MediaDeviceHooks.removed.accept(this);super.setRemoved();}
 @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider l){super.saveAdditional(t,l);t.putUUID("Network",network);if(owner!=null)t.putUUID("Owner",owner);if(bound!=null)t.putUUID("Bound",bound);t.remove("HeadphonesId");t.remove("HeadphonesIds");if(!headphones.isEmpty()){
  // Preserve legacy single-headset saves for old copies of the mod.
  t.putUUID("HeadphonesId",headphones.first());
  net.minecraft.nbt.ListTag ids=new net.minecraft.nbt.ListTag();
  for(UUID id:headphones.ids()){CompoundTag entry=new CompoundTag();entry.putUUID("Id",id);ids.add(entry);}
  t.put("HeadphonesIds",ids);
 }if(headphonesSource!=null)t.putLong("HeadphonesSource",headphonesSource.asLong());t.putString("Name",name);t.putInt("Range",range);}
 @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider l){super.loadAdditional(t,l);network=t.hasUUID("Network")?t.getUUID("Network"):UUID.randomUUID();owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;bound=t.hasUUID("Bound")?t.getUUID("Bound"):null;pairingUntil=t.getLong("PairingUntil");headphones.clear();
 if(t.contains("HeadphonesIds",net.minecraft.nbt.Tag.TAG_LIST)){
  var ids=t.getList("HeadphonesIds",net.minecraft.nbt.Tag.TAG_COMPOUND);
  for(int i=0;i<ids.size()&&headphones.size()<HeadphonePairings.MAX_LISTENERS;i++){
   var entry=ids.getCompound(i);if(entry.hasUUID("Id"))headphones.add(entry.getUUID("Id"));
  }
 }else if(t.hasUUID("HeadphonesId"))headphones.add(t.getUUID("HeadphonesId"));headphonesSource=t.contains("HeadphonesSource")?BlockPos.of(t.getLong("HeadphonesSource")):null;name=t.getString("Name");range=t.contains("Range")?Math.clamp(t.getInt("Range"),1,128):64;}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider l){var t=saveWithoutMetadata(l);t.putLong("PairingUntil",pairingUntil);return t;}
 @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 public Component getDisplayName(){return Component.translatable(transmitter()?"block.custommusic.wireless_transmitter":"block.custommusic.wireless_receiver");}
 public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return new WirelessMenu(id,inv,worldPosition);}
}
