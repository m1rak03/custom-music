package ru.custommusic;
import net.minecraft.core.*;import net.minecraft.nbt.*;import net.minecraft.network.chat.*;import net.minecraft.world.*;import net.minecraft.world.entity.player.*;import net.minecraft.world.inventory.*;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.level.block.state.*;import java.util.*;
public final class ServerStorageEntity extends BlockEntity implements MenuProvider {
 public UUID id=UUID.randomUUID(),owner;public ServerStorageEntity(BlockPos p,BlockState s){super(CustomMusic.STORAGE_ENTITY.get(),p,s);}
 protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){super.saveAdditional(t,p);t.putUUID("Device",id);if(owner!=null)t.putUUID("Owner",owner);}protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){super.loadAdditional(t,p);if(t.hasUUID("Device"))id=t.getUUID("Device");owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;}
 public void onLoad(){super.onLoad();ru.custommusic.network.MediaNetworks.changed(level,worldPosition);}
 public void setRemoved(){ru.custommusic.network.MediaNetworks.changed(level,worldPosition);super.setRemoved();}
 public Component getDisplayName(){return Component.translatable("block.custommusic.server_storage");}public AbstractContainerMenu createMenu(int n,Inventory i,Player p){return new ServerStorageMenu(n,i,worldPosition);}
 private long nextPanelInfo;
 public void refreshPanel(){
  if(!(level instanceof net.minecraft.server.level.ServerLevel server)||isRemoved()||!level.hasChunkAt(worldPosition)||level.getBlockEntity(worldPosition)!=this)return;
  var old=getBlockState();var next=old.setValue(ServerStorageBlock.PANEL_STATE,ServerStorageNetwork.panelState(server,id));
  if(old!=next)level.setBlock(worldPosition,next,3);
 }
 boolean inspect(net.minecraft.server.level.ServerPlayer player){
  if(!(level instanceof net.minecraft.server.level.ServerLevel server)||!EquipmentPanelAccess.near(player,level,worldPosition)||level.getBlockEntity(worldPosition)!=this)return false;
  long now=level.getGameTime();if(now<nextPanelInfo)return true;nextPanelInfo=now+10;
  var ids=group();var summary=ServerStorageNetwork.panelSummary(server,ids);
  Component capacity=Component.translatable("storage.custommusic.capacity",ids.size(),ids.size()*16L);
  Component details=summary==null?Component.translatable("storage.panel.custommusic.unavailable"):
    Component.translatable("storage.panel.custommusic.summary",summary.files(),String.format(java.util.Locale.ROOT,"%.1f",summary.bytes()/1048576.0));
  player.displayClientMessage(capacity.copy().append(" • ").append(details),true);refreshPanel();return true;
 }
 public Set<UUID> group(){var seen=new HashSet<BlockPos>();var ids=new HashSet<UUID>();var q=new ArrayDeque<BlockPos>();q.add(worldPosition);while(!q.isEmpty()&&seen.size()<256){var p=q.remove();if(!seen.add(p)||!level.hasChunkAt(p)||!(level.getBlockEntity(p) instanceof ServerStorageEntity e))continue;ids.add(e.id);for(var d:Direction.values())if(level.hasChunkAt(p.relative(d))&&level.getBlockEntity(p.relative(d)) instanceof ServerStorageEntity)q.add(p.relative(d));}return ids;}
}