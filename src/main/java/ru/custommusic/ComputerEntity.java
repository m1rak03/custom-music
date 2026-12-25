package ru.custommusic;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;

public final class ComputerEntity extends BlockEntity implements MenuProvider,MultimediaEndpoint {
 StationBinding stationPeer;
 Object stationEpoch=new Object();
 private boolean stationUnavailable;
 public boolean isTower(){return getBlockState().is(CustomMusic.COMPUTER_TOWER.get());}
 public boolean stationReady(){return !isTower()||StationLinks.monitor(this)!=null;}
 public StationBinding stationPeer(){return stationPeer;}
 boolean canConfigureStation(ServerPlayer p){return owner==null||owner.equals(p.getUUID())||p.hasPermissions(2);}
 /** Observe peer disappearance even while off; a recovered peer must not resurrect old menus. */
 boolean checkStationAvailability(){
  if(!isTower())return true;
  boolean ready=stationReady();
  if(!ready){if(!stationUnavailable){stationEpoch=new Object();stationUnavailable=true;}if(powered)stopStation();}
  else stationUnavailable=false;
  return ready;
 }
 void stopStation(){if(powered)command(0);}
 public final DeviceAccess access=new DeviceAccess();
 public UUID id=UUID.randomUUID(),owner;
 public boolean powered,sharedBrowser=true;
 // Ephemeral power epoch: every real transition or data reload invalidates outstanding group controls,
 // including dialogs opened by a different player on this same computer.
 private Object groupPowerEpoch=new Object();private Boolean routePower;private UUID routeOwner;
 private Object presentationGeneration=new Object();
 public Object presentationGeneration(){return presentationGeneration;}
 Object groupPowerEpoch(){return groupPowerEpoch;}
 /** Explicit public presentation mode. Personal Chromium tabs are never published. */
 public String storageSource="";public boolean presenting;public int presentationApp=DesktopPresentation.BROWSER;public String desktopLayout="";
 private long nextDesktopLayoutTick;
 public int theme;
 public String home="https://www.google.com/";
 public BlockPos selectedSource;
 public ListTag devices=new ListTag();
 public CompoundTag music=new CompoundTag();
 public ComputerEntity(BlockPos pos,BlockState state){super(CustomMusic.COMPUTER_ENTITY.get(),pos,state);}
 void resetPlacedIdentity(UUID newOwner){stationPeer=null;stationEpoch=new Object();stationUnavailable=false;if(isTower()){powered=false;presenting=false;desktopLayout="";storageSource="";presentationApp=DesktopPresentation.BROWSER;}id=UUID.randomUUID();owner=newOwner;presentationGeneration=new Object();groupPowerEpoch=new Object();ru.custommusic.network.MediaNetworks.changed(level,worldPosition);sync();}
 public UUID deviceId(){return id;} public BlockPos devicePosition(){return worldPosition;} public boolean isPowered(){return powered&&stationReady();}
 public Set<Capability> capabilities(){return Set.of(Capability.CONTROL,Capability.VIDEO_SOURCE);}
 public boolean allowed(Player p){return access.permits(p,owner,DeviceAccess.Right.CONTROL);} public boolean canView(Player p){return access.permits(p,owner,DeviceAccess.Right.VIEW);} public boolean canSettings(Player p){return access.permits(p,owner,DeviceAccess.Right.SETTINGS);} public boolean managesAccess(Player p){return p!=null;}
 @Override public void onLoad(){super.onLoad();if(level!=null&&!level.isClientSide){checkStationAvailability();routePower=powered;routeOwner=owner;ru.custommusic.network.AudioNetworks.changed(level,worldPosition);ru.custommusic.network.MediaNetworks.changed(level,worldPosition);}}
 public java.util.List<BlockPos> connected(){return level instanceof ServerLevel server?ru.custommusic.network.AudioNetworks.connectedDevices(server,worldPosition):List.of();}
 public MusicEntity source(){if(!(level instanceof ServerLevel)||selectedSource==null||!connected().contains(selectedSource)||!level.hasChunkAt(selectedSource))return null;return level.getBlockEntity(selectedSource) instanceof MusicEntity e&&!e.writer()?e:null;}
 public void refresh(){if(!(level instanceof ServerLevel))return;ListTag next=new ListTag();var positions=new java.util.LinkedHashSet<BlockPos>(connected());positions.addAll(ru.custommusic.network.MediaNetworks.connected((ServerLevel)level,worldPosition));var sources=new ArrayList<BlockPos>();for(var p:positions){if(p.equals(worldPosition))continue;var state=level.getBlockState(p);CompoundTag row=new CompoundTag();row.putLong("Pos",p.asLong());row.putString("Block",net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());row.putString("Name",state.getBlock().getDescriptionId());next.add(row);if(level.getBlockEntity(p) instanceof MusicEntity e&&!e.writer())sources.add(p);}if(!sources.contains(selectedSource))selectedSource=sources.isEmpty()?null:sources.get(0);CompoundTag song=new CompoundTag();var source=source();if(source!=null){song.putBoolean("Playing",source.playing);song.putString("Title",source.liveRadio()?source.radioName:DiscData.title(source.getItem(source.selected)));song.putLong("Position",source.position());song.putInt("Volume",source.volumePercent);song.putInt("Bass",source.bassDb);}if(!devices.equals(next)||!music.equals(song)){devices=next;music=song;sync();if(presenting&&(presentationApp==DesktopPresentation.MUSIC||presentationApp==DesktopPresentation.DEVICES))publishPresentation();}}
 public void publishPresentation(){
  if(!(level instanceof ServerLevel l))return;
  for(var pos:ru.custommusic.network.MediaNetworks.connected(l,worldPosition))if(l.hasChunkAt(pos)&&l.getBlockEntity(pos) instanceof DisplayEntity display
      &&id.equals(display.computerId)&&"connected".equals(display.route))display.applyPresentation(this);
 }
 public void command(int command){if(level==null||level.isClientSide)return;
  if(isTower()&&!stationReady()&&(!powered||command!=0))return;
  if(command==0){powered=!powered;presentationGeneration=new Object();groupPowerEpoch=new Object();ru.custommusic.network.MediaNetworks.eligibilityChanged(level,worldPosition);if(!powered){presenting=false;desktopLayout="";}sync();publishPresentation();return;}
  if(!powered)return;
  if(command==27||command==28+DesktopPresentation.VIDEO){for(var d:ru.custommusic.ServerStorageNetwork.outputs(this)){if(ServerStorageNetwork.asset(d.sharedVideo.url())!=null){d.sharedVideo.clear(SharedPlayback.now());d.sharedActive=false;d.sync();SharedVideoNetwork.refreshViewers(d);}}storageSource="";sync();}
  if(command==27){presentationGeneration=new Object();presenting=!presenting;if(!presenting)desktopLayout="";sync();publishPresentation();return;}
  if(command>=28&&command<28+DesktopPresentation.COUNT){
   int app=command-28;if(presentationApp!=app){presentationGeneration=new Object();presentationApp=app;sync();publishPresentation();}return;
  }
  if(command==1)refresh();else if(command==2){theme=(theme+1)%3;sync();}else if(command==15){var sources=connected().stream().filter(p->level.getBlockEntity(p) instanceof MusicEntity e&&!e.writer()).toList();int at=sources.indexOf(selectedSource);selectedSource=sources.isEmpty()?null:sources.get((at+1)%sources.size());refresh();sync();}else{var source=source();if(source!=null)switch(command){case 10->source.action(0,0);case 24->source.action(8,0);case 25->source.action(9,0);case 26->source.action(7,0);case 11->source.action(1,0);case 12->source.action(2,0);case 13->source.action(5,source.volumePercent-10);case 14->source.action(5,source.volumePercent+10);case 16->source.action(4,-10);case 17->source.action(4,10);case 18->source.action(6,source.bassDb-2);case 19->source.action(6,source.bassDb+2);default->{}}refresh();}}
 /** Only sanitized app IDs and normalized window geometry may be published. */
 public boolean setDesktopLayout(String value){
  if(!powered||!presenting||level==null||level.isClientSide||level.getGameTime()<nextDesktopLayoutTick)return false;
  String canonical=DesktopLayout.validated(value);
  if(canonical==null)return false;
  nextDesktopLayoutTick=level.getGameTime()+4;
  if(!desktopLayout.equals(canonical)){desktopLayout=canonical;sync();publishPresentation();}
  return true;
 }
 public boolean setHome(String value){try{var uri=java.net.URI.create(value.strip());if(value.length()>256||uri.getHost()==null||uri.getUserInfo()!=null||!(uri.getScheme().equalsIgnoreCase("http")||uri.getScheme().equalsIgnoreCase("https")))return false;home=uri.toString();sync();return true;}catch(Exception e){return false;}}
 public void sync(){setChanged();if(level instanceof ServerLevel server){
  if(routePower==null||routePower!=powered||!Objects.equals(routeOwner,owner)){routePower=powered;routeOwner=owner;ru.custommusic.network.MediaNetworks.eligibilityChanged(server,worldPosition);}
  level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);if(isTower()){var m=StationLinks.monitor(this);if(m!=null)m.updatePower();}
 }}
 @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){super.saveAdditional(t,lookup);if(isTower())StationLinks.save(t,stationPeer);access.save(t);t.putUUID("Device",id);if(owner!=null)t.putUUID("Owner",owner);t.putString("StorageSource",storageSource);t.putBoolean("Powered",powered);t.putBoolean("SharedBrowser",sharedBrowser);t.putBoolean("Presenting",presenting);t.putInt("PresentationApp",presentationApp);t.putString("DesktopLayout",desktopLayout);t.putInt("Theme",theme);t.putString("Home",home);if(selectedSource!=null)t.putLong("SelectedSource",selectedSource.asLong());}
 @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){super.loadAdditional(t,lookup);stationPeer=isTower()?StationLinks.read(t):null;stationEpoch=new Object();stationUnavailable=false;access.load(t);id=t.hasUUID("Device")?t.getUUID("Device"):UUID.randomUUID();owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;storageSource=t.getString("StorageSource");powered=t.getBoolean("Powered");presentationGeneration=new Object();groupPowerEpoch=new Object();sharedBrowser=true;presenting=powered&&t.getBoolean("Presenting");presentationApp=DesktopPresentation.valid(t.getInt("PresentationApp"))?t.getInt("PresentationApp"):DesktopPresentation.BROWSER;String canonical=DesktopLayout.validated(t.getString("DesktopLayout"));desktopLayout=presenting&&canonical!=null?canonical:"";theme=Math.clamp(t.getInt("Theme"),0,2);home=t.contains("Home")?t.getString("Home"):"https://www.google.com/";selectedSource=t.contains("SelectedSource")?BlockPos.of(t.getLong("SelectedSource")):null;devices=t.getList("Devices",10);music=t.getCompound("Music");}
 @Override public void removeComponentsFromTag(CompoundTag tag){super.removeComponentsFromTag(tag);tag.remove("Device");tag.remove("Owner");StationLinks.strip(tag);}
 @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){var t=saveWithoutMetadata(lookup);t.put("Devices",devices.copy());t.put("Music",music.copy());return t;}
 @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 public Component getDisplayName(){return Component.translatable(isTower()?"block.custommusic.computer_tower":"block.custommusic.multimedia_computer");}
 public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){if(!stationReady()||!canView(p))return null;if(isTower()&&level instanceof ServerLevel)checkStationAvailability();refresh();return new ComputerMenu(id,inv,worldPosition);}
}
