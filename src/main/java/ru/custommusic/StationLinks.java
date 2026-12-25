package ru.custommusic;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import ru.custommusic.compat.MovingAudio;

final class StationLinks {
    private StationLinks(){}
    static StationBinding read(CompoundTag t){
        return t.hasUUID("StationPeer")&&t.contains("StationPosition",Tag.TAG_LONG)?new StationBinding(t.getUUID("StationPeer"),t.getLong("StationPosition")):null;
    }
    static void save(CompoundTag t,StationBinding p){if(p!=null){t.putUUID("StationPeer",p.id());t.putLong("StationPosition",p.position());}}
    static void strip(CompoundTag t){t.remove("StationPeer");t.remove("StationPosition");}
    static BlockEntity loaded(Level l,BlockPos p){
        if(l==null||!l.isInWorldBounds(p)||!l.hasChunkAt(p))return null;
        var e=l.getBlockEntity(p);return e!=null&&!e.isRemoved()&&e.getLevel()==l?e:null;
    }
    static boolean adjacent(BlockEntity a,BlockEntity b){
        var x=a.getBlockPos();var y=b.getBlockPos();
        return a.getLevel()==b.getLevel()&&StationBinding.adjacent(x.getX(),x.getY(),x.getZ(),y.getX(),y.getY(),y.getZ());
    }
    static boolean oriented(ComputerEntity c,ComputerMonitorEntity m){
        return c.isTower()&&m.getBlockState().getValue(ComputerMonitorBlock.FACING)==c.getBlockState().getValue(ComputerBlock.FACING);
    }
    static boolean reciprocal(ComputerEntity c,ComputerMonitorEntity m){
        return c!=null&&m!=null&&adjacent(c,m)&&oriented(c,m)
            &&StationBinding.reciprocal(c.id,c.getBlockPos().asLong(),c.stationPeer,m.id(),m.getBlockPos().asLong(),m.peer());
    }
    static ComputerMonitorEntity monitor(ComputerEntity c){
        if(c.stationPeer==null||!(loaded(c.getLevel(),BlockPos.of(c.stationPeer.position())) instanceof ComputerMonitorEntity m)||!reciprocal(c,m))return null;
        return m;
    }
    static ComputerEntity tower(ComputerMonitorEntity m){
        var peer=m.peer();if(peer==null||!(loaded(m.getLevel(),BlockPos.of(peer.position())) instanceof ComputerEntity c)||!reciprocal(c,m))return null;
        return c;
    }
    static boolean reach(ServerPlayer p,BlockEntity e){
        return p!=null&&e!=null&&p.isAlive()&&!p.isSpectator()&&!p.hasDisconnected()&&p.level()==e.getLevel()
            &&loaded(p.level(),e.getBlockPos())==e&&p.level().mayInteract(p,e.getBlockPos())
            &&p.level().getWorldBorder().isWithinBounds(e.getBlockPos())
            &&MovingAudio.worldPosition(p.level(),p.position()).distanceToSqr(MovingAudio.worldPosition(p.level(),e.getBlockPos()))<=64;
    }
    static boolean bindAdjacent(ServerPlayer player,ComputerMonitorEntity m){
        if(!reach(player,m)||!m.canConfigure(player))return false;
        var existing=tower(m);if(existing!=null){existing.checkStationAvailability();ProgressionService.assembledStation(player,existing,m);return true;}
        var list=new ArrayList<ComputerEntity>();
        for(Direction side:Direction.values()){
            if(loaded(m.getLevel(),m.getBlockPos().relative(side)) instanceof ComputerEntity c&&oriented(c,m)&&reach(player,c)
               &&c.allowed(player)&&c.canSettings(player)&&c.canConfigureStation(player)&&monitor(c)==null)list.add(c);
        }
        if(list.size()!=1)return false;
        var c=list.getFirst();
        c.stopStation();
        c.stationPeer=new StationBinding(m.id(),m.getBlockPos().asLong());c.stationEpoch=new Object();
        m.setPeer(new StationBinding(c.id,c.getBlockPos().asLong()));c.checkStationAvailability();c.sync();ProgressionService.assembledStation(player,c,m);return true;
    }
    static void detach(ComputerEntity c){
        var m=monitor(c);if(m!=null)m.setPeer(null);
        c.stationPeer=null;c.stationEpoch=new Object();c.stopStation();c.sync();
    }
    static void detach(ComputerMonitorEntity m){
        var c=tower(m);
        if(c!=null){c.stationPeer=null;c.stationEpoch=new Object();c.stopStation();c.sync();}
        m.setPeer(null);
    }
}
