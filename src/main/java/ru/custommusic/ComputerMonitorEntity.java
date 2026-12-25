package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class ComputerMonitorEntity extends BlockEntity {
    private UUID id=UUID.randomUUID(),owner;
    private StationBinding peer;
    public ComputerMonitorEntity(BlockPos pos,BlockState state){super(CustomMusic.COMPUTER_MONITOR_ENTITY.get(),pos,state);}
    void placed(UUID uuid){id=UUID.randomUUID();owner=uuid;peer=null;setChanged();}
    void updatePower(){
        if(level==null||level.isClientSide)return;
        if(getBlockState().getValue(ComputerMonitorBlock.ON))level.setBlock(worldPosition,getBlockState().setValue(ComputerMonitorBlock.ON,false),3);
    }
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.saveAdditional(t,lookup);t.putUUID("MonitorId",id);if(owner!=null)t.putUUID("MonitorOwner",owner);StationLinks.save(t,peer);
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.loadAdditional(t,lookup);id=t.hasUUID("MonitorId")?t.getUUID("MonitorId"):UUID.randomUUID();owner=t.hasUUID("MonitorOwner")?t.getUUID("MonitorOwner"):null;peer=StationLinks.read(t);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){var t=saveWithoutMetadata(lookup);t.remove("MonitorOwner");StationLinks.strip(t);return t;}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public void removeComponentsFromTag(CompoundTag t){super.removeComponentsFromTag(t);t.remove("MonitorId");t.remove("MonitorOwner");StationLinks.strip(t);}
}
