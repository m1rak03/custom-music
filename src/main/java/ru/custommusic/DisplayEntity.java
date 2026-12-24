package ru.custommusic;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.*;
public class DisplayEntity extends BlockEntity implements MenuProvider,MultimediaEndpoint {
 public final CinemaNotice cinemaNotice=new CinemaNotice();
 public final DeviceAccess access=new DeviceAccess();
 public final SharedPlayback sharedVideo=new SharedPlayback();public boolean sharedActive;
 public boolean hasSharedVideo(){return sharedActive||sharedVideo.configured();}
 public UUID id=UUID.randomUUID(),owner,computerId;public BlockPos computer;public UUID preferredComputer;
 public String channels="";public int channel;public String tvCountry="RU";public int tvStation;
 public boolean enabled=true;public int brightness=100,aspect;public String route="pending";
 /** Server-supplied, bounded presentation metadata; -1 means no presentation. */
 public int presentedApp=-1;public String presentedLine="",presentedDetail="",presentedLayout="";
 public DisplayEntity(BlockPos p,BlockState s){this(CustomMusic.DISPLAY_ENTITY.get(),p,s);}
 protected DisplayEntity(net.minecraft.world.level.block.entity.BlockEntityType<?> type,BlockPos p,BlockState s){super(type,p,s);}
 public UUID deviceId(){return id;}public BlockPos devicePosition(){return worldPosition;}public boolean isPowered(){return enabled;}public Set<Capability> capabilities(){return Set.of(Capability.VIDEO_OUTPUT);}
 public boolean allowed(Player p){return access.permits(p,owner,DeviceAccess.Right.CONTROL);} public boolean canView(Player p){return access.permits(p,owner,DeviceAccess.Right.VIEW);} public boolean canSettings(Player p){return access.permits(p,owner,DeviceAccess.Right.SETTINGS);} public boolean managesAccess(Player p){return p!=null;}
 public void applyRoute(ComputerEntity source,String status){BlockPos next=source==null?null:source.getBlockPos();UUID uuid=source==null?null:source.id;boolean changed=!Objects.equals(next,computer)||!Objects.equals(uuid,computerId)||!route.equals(status);
  computer=next;computerId=uuid;route=status;
  if(changed)sync();applyPresentation(source);
 }
 public void applyPresentation(ComputerEntity source){
  int app=source!=null&&source.powered&&source.presenting?source.presentationApp:-1;
  String line=app>=0?DesktopPresentation.line(source):"";
  String detail=app>=0?DesktopPresentation.detail(source):"";
  String layout=app>=0?source.desktopLayout:"";
  if(presentedApp==app&&presentedLine.equals(line)&&presentedDetail.equals(detail)&&presentedLayout.equals(layout))return;
  presentedApp=app;presentedLine=line;presentedDetail=detail;presentedLayout=layout;sync();}
 public boolean setChannels(String input){if(input.length()>8192)return false;String[] lines=input.strip().split("\n");if(lines.length>32)return false;for(String line:lines)if(!line.isBlank()){int split=line.indexOf("|");if(split<1||split>64)return false;try{var uri=java.net.URI.create(line.substring(split+1).strip());if(uri.getHost()==null||uri.getUserInfo()!=null||!(uri.getScheme().equalsIgnoreCase("http")||uri.getScheme().equalsIgnoreCase("https")))return false;}catch(Exception e){return false;}}channels=input.strip();channel=0;sync();return true;}
 public void selectOfficialChannel(String countryCode,int station){
  for(var nation:TvCountryGuide.COUNTRIES)if(nation.code().equalsIgnoreCase(countryCode)){
   tvCountry=nation.code();tvStation=Math.clamp(station,0,nation.channels().size()-1);sync();return;
  }
 }
 public void sync(){SharedVideoNetwork.track(this);setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
 public void onLoad(){super.onLoad();MediaDeviceHooks.loaded.accept(this);SharedVideoNetwork.track(this);ru.custommusic.network.MediaNetworks.changed(level,worldPosition);}
 @Override public void setRemoved(){MediaDeviceHooks.removed.accept(this);super.setRemoved();}
 protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){super.saveAdditional(t,p);access.save(t);t.put("SharedVideo",sharedVideo.save(SharedPlayback.now()));t.putString("Channels",channels);t.putInt("Channel",channel);t.putString("TvCountry",tvCountry);t.putInt("TvStation",tvStation);t.putUUID("Device",id);if(preferredComputer!=null)t.putUUID("PreferredComputer",preferredComputer);if(owner!=null)t.putUUID("Owner",owner);if(computerId!=null)t.putUUID("ComputerId",computerId);if(computer!=null)t.putLong("Computer",computer.asLong());t.putBoolean("Enabled",enabled);t.putInt("Brightness",brightness);t.putInt("Aspect",aspect);t.putString("Route",route);t.putInt("PresentedApp",presentedApp);t.putString("PresentedLine",presentedLine);t.putString("PresentedDetail",presentedDetail);t.putString("PresentedLayout",presentedLayout);}
 protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){super.loadAdditional(t,p);if(level==null||level.isClientSide)cinemaNotice.loadPublic(t);access.load(t);if(t.contains("SharedVideo",10))sharedVideo.load(t.getCompound("SharedVideo"),SharedPlayback.now());sharedActive=t.getBoolean("SharedActive")||sharedVideo.configured();channels=t.getString("Channels");channel=Math.max(0,t.getInt("Channel"));tvCountry=t.contains("TvCountry")?t.getString("TvCountry"):"RU";tvStation=Math.max(0,t.getInt("TvStation"));preferredComputer=t.hasUUID("PreferredComputer")?t.getUUID("PreferredComputer"):null;id=t.hasUUID("Device")?t.getUUID("Device"):UUID.randomUUID();owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;computerId=t.hasUUID("ComputerId")?t.getUUID("ComputerId"):null;computer=t.contains("Computer")?BlockPos.of(t.getLong("Computer")):null;enabled=!t.contains("Enabled")||t.getBoolean("Enabled");brightness=t.contains("Brightness")?Math.clamp(t.getInt("Brightness"),0,100):100;aspect=Math.clamp(t.getInt("Aspect"),0,4);route=t.getString("Route");presentedApp=t.contains("PresentedApp")?Math.clamp(t.getInt("PresentedApp"),-1,DesktopPresentation.COUNT-1):-1;presentedLine=DesktopPresentation.safe(t.getString("PresentedLine"));presentedDetail=DesktopPresentation.safe(t.getString("PresentedDetail"));String layout=DesktopLayout.validated(t.getString("PresentedLayout"));presentedLayout=presentedApp>=0&&layout!=null?layout:"";}
 @Override public void removeComponentsFromTag(CompoundTag tag){super.removeComponentsFromTag(tag);tag.remove("Device");}
 public CompoundTag getUpdateTag(HolderLookup.Provider p){var t=saveWithoutMetadata(p);t.remove("SharedVideo");t.putBoolean("SharedActive",hasSharedVideo());cinemaNotice.writeTracking(this,t);return t;}public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 public Component getDisplayName(){return Component.translatable(getBlockState().getBlock().getDescriptionId());}
 public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){if(level instanceof net.minecraft.server.level.ServerLevel server)ru.custommusic.network.MediaNetworks.flush(server);return new DisplayMenu(id,inv,worldPosition);}
}
