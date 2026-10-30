package ru.custommusic;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

public final class ComputerEntity extends BlockEntity implements MenuProvider,MultimediaEndpoint {
 public UUID id=UUID.randomUUID(),owner;
 public boolean powered;
 public int theme;
 public String home="https://www.radio-browser.info/";
 public BlockPos selectedSource;
 public ListTag devices=new ListTag();
 public CompoundTag music=new CompoundTag();
 public ComputerEntity(BlockPos pos,BlockState state){super(CustomMusic.COMPUTER_ENTITY.get(),pos,state);}
 public UUID deviceId(){return id;} public BlockPos devicePosition(){return worldPosition;} public boolean isPowered(){return powered;}
 public Set<Capability> capabilities(){return Set.of(Capability.CONTROL);}
 public boolean allowed(Player p){return owner!=null&&owner.equals(p.getUUID())||p.hasPermissions(2);}
 @Override public void onLoad(){super.onLoad();if(level!=null&&!level.isClientSide)ru.custommusic.network.AudioNetworks.changed(level,worldPosition);}
 public java.util.List<BlockPos> connected(){return level instanceof ServerLevel server?ru.custommusic.network.AudioNetworks.connectedDevices(server,worldPosition):List.of();}
 public MusicEntity source(){if(!(level instanceof ServerLevel)||selectedSource==null||!connected().contains(selectedSource)||!level.hasChunkAt(selectedSource))return null;return level.getBlockEntity(selectedSource) instanceof MusicEntity e&&!e.writer()?e:null;}
 public void refresh(){if(!(level instanceof ServerLevel))return;ListTag next=new ListTag();var positions=connected();var sources=new ArrayList<BlockPos>();for(var p:positions){if(p.equals(worldPosition))continue;var state=level.getBlockState(p);CompoundTag row=new CompoundTag();row.putLong("Pos",p.asLong());row.putString("Block",net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());row.putString("Name",state.getBlock().getDescriptionId());next.add(row);if(level.getBlockEntity(p) instanceof MusicEntity e&&!e.writer())sources.add(p);}if(!sources.contains(selectedSource))selectedSource=sources.isEmpty()?null:sources.get(0);CompoundTag song=new CompoundTag();var source=source();if(source!=null){song.putBoolean("Playing",source.playing);song.putString("Title",source.liveRadio()?source.radioName:DiscData.title(source.getItem(source.selected)));song.putLong("Position",source.position());song.putInt("Volume",source.volumePercent);song.putInt("Bass",source.bassDb);}if(!devices.equals(next)||!music.equals(song)){devices=next;music=song;sync();}}
 public void command(int command){if(level==null||level.isClientSide)return;if(command==0){powered=!powered;sync();return;}if(!powered)return;if(command==1)refresh();else if(command==2){theme=(theme+1)%3;sync();}else if(command==15){var sources=connected().stream().filter(p->level.getBlockEntity(p) instanceof MusicEntity e&&!e.writer()).toList();int at=sources.indexOf(selectedSource);selectedSource=sources.isEmpty()?null:sources.get((at+1)%sources.size());refresh();sync();}else{var source=source();if(source!=null)switch(command){case 10->source.action(0,0);case 11->source.action(1,0);case 12->source.action(2,0);case 13->source.action(5,source.volumePercent-10);case 14->source.action(5,source.volumePercent+10);case 16->source.action(4,-10);case 17->source.action(4,10);case 18->source.action(6,source.bassDb-2);case 19->source.action(6,source.bassDb+2);default->{}}refresh();}}
 public boolean setHome(String value){try{var uri=java.net.URI.create(value.strip());if(value.length()>256||uri.getHost()==null||uri.getUserInfo()!=null||!(uri.getScheme().equalsIgnoreCase("http")||uri.getScheme().equalsIgnoreCase("https")))return false;home=uri.toString();sync();return true;}catch(Exception e){return false;}}
 public void sync(){setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
 @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){super.saveAdditional(t,lookup);t.putUUID("Device",id);if(owner!=null)t.putUUID("Owner",owner);t.putBoolean("Powered",powered);t.putInt("Theme",theme);t.putString("Home",home);if(selectedSource!=null)t.putLong("SelectedSource",selectedSource.asLong());}
 @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){super.loadAdditional(t,lookup);id=t.hasUUID("Device")?t.getUUID("Device"):UUID.randomUUID();owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;powered=t.getBoolean("Powered");theme=Math.clamp(t.getInt("Theme"),0,2);home=t.contains("Home")?t.getString("Home"):"https://www.radio-browser.info/";selectedSource=t.contains("SelectedSource")?BlockPos.of(t.getLong("SelectedSource")):null;devices=t.getList("Devices",10);music=t.getCompound("Music");}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){var t=saveWithoutMetadata(lookup);t.put("Devices",devices.copy());t.put("Music",music.copy());return t;}
 @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 public Component getDisplayName(){return Component.translatable("block.custommusic.multimedia_computer");}
 public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){refresh();return new ComputerMenu(id,inv,worldPosition);}
}
