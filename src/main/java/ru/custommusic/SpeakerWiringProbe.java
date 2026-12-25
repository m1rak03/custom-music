package ru.custommusic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import ru.custommusic.compat.MovingAudio;

/** Read only the currently open local speaker and already-loaded block geometry. No custom
 * packet is sent, no source block/entity is resolved, no settings or playback are touched.
 * Route is the speaker's reported logical state, NOT evidence of signal on a selected wire. */
public final class SpeakerWiringProbe {
    public enum Route { CONNECTED, OFF, NO_SOURCE, SELECT_SOURCE, PERMISSION, TOO_LARGE, PENDING, UNLINKED }
    public record Observation(WireContinuity.Result trace,AudioChannelRole channel,boolean enabled,Route route){}
    private SpeakerWiringProbe(){}
    public static boolean current(Player player,SpeakerMenu menu,SpeakerEntity expected){
        if(player==null||menu==null||expected==null||player.containerMenu!=menu||menu.speaker!=expected
            ||!player.isAlive()||player.isSpectator()||expected.isRemoved()||expected.getLevel()!=player.level())return false;
        var level=player.level();var pos=expected.getBlockPos();var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
        return chunk!=null&&chunk.getBlockEntity(pos,LevelChunk.EntityCreationType.CHECK)==expected&&level.mayInteract(player,pos)
            &&expected.equipment().emits()&&menu.stillValid(player);
    }
    public static Observation read(Player player,SpeakerMenu menu,SpeakerEntity expected,WireContinuity.Face face){
        if(face==null||!current(player,menu,expected))return null;
        var level=player.level();var origin=expected.getBlockPos();var observer=MovingAudio.worldPosition(level,player.position());
        var line=WireContinuity.trace(face,p->{
            BlockPos pos=origin.offset(p.x(),p.y(),p.z());
            if(level.isOutsideBuildHeight(pos)||!level.mayInteract(player,pos))return WireContinuity.Port.UNSEEN;
            var chunk=level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4);
            if(chunk==null||observer.distanceToSqr(MovingAudio.worldPosition(level,pos))>64)return WireContinuity.Port.UNSEEN;
            var state=chunk.getBlockState(pos);var block=state.getBlock();boolean media=block instanceof MediaCableBlock;
            if(!media&&!(block instanceof AudioCableBlock))return WireContinuity.Port.EMPTY;
            int mask=0;var props=media?MediaCableBlock.CONNECTIONS:AudioCableBlock.CONNECTIONS;
            for(var f:WireContinuity.Face.values())if(state.getValue(props.get(Direction.valueOf(f.name()))))mask|=1<<f.ordinal();
            return new WireContinuity.Port(media?WireContinuity.Family.MEDIA:WireContinuity.Family.AUDIO,mask);
        });
        String status=switch(line.family()){case AUDIO->expected.networkState;case MEDIA->expected.mediaState;default->null;};
        Route route=!expected.enabled?Route.OFF:switch(status==null?"":status){
            case "connected"->Route.CONNECTED;case "no_source"->Route.NO_SOURCE;case "select_source"->Route.SELECT_SOURCE;
            case "permission"->Route.PERMISSION;case "too_large"->Route.TOO_LARGE;case "unlinked"->Route.UNLINKED;default->Route.PENDING;};
        return new Observation(line,expected.mediaRole,expected.enabled,route);
    }
}
