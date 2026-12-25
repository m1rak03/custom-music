package ru.custommusic;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import ru.custommusic.compat.MovingAudio;

/** All target resolution and actions run on the server. No untrusted packet supplies device coordinates. */
final class PocketRemoteControl {
    static final int RANGE=32,PAIR_RANGE=8;
    private PocketRemoteControl(){}

    static PocketRemoteLink.Kind kind(BlockEntity entity){
        if(entity instanceof SpeakerEntity speaker)return speaker.equipment().retired()?null:PocketRemoteLink.Kind.SPEAKER;
        if(entity instanceof MusicEntity source&&!source.writer())return source.radio()?PocketRemoteLink.Kind.RADIO:PocketRemoteLink.Kind.PLAYER;
        if(entity instanceof ComputerEntity computer)return computer.isTower()?null:PocketRemoteLink.Kind.COMPUTER;
        return null;
    }

    private static UUID identity(BlockEntity entity){
        if(entity instanceof SpeakerEntity speaker)return speaker.placedOutputId();
        if(entity instanceof MusicEntity source)return source.remotePlacementId();
        if(entity instanceof ComputerEntity computer)return computer.deviceId();
        return null;
    }

    private static BlockEntity permitted(ServerPlayer player,BlockPos pos,int range){
        if(player==null||player.isSpectator()||!player.isAlive()||player.hasDisconnected())return null;
        ServerLevel level=player.serverLevel();
        // Check range and loading before reading any block entity; never request a chunk.
        if(!level.isInWorldBounds(pos)||!level.getWorldBorder().isWithinBounds(pos)
            ||!level.hasChunkAt(pos)||!level.mayInteract(player,pos)
            ||MovingAudio.worldPosition(level,player.position()).distanceToSqr(MovingAudio.worldPosition(level,pos))>range*(double)range)return null;
        BlockEntity entity=level.getBlockEntity(pos);
        if(entity==null||entity.isRemoved()||entity.getLevel()!=level||kind(entity)==null)return null;
        // Same capability gates as the direct computer menu; speakers and sources follow their
        // existing collaborative world-device policy, plus the vanilla protection check above.
        if(entity instanceof ComputerEntity computer&&(!computer.canView(player)||!computer.allowed(player)))return null;
        return entity;
    }

    static PocketRemoteLink bind(ServerPlayer player,BlockPos pos){
        var entity=permitted(player,pos,PAIR_RANGE);
        if(entity==null)return null;
        return new PocketRemoteLink(player.getUUID(),player.level().dimension().location(),pos,identity(entity),kind(entity));
    }

    static BlockEntity target(ServerPlayer player,PocketRemoteLink link){
        if(player==null||link==null||!player.getUUID().equals(link.holder())
            ||!player.level().dimension().location().equals(link.dimension()))return null;
        var entity=permitted(player,link.pos(),RANGE);
        return entity!=null&&link.kind()==kind(entity)&&link.device().equals(identity(entity))?entity:null;
    }

    static boolean active(BlockEntity entity){
        if(entity instanceof SpeakerEntity speaker)return speaker.enabled;
        if(entity instanceof MusicEntity source)return source.playing;
        return entity instanceof ComputerEntity computer&&computer.powered;
    }

    static int volume(BlockEntity entity){
        if(entity instanceof SpeakerEntity speaker)return speaker.volumePercent;
        if(entity instanceof MusicEntity source)return source.volumePercent;
        return -1;
    }

    static boolean action(BlockEntity entity,int action){
        if(entity==null||entity.isRemoved()||kind(entity)==null||!(entity.getLevel() instanceof ServerLevel))return false;
        if(action==PocketRemoteMenu.CONTROL){
            if(entity instanceof SpeakerEntity speaker){speaker.enabled=!speaker.enabled;speaker.sync();return true;}
            if(entity instanceof MusicEntity source&&!source.writer()&&source.playing){source.action(9,0);return true;} // Pause only: never start a decoder.
            if(entity instanceof ComputerEntity computer){computer.command(0);return true;}
            return false;
        }
        if(action!=PocketRemoteMenu.VOLUME_DOWN&&action!=PocketRemoteMenu.VOLUME_UP)return false;
        int delta=action==PocketRemoteMenu.VOLUME_DOWN?-10:10;
        if(entity instanceof SpeakerEntity speaker){speaker.volumePercent=Math.clamp(speaker.volumePercent+delta,0,100);speaker.sync();return true;}
        if(entity instanceof MusicEntity source&&!source.writer()){source.action(5,source.volumePercent+delta);return true;}
        return false; // PC power control never delegates to a selected audio source.
    }
}
