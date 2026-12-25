package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class ComputerMonitorEntity extends BlockEntity {
    private UUID id=UUID.randomUUID(),owner;
    private StationBinding peer;
    public ComputerMonitorEntity(BlockPos pos,BlockState state){super(CustomMusic.COMPUTER_MONITOR_ENTITY.get(),pos,state);}
    public UUID id(){return id;}
    public StationBinding peer(){return peer;}
    boolean canConfigure(ServerPlayer p){return owner==null||owner.equals(p.getUUID())||p.hasPermissions(2);}
    void placed(UUID uuid){id=UUID.randomUUID();owner=uuid;setPeer(null);}
    void setPeer(StationBinding value){peer=value;setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
    void updatePower(){
        if(level==null||level.isClientSide)return;
        var c=station();boolean on=c!=null&&c.powered;
        if(getBlockState().getValue(ComputerMonitorBlock.ON)!=on)level.setBlock(worldPosition,getBlockState().setValue(ComputerMonitorBlock.ON,on),3);
    }
    public boolean bind(ServerPlayer p){return StationLinks.bindAdjacent(p,this,true);}
    public ComputerEntity station(){return StationLinks.tower(this);}
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.saveAdditional(t,lookup);t.putUUID("MonitorId",id);if(owner!=null)t.putUUID("MonitorOwner",owner);StationLinks.save(t,peer);
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.loadAdditional(t,lookup);id=t.hasUUID("MonitorId")?t.getUUID("MonitorId"):UUID.randomUUID();owner=t.hasUUID("MonitorOwner")?t.getUUID("MonitorOwner"):null;peer=StationLinks.read(t);
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){var t=saveWithoutMetadata(lookup);t.remove("MonitorOwner");return t;}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public void removeComponentsFromTag(CompoundTag t){super.removeComponentsFromTag(t);t.remove("MonitorId");t.remove("MonitorOwner");StationLinks.strip(t);}
}
