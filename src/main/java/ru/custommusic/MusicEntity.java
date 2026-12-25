package ru.custommusic;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import java.util.Arrays;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class MusicEntity extends BlockEntity implements Container, MenuProvider {
    public static final int CAPACITY = 20;
    // Server placement identity for a paired remote. Never exposed in portable items or tracking tags.
    private java.util.UUID remotePlacementId=java.util.UUID.randomUUID();
    private boolean needsRemoteIdSave=true;
    public java.util.UUID remotePlacementId(){return remotePlacementId;}
    void resetRemotePlacementId(){remotePlacementId=java.util.UUID.randomUUID();needsRemoteIdSave=false;setChanged();}
    private final NonNullList<ItemStack> items = NonNullList.withSize(CAPACITY, ItemStack.EMPTY);
    public int selected = 0;
    public boolean playing;
    public long offsetMs, startedTick;
    public int revision;
    public int volumePercent = 100;
    public int bassDb = 0;
    public String radioUrl = "", radioName = "";
    public int radioFrequency = 875;
    /** Ordinary tracking and portable radio drops redact the device bank; a recalled current source retains existing behavior. */
    private final RadioPresets.Station[] radioPresets = new RadioPresets.Station[RadioPresets.COUNT];
    private boolean radioAntennaExtended;
    private int radioPresetSelected=-1,radioPresetMaskView;
    public boolean radioAntennaExtended(){return radio()&&radioAntennaExtended;}
    public int radioPresetMask(){
        if(!radio())return 0;
        return level!=null&&level.isClientSide?radioPresetMaskView:RadioPresets.mask(radioPresets);
    }
    public int radioSelectedPreset(){
        if(!validPresetSlot(radioPresetSelected)||(radioPresetMask()&(1<<radioPresetSelected))==0)return -1;
        if(level==null||!level.isClientSide){
            var station=radioPresets[radioPresetSelected];
            if(station==null||!station.url().equals(radioUrl)||!station.name().equals(radioName)||station.frequency()!=radioFrequency)return -1;
        }
        return radioPresetSelected;
    }
    private static boolean validPresetSlot(int slot){return slot>=0&&slot<RadioPresets.COUNT;}
    public enum PanelResult {
        GUI,DENIED,UNCHANGED,VOLUME,POWER,PRESET_SAVED,PRESET_RECALLED,ANTENNA,TUNED,NO_STATION,EMPTY_PRESET,INVALID_PRESET;
        public boolean changed(){return this==VOLUME||this==POWER||this==PRESET_SAVED||this==PRESET_RECALLED||this==ANTENNA||this==TUNED;}
    }

    public MusicEntity(BlockPos pos, BlockState state) { super(CustomMusic.ENTITY.get(), pos, state); }
    @Override public void onLoad(){super.onLoad();MediaDeviceHooks.loaded.accept(this);if(level!=null&&!level.isClientSide){if(needsRemoteIdSave){needsRemoteIdSave=false;setChanged();}ru.custommusic.network.AudioNetworks.changed(level,worldPosition);}}
    @Override public void setRemoved(){MediaDeviceHooks.removed.accept(this);super.setRemoved();}
    public boolean writer() { return getBlockState().is(CustomMusic.WRITER.get()); }
    public boolean radio() { return getBlockState().is(CustomMusic.RADIO.get()); }
    public boolean liveRadio() { return radio() && !radioUrl.isEmpty(); }
    public void tuneRadio(String url,String name,int frequency) {
        if(!radio()) return;
        radioPresetSelected=-1;
        radioUrl=url;radioName=name.substring(0,Math.min(name.length(),128));radioFrequency=Math.clamp(frequency,875,1080);
        offsetMs=0;startedTick=level==null?0:level.getGameTime();playing=!url.isEmpty();changed();
    }
    /** Server-only use after the native block interaction validates the target and hit. */
    public PanelResult applyRadioPanel(RadioPanelLayout.Hit hit){
        if(level==null||level.isClientSide||isRemoved()||!radio()||hit==null||hit.action()==null)return PanelResult.DENIED;
        return switch(hit.action()){
            case GUI -> PanelResult.GUI;
            case INVALID -> PanelResult.DENIED;
            case VOLUME_DOWN,VOLUME_UP -> {
                int next=Math.clamp(volumePercent+(hit.action()==RadioPanelLayout.Action.VOLUME_UP?5:-5),0,100);
                if(next==volumePercent)yield PanelResult.UNCHANGED;
                action(5,next);yield PanelResult.VOLUME;
            }
            case POWER -> {
                if(!playing&&!liveRadio()&&DiscData.id(items.get(selected)).isEmpty())yield PanelResult.NO_STATION;
                action(0,0);yield PanelResult.POWER;
            }
            case ANTENNA -> {
                radioAntennaExtended=!radioAntennaExtended;panelMetadataChanged();yield PanelResult.ANTENNA;
            }
            case PRESET_SAVE -> saveRadioPreset(hit.slot());
            case PRESET_RECALL -> recallRadioPreset(hit.slot());
            case PRESET_PREVIOUS -> turnRadioKnob(-1);
            case PRESET_NEXT -> turnRadioKnob(1);
            case DIAL -> {
                if(hit.frequency()<875||hit.frequency()>1080)yield PanelResult.DENIED;
                yield recallOrTune(RadioPresets.nearest(radioPresets,hit.frequency()),hit.frequency());
            }
        };
    }
    private PanelResult turnRadioKnob(int direction) {
        return recallOrTune(RadioPresets.next(radioPresets,radioSelectedPreset(),radioFrequency,direction),
                Math.clamp(radioFrequency+direction,RadioPresets.MIN_FREQUENCY,RadioPresets.MAX_FREQUENCY));
    }
    private PanelResult recallOrTune(int slot,int frequency){
        if(slot>=0)return recallRadioPreset(slot);
        // An unprogrammed dial still works. Never relabel an active station or start
        // a stream just because someone moved the physical needle.
        if(liveRadio())return PanelResult.EMPTY_PRESET;
        if(radioFrequency==frequency)return PanelResult.UNCHANGED;
        radioFrequency=frequency;panelMetadataChanged();
        return PanelResult.TUNED;
    }
    private PanelResult saveRadioPreset(int slot){
        if(!validPresetSlot(slot))return PanelResult.DENIED;
        if(!liveRadio())return PanelResult.NO_STATION;
        var station=RadioPresets.validated(radioUrl,radioName,radioFrequency);
        if(station==null)return PanelResult.INVALID_PRESET;
        if(station.equals(radioPresets[slot])&&radioPresetSelected==slot)return PanelResult.UNCHANGED;
        radioPresets[slot]=station;radioPresetSelected=slot;panelMetadataChanged();
        return PanelResult.PRESET_SAVED;
    }
    private PanelResult recallRadioPreset(int slot){
        if(!validPresetSlot(slot)||radioPresets[slot]==null)return PanelResult.EMPTY_PRESET;
        var stored=radioPresets[slot];
        var station=RadioPresets.validated(stored.url(),stored.name(),stored.frequency());
        if(station==null)return PanelResult.EMPTY_PRESET;
        boolean differentSource=!station.url().equals(radioUrl);
        boolean differentMetadata=!station.name().equals(radioName)||station.frequency()!=radioFrequency;
        if(!differentSource&&!differentMetadata&&radioPresetSelected==slot)return PanelResult.UNCHANGED;
        radioPresetSelected=slot;
        radioUrl=station.url();radioName=station.name();radioFrequency=station.frequency();
        // Keep the existing playback intent (including an explicitly paused radio).
        // Only a genuinely different source invalidates the decoder revision.
        if(differentSource){offsetMs=0;startedTick=level.getGameTime();changed();}
        else if(differentMetadata)sync();
        else panelMetadataChanged();
        return PanelResult.PRESET_RECALLED;
    }
    private void panelMetadataChanged(){
        setChanged();
        if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);
    }
    public long position() {
        return offsetMs + (playing && level != null ? Math.max(0, level.getGameTime() - startedTick) * 50L : 0);
    }
    public void action(int action, int value) {
        if (writer()) return;
        if(liveRadio() && (action==1 || action==2 || action==4)) return;
        if (action == 5 || action == 6) {
            if (action == 5) volumePercent = Math.clamp(value, 0, 100);
            else bassDb = Math.clamp(value, -12, 12);
            // Mixer changes must not reset the track or its playback clock.
            sync();
            return;
        }
        switch (action) {
            case 0 -> { offsetMs = position(); playing = !playing && (liveRadio() || !DiscData.id(items.get(selected)).isEmpty()); }
            case 7 -> { playing = false; offsetMs = 0; } // Stop
            case 8 -> { if(playing||(!liveRadio()&&DiscData.id(items.get(selected)).isEmpty()))return;playing=true; } // Play
            case 9 -> { if(!playing)return;offsetMs=position();playing=false; } // Pause
            case 1 -> select(next(selected, -1));
            case 2 -> select(next(selected, 1));
            case 3 -> { if (value >= 0 && value < getContainerSize() && !DiscData.id(items.get(value)).isEmpty()) select(value); }
            case 4 -> {
                if(liveRadio()) return;
                long duration = DiscData.duration(items.get(selected));
                offsetMs = Math.clamp(position() + Math.clamp(value, -10, 10) * 1000L, 0, Math.max(0, duration - 1));
            }
            default -> { return; }
        }
        startedTick = level.getGameTime(); changed();
    }
    private int next(int from, int direction) {
        for (int i = 1; i <= getContainerSize(); i++) {
            int slot = Math.floorMod(from + i * direction, getContainerSize());
            if (!DiscData.id(items.get(slot)).isEmpty()) return slot;
        }
        return from;
    }
    private void select(int index) { radioUrl="";radioName="";radioPresetSelected=-1;selected = index; offsetMs = 0; playing = !DiscData.id(items.get(index)).isEmpty(); }
    public static void tick(Level level, BlockPos pos, BlockState state, MusicEntity e) {
        if (!e.playing || e.liveRadio()) return;
        ItemStack selectedDisc=e.items.get(e.selected);
        if(DiscData.published(selectedDisc)&&level instanceof net.minecraft.server.level.ServerLevel serverLevel){
            var service=ru.custommusic.media.ServerMediaLibrary.service(serverLevel.getServer());
            String trackId=DiscData.id(selectedDisc);
            boolean available=false;
            if(service!=null)try{available=service.audioItem(java.util.UUID.fromString(trackId))!=null;}
                catch(IllegalArgumentException ignored){}
            if(!available){
                e.playing=false;e.offsetMs=0;
                // If the media server is temporarily disabled, preserve the physical disc
                // so that re-enabling the service does not delete players' item metadata.
                if(service!=null)DiscData.clear(selectedDisc);
                e.changed();return;
            }
        }
        long duration = DiscData.duration(e.items.get(e.selected));
        if (duration <= 0 || e.position() >= duration) e.action(2, 0);
    }
    public void changed() {
        if (level != null && level.isClientSide) return;
        revision++; sync();
    }
    private void sync() {
        setChanged();
        ru.custommusic.network.AudioNetworks.sourceChanged(this);
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
    }
    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.saveAdditional(tag, lookup); ContainerHelper.saveAllItems(tag, items, lookup);
        tag.putUUID("RemotePlacementId",remotePlacementId);
        tag.putInt("selected", selected); tag.putBoolean("playing", playing);
        tag.putLong("offset", position()); tag.putLong("started", level == null ? 0 : level.getGameTime()); tag.putInt("revision", revision);
        tag.putInt("volumePercent", volumePercent); tag.putInt("bassDb", bassDb);
        tag.putString("radioUrl",radioUrl);tag.putString("radioName",radioName);tag.putInt("radioFrequency",radioFrequency);
        if(radio()){
            tag.putBoolean("radioAntennaExtended",radioAntennaExtended);
            tag.putInt("radioPresetSelected",radioSelectedPreset());
            var bank=new ListTag();
            for(int i=0;i<radioPresets.length;i++){
                var station=radioPresets[i];if(station==null)continue;
                var row=new CompoundTag();row.putInt("slot",i);row.putString("url",station.url());
                row.putString("name",station.name());row.putInt("frequency",station.frequency());bank.add(row);
            }
            tag.put("radioPresets",bank);
        }

    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup); items.clear(); ContainerHelper.loadAllItems(tag, items, lookup);
        if(tag.hasUUID("RemotePlacementId")){remotePlacementId=tag.getUUID("RemotePlacementId");needsRemoteIdSave=false;}else if(level==null||!level.isClientSide)needsRemoteIdSave=true;
        selected = Math.clamp(tag.getInt("selected"), 0, getContainerSize() - 1); playing = tag.getBoolean("playing");
        offsetMs = Math.max(0, tag.getLong("offset")); startedTick = tag.getLong("started"); revision = tag.getInt("revision");
        volumePercent = tag.contains("volumePercent") ? Math.clamp(tag.getInt("volumePercent"), 0, 100) : 100;
        bassDb = Math.clamp(tag.getInt("bassDb"), -12, 12);
        radioUrl=radio()?tag.getString("radioUrl"):"";radioName=tag.getString("radioName");radioFrequency=tag.contains("radioFrequency")?Math.clamp(tag.getInt("radioFrequency"),875,1080):875;
        Arrays.fill(radioPresets,null);radioPresetSelected=-1;radioPresetMaskView=0;radioAntennaExtended=false;
        if(radio()){
            radioAntennaExtended=tag.getBoolean("radioAntennaExtended");
            // Full save/load is bounded by the fixed bank. Ordinary update tags
            // contain only occupancy and selection; old saves have neither.
            if(tag.contains("radioPresets",Tag.TAG_LIST)){
                var bank=tag.getList("radioPresets",Tag.TAG_COMPOUND);
                if(bank.size()<=RadioPresets.COUNT)for(int i=0;i<bank.size();i++){
                    var row=bank.getCompound(i);
                    if(!row.contains("slot",Tag.TAG_INT)||!row.contains("url",Tag.TAG_STRING)||!row.contains("name",Tag.TAG_STRING)||!row.contains("frequency",Tag.TAG_INT))continue;
                    int slot=row.getInt("slot");if(!validPresetSlot(slot)||radioPresets[slot]!=null)continue;
                    radioPresets[slot]=RadioPresets.validated(row.getString("url"),row.getString("name"),row.getInt("frequency"));
                }
                radioPresetMaskView=RadioPresets.mask(radioPresets);
                int active=tag.contains("radioPresetSelected",Tag.TAG_INT)?tag.getInt("radioPresetSelected"):-1;
                if(validPresetSlot(active)&&radioPresets[active]!=null){
                    var station=radioPresets[active];
                    if(station.url().equals(radioUrl)&&station.name().equals(radioName)&&station.frequency()==radioFrequency)radioPresetSelected=active;
                }
            }else if(tag.contains("radioPresetMask",Tag.TAG_INT)){
                radioPresetMaskView=tag.getInt("radioPresetMask")&((1<<RadioPresets.COUNT)-1);
                int active=tag.contains("radioPresetSelected",Tag.TAG_INT)?tag.getInt("radioPresetSelected"):-1;
                if(validPresetSlot(active)&&(radioPresetMaskView&(1<<active))!=0)radioPresetSelected=active;
            }
        }
    }
    /** Shared tracking/speaker tags retain only the current source and visual bank state. */
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        var tag=saveWithoutMetadata(lookup);tag.remove("RemotePlacementId");
        if(radio()){
            tag.remove("radioPresets");
            tag.putInt("radioPresetMask",radioPresetMask());
        }
        return tag;
    }
    /** Portable ItemStack component data is client-visible: leave the old current source and
     * antenna/mixer state, but never export newly saved inactive station addresses. */
    public static void discardPortablePresetBank(CompoundTag tag){
        tag.remove("radioPresets");tag.remove("radioPresetMask");tag.remove("radioPresetSelected");tag.remove("RemotePlacementId");
    }
    @Override public void removeComponentsFromTag(CompoundTag tag){super.removeComponentsFromTag(tag);tag.remove("RemotePlacementId");}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
    @Override public Component getDisplayName(){return Component.translatable(writer()?"block.custommusic.writer":radio()?"block.custommusic.radio":"block.custommusic.player");}
    @Override public AbstractContainerMenu createMenu(int id, Inventory inv, Player player) { return new MusicMenu(id, inv, this); }
    @Override public int getContainerSize() { return writer() || radio() ? 1 : CAPACITY; }
    @Override public boolean isEmpty() { return items.stream().allMatch(ItemStack::isEmpty); }
    @Override public ItemStack getItem(int slot) { return items.get(slot); }
    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack result = ContainerHelper.removeItem(items, slot, count);
        if (!result.isEmpty()) { if (slot == selected) { playing = false; offsetMs = 0; } changed(); }
        return result;
    }
    @Override public ItemStack removeItemNoUpdate(int slot) { return ContainerHelper.takeItem(items, slot); }
    @Override public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (level == null || !level.isClientSide) {
            if (slot == selected) { playing = false; offsetMs = 0; }
            changed();
        }
    }
    @Override public boolean stillValid(Player player) { return level!=null && level.getBlockEntity(worldPosition)==this && ru.custommusic.compat.MovingAudio.worldPosition(level,player.position()).distanceToSqr(ru.custommusic.compat.MovingAudio.worldPosition(level,worldPosition))<=64; }
    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return !radio() && stack.is(CustomMusic.DISC.get()); }
    @Override public int getMaxStackSize() { return 1; }
    @Override public void clearContent() { items.clear(); playing = false; changed(); }
}
