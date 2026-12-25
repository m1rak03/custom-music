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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import ru.custommusic.network.AudioNetworks;
import java.util.Objects;

public final class SpeakerEntity extends BlockEntity implements MenuProvider {
    public static final int RANGE=16;
    // Persisted placement identity, never included in tracking data.
    private java.util.UUID placedOutputId=java.util.UUID.randomUUID();
    private boolean needsOutputIdSave=true;
    // Disabled for existing worlds and new placements until explicitly configured.
    private final SpeakerRedstone redstone=new SpeakerRedstone();
    private int lastComparatorSignal;
    public SpeakerRedstone.Mode redstoneMode(){return redstone.mode();}
    public int redstoneOutput(){return equipment().emits()?redstone.output(enabled,volumePercent):0;}
    private Boolean redstoneSignal(){
        if(!(level instanceof net.minecraft.server.level.ServerLevel l))return null;
        // Native conductor queries may inspect the adjacent block on either side.
        if(!l.hasChunksAt(worldPosition.offset(-2,-2,-2),worldPosition.offset(2,2,2)))return null;
        return l.hasNeighborSignal(worldPosition);
    }
    boolean cycleRedstoneMode(){
        if(!(level instanceof net.minecraft.server.level.ServerLevel)||isRemoved()||!equipment().emits())return false;
        redstone.select(redstone.mode().next());
        if(redstone.mode()==SpeakerRedstone.Mode.PULSE)redstone.observe(redstoneSignal());
        sync();return true;
    }
    void redstoneNeighborChanged(){
        if(!(level instanceof net.minecraft.server.level.ServerLevel)||isRemoved()||!equipment().emits()||redstone.mode()!=SpeakerRedstone.Mode.PULSE)return;
        if(redstone.observe(redstoneSignal())){enabled=!enabled;sync();}
    }
    void updateComparator(){
        if(!(level instanceof net.minecraft.server.level.ServerLevel)||isRemoved())return;
        int signal=redstoneOutput();
        if(signal==lastComparatorSignal)return;
        lastComparatorSignal=signal; // Update before notifying, so reentrant neighbor updates cannot repeat.
        level.updateNeighbourForOutputSignal(worldPosition,getBlockState().getBlock());
    }

    private java.util.UUID voiceGeneration=java.util.UUID.randomUUID();
    public java.util.UUID voiceGeneration(){return voiceGeneration;}
    public java.util.UUID placedOutputId(){return placedOutputId;}
    void resetPlacedOutputId(){voiceGeneration=java.util.UUID.randomUUID();placedOutputId=java.util.UUID.randomUUID();needsOutputIdSave=false;redstone.select(SpeakerRedstone.Mode.OFF);setChanged();}
    public boolean usingPriority; public boolean prefersMediaRoute(){return mediaPreferred||usingPriority;}
    public boolean enabled=true,autoConnect=true,mediaPreferred;public AudioChannelRole mediaRole=AudioChannelRole.MIX;public java.util.UUID preferredMedia;public MediaRouteBinding rememberedRoute,backupRoute;public java.util.List<MediaRouteBinding> priorities=java.util.List.of();public final MediaFallbackState fallback=new MediaFallbackState();public boolean usingBackup;public String mediaState="pending";
    public int volumePercent=100,soundRange,bassDb,midDb,trebleDb,cutoff=120;
    public AudioEquipment equipment(){return AudioEquipment.of(getBlockState());}
    public BlockPos source,preferredSource,mediaComputer; public java.util.UUID mediaComputerId;
    public String networkState="pending";
    private CompoundTag sourceData;
    private boolean sourceRadio;
    private MusicEntity remote;
    public SpeakerEntity(BlockPos pos,BlockState state){super(CustomMusic.SPEAKER_ENTITY.get(),pos,state);soundRange=AudioEquipment.of(state).defaultRange;}
    @Override public void onLoad(){super.onLoad();
        if(equipment().retired()){
            clearActiveSource();clearActiveMediaRoute();
            if(level instanceof ServerLevel server){
                AudioNetworks.changed(level,worldPosition);ru.custommusic.network.MediaNetworks.changed(level,worldPosition);
                server.scheduleTick(worldPosition,getBlockState().getBlock(),1);setChanged();
            }
            return;
        }
        MediaDeviceHooks.loaded.accept(this);if(level!=null&&!level.isClientSide){clearActiveSource();
        if(level instanceof net.minecraft.server.level.ServerLevel server){
            if(rememberedRoute!=null&&rememberedRoute.valid()){
                if(preferredMedia==null&&rememberedRoute.explicit()){preferredMedia=rememberedRoute.id();mediaPreferred=true;}
                else if(preferredMedia!=null&&!preferredMedia.equals(rememberedRoute.id()))rememberedRoute=MediaRouteBinding.INVALID;
            }
            if(priorities.isEmpty()&&rememberedRoute==null&&"connected".equals(mediaState)&&(preferredMedia==null||Objects.equals(preferredMedia,mediaComputerId)))
                rememberedRoute=MediaRouteBinding.legacy(server,mediaComputerId,mediaComputer,null,preferredMedia!=null);
            clearActiveMediaRoute();ru.custommusic.network.MediaNetworks.changed(level,worldPosition);setChanged();
        }
        if(needsOutputIdSave){needsOutputIdSave=false;setChanged();}
        if(redstone.mode()==SpeakerRedstone.Mode.PULSE)redstone.observe(redstoneSignal());
        if(redstone.mode()==SpeakerRedstone.Mode.COMPARATOR){lastComparatorSignal=-1;level.scheduleTick(worldPosition,getBlockState().getBlock(),1);}
        AudioNetworks.changed(level,worldPosition);}}
    private void clearActiveSource(){source=null;sourceData=null;sourceRadio=false;networkState="pending";remote=null;}
    private void clearActiveMediaRoute(){usingPriority=false;usingBackup=false;fallback.clear();mediaComputer=null;mediaComputerId=null;mediaState="pending";}
    void resetPlacedMediaRoute(){priorities=java.util.List.of();preferredMedia=null;mediaPreferred=false;rememberedRoute=null;backupRoute=null;clearActiveMediaRoute();ru.custommusic.network.MediaNetworks.changed(level,worldPosition);}
    @Override public void setRemoved(){if(!equipment().retired())MediaDeviceHooks.removed.accept(this);super.setRemoved();}
    public MusicEntity sourceEntity(){
        if(equipment().retired()||level==null||source==null||!networkState.equals("connected"))return null;
        if(level.isClientSide){if(sourceData==null)return null;if(remote==null){remote=new MusicEntity(source,(sourceRadio?CustomMusic.RADIO.get():CustomMusic.PLAYER.get()).defaultBlockState());remote.setLevel(level);remote.loadWithComponents(sourceData,level.registryAccess());}return remote;}
        return level.hasChunkAt(source)&&level.getBlockEntity(source) instanceof MusicEntity music&&!music.writer()?music:null;
    }
    public void cycleSource(){AudioNetworks.cycle(this);}
    public void applyRoute(MusicEntity music,String status){
        if(equipment().retired())return;
        BlockPos next=music==null?null:music.getBlockPos();CompoundTag data=music==null?null:music.getUpdateTag(level.registryAccess());boolean radio=music!=null&&music.radio();
        if(Objects.equals(source,next)&&networkState.equals(status)&&Objects.equals(sourceData,data)&&sourceRadio==radio)return;
        source=next;networkState=status;sourceData=data;sourceRadio=radio;remote=null;sync();
    }
    public void sync(){setChanged();if(equipment().retired())return;if(level!=null&&!level.isClientSide){level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);updateComparator();}}
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider lookup){super.saveAdditional(tag,lookup);tag.putUUID("PlacedOutputId",placedOutputId);tag.putInt("RedstoneMode",redstone.mode().ordinal());if(rememberedRoute!=null)rememberedRoute.save(tag,"RememberedMediaRoute");MediaPriorities.save(tag,priorities);if(backupRoute!=null)backupRoute.save(tag,"BackupMediaRoute");tag.putBoolean("UsingBackup",usingBackup);tag.putInt("MediaRole",mediaRole.ordinal());tag.putBoolean("MediaPreferred",mediaPreferred);tag.putString("MediaState",mediaState);if(preferredMedia!=null)tag.putUUID("PreferredMedia",preferredMedia);if(mediaComputer!=null)tag.putLong("MediaComputer",mediaComputer.asLong());if(mediaComputerId!=null)tag.putUUID("MediaComputerId",mediaComputerId);tag.putInt("SoundRange",soundRange);tag.putInt("Bass",bassDb);tag.putInt("Mid",midDb);tag.putInt("Treble",trebleDb);tag.putInt("Cutoff",cutoff);tag.putBoolean("Enabled",enabled);tag.putInt("Volume",volumePercent);tag.putBoolean("AutoConnect",autoConnect);if(source!=null)tag.putLong("Source",source.asLong());if(preferredSource!=null)tag.putLong("PreferredSource",preferredSource.asLong());tag.putString("NetworkState",networkState);if(sourceData!=null)tag.put("SourceData",sourceData.copy());tag.putBoolean("SourceRadio",sourceRadio);}
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider lookup){
        super.loadAdditional(tag,lookup);rememberedRoute=MediaRouteBinding.read(tag,"RememberedMediaRoute");priorities=MediaPriorities.read(tag);backupRoute=MediaRouteBinding.read(tag,"BackupMediaRoute");usingBackup=tag.getBoolean("UsingBackup");usingPriority=tag.getBoolean("UsingPriority");
        if((level==null||level.isClientSide)&&tag.hasUUID("VoiceGeneration"))voiceGeneration=tag.getUUID("VoiceGeneration");
        if(tag.hasUUID("PlacedOutputId")){placedOutputId=tag.getUUID("PlacedOutputId");needsOutputIdSave=false;}
        else if(level==null||!level.isClientSide){needsOutputIdSave=true;}
        redstone.select(equipment().emits()?SpeakerRedstone.Mode.read(tag.getInt("RedstoneMode")):SpeakerRedstone.Mode.OFF);
        mediaRole=AudioChannelRole.read(tag.getInt("MediaRole"));mediaPreferred=tag.getBoolean("MediaPreferred");mediaState=tag.getString("MediaState");preferredMedia=tag.hasUUID("PreferredMedia")?tag.getUUID("PreferredMedia"):null;mediaComputer=tag.contains("MediaComputer")?BlockPos.of(tag.getLong("MediaComputer")):null;mediaComputerId=tag.hasUUID("MediaComputerId")?tag.getUUID("MediaComputerId"):null;soundRange=equipment().emits()?(tag.contains("SoundRange")?Math.clamp(tag.getInt("SoundRange"),1,256):equipment().defaultRange):0;bassDb=Math.clamp(tag.getInt("Bass"),-12,12);midDb=Math.clamp(tag.getInt("Mid"),-12,12);trebleDb=Math.clamp(tag.getInt("Treble"),-12,12);cutoff=tag.contains("Cutoff")?Math.clamp(tag.getInt("Cutoff"),60,200):120;enabled=!tag.contains("Enabled")||tag.getBoolean("Enabled");volumePercent=tag.contains("Volume")?Math.clamp(tag.getInt("Volume"),0,100):100;autoConnect=!tag.contains("AutoConnect")||tag.getBoolean("AutoConnect");source=tag.contains("Source")?BlockPos.of(tag.getLong("Source")):null;preferredSource=tag.contains("PreferredSource")?BlockPos.of(tag.getLong("PreferredSource")):source;networkState=tag.contains("NetworkState")?tag.getString("NetworkState"):"pending";sourceData=tag.contains("SourceData")?tag.getCompound("SourceData").copy():null;sourceRadio=tag.getBoolean("SourceRadio");
        if(equipment().retired()){clearActiveSource();clearActiveMediaRoute();return;}
        // Loading data into an already-placed speaker (e.g. /data merge) need
        // not invoke onLoad. Saved route snapshots are not server authorization.
        // Retain preferredSource above; only the loaded wired graph can restore
        // the effective source. CHECK never creates or loads a block entity.
        if(level instanceof ServerLevel server){
            clearActiveSource();
            var chunk=server.getChunkSource().getChunkNow(worldPosition.getX()>>4,worldPosition.getZ()>>4);
            if(!isRemoved()&&chunk!=null&&chunk.getBlockEntity(worldPosition,LevelChunk.EntityCreationType.CHECK)==this)
                AudioNetworks.changed(server,worldPosition);
            return;
        }
        // Keep a client's proxy identity across volume/EQ updates to avoid restarting its output.
        if(remote!=null&&source!=null&&remote.getBlockPos().equals(source)&&sourceData!=null&&remote.radio()==sourceRadio)remote.loadWithComponents(sourceData,lookup);else remote=null;
    }
 @Override public void removeComponentsFromTag(CompoundTag tag){super.removeComponentsFromTag(tag);tag.remove("PlacedOutputId");for(String key:java.util.List.of("RememberedMediaRoute","BackupMediaRoute","MediaPriorities","UsingPriority","UsingBackup","PreferredMedia","MediaPreferred","MediaComputer","MediaComputerId","MediaState"))tag.remove(key);}
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){if(equipment().retired())return new CompoundTag();var tag=saveWithoutMetadata(lookup);tag.remove("PlacedOutputId");tag.remove("RememberedMediaRoute");tag.remove("BackupMediaRoute");tag.remove("MediaPriorities");tag.putBoolean("UsingPriority",usingPriority);tag.putUUID("VoiceGeneration",voiceGeneration);return tag;}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return equipment().retired()?null:ClientboundBlockEntityDataPacket.create(this);}
    @Override public Component getDisplayName(){return Component.translatable("block.custommusic."+equipment().id);}
    @Override public AbstractContainerMenu createMenu(int id,Inventory inv,Player player){return equipment().retired()?null:new SpeakerMenu(id,inv,this);}
}
