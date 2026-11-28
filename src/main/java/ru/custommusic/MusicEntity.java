package ru.custommusic;

import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class MusicEntity extends BlockEntity implements Container, MenuProvider {
    public static final int CAPACITY = 20;
    private final NonNullList<ItemStack> items = NonNullList.withSize(CAPACITY, ItemStack.EMPTY);
    public int selected = 0;
    public boolean playing;
    public long offsetMs, startedTick;
    public int revision;
    public int volumePercent = 100;
    public int bassDb = 0;
    public String radioUrl = "", radioName = "";
    public int radioFrequency = 875;
    public MusicEntity(BlockPos pos, BlockState state) { super(CustomMusic.ENTITY.get(), pos, state); }
    @Override public void onLoad(){super.onLoad();MediaDeviceHooks.loaded.accept(this);if(level!=null&&!level.isClientSide)ru.custommusic.network.AudioNetworks.changed(level,worldPosition);}
    @Override public void setRemoved(){MediaDeviceHooks.removed.accept(this);super.setRemoved();}
    public boolean writer() { return getBlockState().is(CustomMusic.WRITER.get()); }
    public boolean radio() { return getBlockState().is(CustomMusic.RADIO.get()); }
    public boolean liveRadio() { return radio() && !radioUrl.isEmpty(); }
    public void tuneRadio(String url,String name,int frequency) {
        if(!radio()) return;
        radioUrl=url;radioName=name.substring(0,Math.min(name.length(),128));radioFrequency=Math.clamp(frequency,875,1080);
        offsetMs=0;startedTick=level==null?0:level.getGameTime();playing=!url.isEmpty();changed();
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
    private void select(int index) { radioUrl="";radioName="";selected = index; offsetMs = 0; playing = !DiscData.id(items.get(index)).isEmpty(); }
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
        tag.putInt("selected", selected); tag.putBoolean("playing", playing);
        tag.putLong("offset", position()); tag.putLong("started", level == null ? 0 : level.getGameTime()); tag.putInt("revision", revision);
        tag.putInt("volumePercent", volumePercent); tag.putInt("bassDb", bassDb);
        tag.putString("radioUrl",radioUrl);tag.putString("radioName",radioName);tag.putInt("radioFrequency",radioFrequency);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider lookup) {
        super.loadAdditional(tag, lookup); items.clear(); ContainerHelper.loadAllItems(tag, items, lookup);
        selected = Math.clamp(tag.getInt("selected"), 0, getContainerSize() - 1); playing = tag.getBoolean("playing");
        offsetMs = Math.max(0, tag.getLong("offset")); startedTick = tag.getLong("started"); revision = tag.getInt("revision");
        volumePercent = tag.contains("volumePercent") ? Math.clamp(tag.getInt("volumePercent"), 0, 100) : 100;
        bassDb = Math.clamp(tag.getInt("bassDb"), -12, 12);
        radioUrl=radio()?tag.getString("radioUrl"):"";radioName=tag.getString("radioName");radioFrequency=tag.contains("radioFrequency")?Math.clamp(tag.getInt("radioFrequency"),875,1080):875;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup) { return saveWithoutMetadata(lookup); }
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
