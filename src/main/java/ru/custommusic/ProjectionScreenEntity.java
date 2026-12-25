package ru.custommusic;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.Objects;
/** Tiles cache topology once; only the lower-left controller draws the complete surface. */
public final class ProjectionScreenEntity extends BlockEntity {
 private long calibrationUntil;
 public long calibrationUntil(){return calibrationUntil;}
 public boolean toggleCalibration(){if(level==null||level.isClientSide)return false;long now=level.getGameTime();calibrationUntil=WallPanelGeometry.toggle(now,calibrationUntil);level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),2);return WallPanelGeometry.on(now,calibrationUntil);}
 public BlockPos anchor,projector;public int width=1,height=1;public boolean valid;
 public ProjectionScreenEntity(BlockPos p,BlockState s){super(CustomMusic.PROJECTION_SCREEN_ENTITY.get(),p,s);}
 public boolean controller(){return valid&&worldPosition.equals(anchor);}
 public void apply(BlockPos anchor,int width,int height,boolean valid,BlockPos projector){if(Objects.equals(this.anchor,anchor)&&this.width==width&&this.height==height&&this.valid==valid&&Objects.equals(this.projector,projector))return;this.anchor=anchor;this.width=width;this.height=height;this.valid=valid;this.projector=projector;setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
 public void onLoad(){super.onLoad();if(level!=null&&!level.isClientSide)calibrationUntil=0;ru.custommusic.network.ProjectionNetworks.changed(level,worldPosition);}
 protected void saveAdditional(CompoundTag t,HolderLookup.Provider p){super.saveAdditional(t,p);if(anchor!=null)t.putLong("Anchor",anchor.asLong());if(projector!=null)t.putLong("Projector",projector.asLong());t.putInt("Width",width);t.putInt("Height",height);t.putBoolean("Valid",valid);}
 protected void loadAdditional(CompoundTag t,HolderLookup.Provider p){super.loadAdditional(t,p);anchor=t.contains("Anchor")?BlockPos.of(t.getLong("Anchor")):null;projector=t.contains("Projector")?BlockPos.of(t.getLong("Projector")):null;width=Math.clamp(t.getInt("Width"),1,32);height=Math.clamp(t.getInt("Height"),1,32);valid=t.getBoolean("Valid");calibrationUntil=(level==null||level.isClientSide)?t.getLong("CalibrationUntil"):0;}
 public CompoundTag getUpdateTag(HolderLookup.Provider p){var t=saveWithoutMetadata(p);if(level!=null&&WallPanelGeometry.on(level.getGameTime(),calibrationUntil))t.putLong("CalibrationUntil",calibrationUntil);return t;}public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
}
