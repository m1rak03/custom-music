package ru.custommusic;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.block.state.BlockState;
/** Reuses the authenticated Media Cable endpoint. No film/file data belongs in this entity. */
public final class ProjectorEntity extends DisplayEntity {
 public int distance=16,scale=100,offsetX,offsetY;public BlockPos screen;public String projection="no_screen";
 public ProjectorEntity(BlockPos p,BlockState s){super(CustomMusic.PROJECTOR_ENTITY.get(),p,s);aspect=1;}
 // Only an already-playing shared film on this exact wired PC can feed its automatic speakers.
 private java.util.UUID lastSoundComputer;
 private BlockPos lastSoundOrigin;
 private boolean playingOutput(){
  return enabled&&canSourceSharedAudio()&&sharedVideo.mode()==SharedPlayback.PLAYING
      &&computerId!=null&&computer!=null&&"connected".equals(route);
 }
 public boolean playingFor(ComputerEntity c){
  return playingOutput()&&c.isPowered()&&computerId.equals(c.id)&&computer.equals(c.getBlockPos());
 }
 @Override public void sync(){
  super.sync();ru.custommusic.network.ProjectionNetworks.changed(level,worldPosition);
  if(level instanceof net.minecraft.server.level.ServerLevel server){
   var id=playingOutput()?computerId:null;var origin=id==null?null:computer;
   if(!java.util.Objects.equals(lastSoundComputer,id)||!java.util.Objects.equals(lastSoundOrigin,origin)){
    lastSoundComputer=id;lastSoundOrigin=origin;
    ru.custommusic.network.MediaNetworks.eligibilityChanged(server,worldPosition);
   }
  }
 }
 public void applyProjection(BlockPos target,String state){if(java.util.Objects.equals(screen,target)&&projection.equals(state))return;screen=target;projection=state;super.sync();}
 protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){super.saveAdditional(t,p);t.putInt("Throw",distance);t.putInt("Scale",scale);t.putInt("OffsetX",offsetX);t.putInt("OffsetY",offsetY);if(screen!=null)t.putLong("Screen",screen.asLong());t.putString("Projection",projection);}
 protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){super.loadAdditional(t,p);distance=t.contains("Throw")?Math.clamp(t.getInt("Throw"),3,32):16;scale=t.contains("Scale")?Math.clamp(t.getInt("Scale"),25,200):100;offsetX=Math.clamp(t.getInt("OffsetX"),-32,32);offsetY=Math.clamp(t.getInt("OffsetY"),-32,32);screen=t.contains("Screen")?BlockPos.of(t.getLong("Screen")):null;projection=t.contains("Projection")?t.getString("Projection"):"no_screen";}
 public AbstractContainerMenu createMenu(int id,Inventory inv,Player p){if(level instanceof net.minecraft.server.level.ServerLevel l){ru.custommusic.network.MediaNetworks.flush(l);ru.custommusic.network.ProjectionNetworks.flush(l);}return new ProjectorMenu(id,inv,worldPosition);}
}
