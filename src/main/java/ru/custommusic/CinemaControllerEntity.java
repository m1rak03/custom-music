package ru.custommusic;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.*;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import ru.custommusic.network.MediaNetworks;
public final class CinemaControllerEntity extends BlockEntity implements MenuProvider {
 public UUID id=UUID.randomUUID(),owner,targetId;public BlockPos target;public boolean running;public int idleLight=15,showLight=3;
 public CinemaControllerEntity(BlockPos p,BlockState s){super(CustomMusic.CINEMA_ENTITY.get(),p,s);}
 public boolean allowed(Player p){return p!=null;}
 public DisplayEntity target(){return level!=null&&target!=null&&level.hasChunkAt(target)&&level.getBlockEntity(target) instanceof DisplayEntity d&&d.id.equals(targetId)?d:null;}
 public void bindNext(Player p){if(!(level instanceof ServerLevel l)||!allowed(p))return;var choices=MediaNetworks.connected(l,worldPosition).stream().map(l::getBlockEntity).filter(DisplayEntity.class::isInstance).map(DisplayEntity.class::cast).filter(d->d.canView(p)).sorted(Comparator.comparing(d->d.id)).toList();int at=-1;for(int i=0;i<choices.size();i++)if(choices.get(i).id.equals(targetId))at=i;var d=choices.isEmpty()?null:choices.get((at+1)%choices.size());target=d==null?null:d.getBlockPos();targetId=d==null?null:d.id;running=false;applyLight();sync();}
 public boolean connected(){return level instanceof ServerLevel l&&target!=null&&MediaNetworks.connected(l,worldPosition).contains(target);}
 public boolean sourcePowered(DisplayEntity d){return d.computer!=null&&level.hasChunkAt(d.computer)&&level.getBlockEntity(d.computer) instanceof ComputerEntity c&&c.powered&&c.id.equals(d.computerId);}
 public boolean start(ServerPlayer p){var d=target();if(!allowed(p)||d==null||!(level instanceof ServerLevel l)||!MediaNetworks.connected(l,worldPosition).contains(target))return false;String error=SharedVideoNetwork.apply(p,d,new SharedVideoNetwork.Request(target,d.id,d.sharedVideo.session(),d.sharedVideo.revision(),SharedVideoNetwork.PLAY,"",0,0),SharedPlayback.now());if(!error.isEmpty())return false;running=true;for(var pos:MediaNetworks.connected(l,worldPosition))if(l.getBlockEntity(pos) instanceof SpeakerEntity s){s.preferredMedia=d.id;s.mediaPreferred=true;MediaNetworks.changed(l,pos);}MediaNetworks.flush(l);applyLight();sync();return true;}
 public void stop(ServerPlayer p){if(!allowed(p))return;var d=target();if(d!=null)SharedVideoNetwork.apply(p,d,new SharedVideoNetwork.Request(target,d.id,d.sharedVideo.session(),d.sharedVideo.revision(),SharedVideoNetwork.STOP,"",0,0),SharedPlayback.now());running=false;applyLight();sync();}
 public void applyLight(){if(level!=null&&!level.isClientSide&&getBlockState().getBlock() instanceof CinemaControllerBlock){int power=running?showLight:idleLight;if(getBlockState().getValue(CinemaControllerBlock.POWER)!=power)level.setBlock(worldPosition,getBlockState().setValue(CinemaControllerBlock.POWER,power),3);}}
 public static void tick(Level l,BlockPos p,BlockState state,CinemaControllerEntity c){if(c.running){var d=c.target();if(d==null||!c.connected()||!c.sourcePowered(d)||!d.enabled||d.sharedVideo.mode()==SharedPlayback.STOPPED||!d.route.equals("connected")){c.running=false;c.applyLight();c.sync();}}}
 public void onLoad(){super.onLoad();MediaNetworks.changed(level,worldPosition);if(level!=null&&!level.isClientSide)applyLight();}
 public void sync(){setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
 protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){super.saveAdditional(t,p);t.putUUID("Device",id);if(owner!=null)t.putUUID("Owner",owner);if(targetId!=null)t.putUUID("TargetId",targetId);if(target!=null)t.putLong("Target",target.asLong());t.putBoolean("Running",running);t.putInt("IdleLight",idleLight);t.putInt("ShowLight",showLight);}
 protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){super.loadAdditional(t,p);id=t.hasUUID("Device")?t.getUUID("Device"):UUID.randomUUID();owner=t.hasUUID("Owner")?t.getUUID("Owner"):null;targetId=t.hasUUID("TargetId")?t.getUUID("TargetId"):null;target=t.contains("Target")?BlockPos.of(t.getLong("Target")):null;running=t.getBoolean("Running");idleLight=t.contains("IdleLight")?Math.clamp(t.getInt("IdleLight"),0,15):15;showLight=t.contains("ShowLight")?Math.clamp(t.getInt("ShowLight"),0,15):3;}
 public CompoundTag getUpdateTag(HolderLookup.Provider p){return saveWithoutMetadata(p);}public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
 public Component getDisplayName(){return Component.translatable("block.custommusic.cinema_controller");}public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){return new CinemaControllerMenu(id,inv,worldPosition);}
}
