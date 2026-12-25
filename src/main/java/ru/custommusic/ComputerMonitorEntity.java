package ru.custommusic;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class ComputerMonitorEntity extends BlockEntity implements ConsoleDisplayPort {
    private UUID id=UUID.randomUUID(),owner;
    private StationBinding peer;
    private final ru.custommusic.console.ConsoleDisplayLease consoleLease=new ru.custommusic.console.ConsoleDisplayLease();
    public ComputerMonitorEntity(BlockPos pos,BlockState state){super(CustomMusic.COMPUTER_MONITOR_ENTITY.get(),pos,state);}
    public UUID id(){return id;}
    public StationBinding peer(){return peer;}
    boolean canConfigure(ServerPlayer p){return owner==null||owner.equals(p.getUUID())||p.hasPermissions(2);}
    void placed(UUID uuid){id=UUID.randomUUID();owner=uuid;consoleLease.clear();setPeer(null);}
    void setPeer(StationBinding value){peer=value;setChanged();if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
    void updatePower(){
        if(level==null||level.isClientSide)return;
        var c=station();boolean on=c!=null&&c.powered||consoleFrame()!=null;
        if(getBlockState().getValue(ComputerMonitorBlock.ON)!=on)level.setBlock(worldPosition,getBlockState().setValue(ComputerMonitorBlock.ON,on),3);
    }
    public boolean bind(ServerPlayer p){return StationLinks.bindAdjacent(p,this,true);}
    public ComputerEntity station(){return StationLinks.tower(this);}
    @Override public BlockEntity consoleBlock(){return this;}
    @Override public UUID consoleDisplayId(){return id;}
    private boolean freeForConsole(){
        var c=station();return peer==null||c!=null&&!c.powered; // stale station links fail closed
    }
    @Override public boolean consoleReady(ServerPlayer p){return p!=null&&p.serverLevel()==level&&p.isAlive()&&!p.isSpectator()&&canConfigure(p)&&freeForConsole();}
    @Override public boolean consoleView(net.minecraft.world.entity.player.Player p){var c=station();return p!=null&&(c==null||c.canView(p));}
    private GameConsoleEntity linkedConsole(){
        var pos=BlockPos.of(consoleLease.position());
        if(consoleLease.id()==null||level==null||!level.hasChunkAt(pos)||!(level.getBlockEntity(pos) instanceof GameConsoleEntity c)||c.isRemoved()||!consoleLease.matches(c.id(),pos.asLong()))return null;
        return c;
    }
    private void updateConsolePort(){if(level!=null&&!level.isClientSide)level.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),3);}
    @Override public boolean claimedBy(GameConsoleEntity c){return c!=null&&linkedConsole()==c;}
    @Override public boolean canClaimConsole(GameConsoleEntity c){
        if(level==null||level.isClientSide||c==null||c.getLevel()!=level||!freeForConsole())return false;
        var previous=linkedConsole();return previous==null||previous==c;
    }
    @Override public boolean claimConsole(GameConsoleEntity c){
        if(!canClaimConsole(c)||!consoleLease.claim(c.id(),c.getBlockPos().asLong(),linkedConsole()!=null))return false;
        updateConsolePort();return true;
    }
    @Override public void releaseConsole(GameConsoleEntity c){
        if(c!=null&&consoleLease.release(c.id(),c.getBlockPos().asLong()))updateConsolePort();
    }
    @Override public ru.custommusic.console.ConsoleFrame consoleFrame(){
        if(!freeForConsole())return null;var c=linkedConsole();return c==null?null:c.displayFrame(this);
    }
    @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.saveAdditional(t,lookup);t.putUUID("MonitorId",id);if(owner!=null)t.putUUID("MonitorOwner",owner);StationLinks.save(t,peer);
    }
    @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){
        super.loadAdditional(t,lookup);id=t.hasUUID("MonitorId")?t.getUUID("MonitorId"):UUID.randomUUID();owner=t.hasUUID("MonitorOwner")?t.getUUID("MonitorOwner"):null;peer=StationLinks.read(t);if(level==null||level.isClientSide){consoleLease.clear();if(t.hasUUID("ConsoleLease")&&t.contains("ConsolePos",Tag.TAG_LONG))consoleLease.claim(t.getUUID("ConsoleLease"),t.getLong("ConsolePos"),false);}
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider lookup){var t=saveWithoutMetadata(lookup);t.remove("MonitorOwner");if(consoleLease.id()!=null){t.putUUID("ConsoleLease",consoleLease.id());t.putLong("ConsolePos",consoleLease.position());}return t;}
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket(){return ClientboundBlockEntityDataPacket.create(this);}
    @Override public void removeComponentsFromTag(CompoundTag t){super.removeComponentsFromTag(t);t.remove("MonitorId");t.remove("MonitorOwner");StationLinks.strip(t);}
}
