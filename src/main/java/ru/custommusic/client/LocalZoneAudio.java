package ru.custommusic.client;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import ru.custommusic.*;

/** Main-thread local focus on explicitly selected visible speaker objects.
 * No server commands, hidden handle resolution, background spatial scan, saved coordinates or global mixing. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class LocalZoneAudio {
    private static final ClientSessionScope SESSION=new ClientSessionScope();
    private static final ZoneGainMixer<SpeakerEntity> MIXER=new ZoneGainMixer<>();
    private static ComputerEntity anchor;
    private static Player listener;
    private static UUID selected;
    private static final ZoneProfilePreview PREVIEW=new ZoneProfilePreview();
    private LocalZoneAudio(){}
    private static long now(){return SharedPlayback.now();}
    private static int fade(){return PREVIEW.active()!=null?PREVIEW.active().fade():LocalZoneConfig.value(LocalZoneConfig.FADE_MS);}
    private static float floor(){return (PREVIEW.active()!=null?PREVIEW.active().outside():LocalZoneConfig.value(LocalZoneConfig.OUTSIDE_PERCENT))/100f;}
    private static void reset(){PREVIEW.forget();MIXER.reset();anchor=null;listener=null;selected=null;}
    private static boolean ready(Minecraft mc){return mc.isSameThread()&&SESSION.enter(mc.player==null?null:mc.level,mc.getConnection(),LocalZoneAudio::reset);}
    private static boolean anchorValid(Minecraft mc,ComputerEntity c){
        return c!=null&&mc.player!=null&&mc.level!=null&&c.getLevel()==mc.level&&!c.isRemoved()&&c.powered&&
            mc.level.hasChunkAt(c.getBlockPos())&&mc.level.getBlockEntity(c.getBlockPos())==c&&c.canView(mc.player)&&c.allowed(mc.player);
    }
    private static boolean speakerValid(Minecraft mc,SpeakerEntity s){
        return s!=null&&mc.level!=null&&s.getLevel()==mc.level&&!s.isRemoved()&&s.equipment().emits()&&
            mc.level.hasChunkAt(s.getBlockPos())&&mc.level.getBlockEntity(s.getBlockPos())==s;
    }
    private static boolean current(Minecraft mc){
        if(anchor==null||!mc.isSameThread())return false;
        if(!ready(mc)||anchor==null||listener!=mc.player||!anchorValid(mc,anchor)){reset();return false;}
        return true;
    }
    /** Only called on the fresh group UI action. The menu and captured objects
     * are checked again; own output gains are sampled only when existing voices tick. */
    static boolean select(ComputerEntity computer,UUID group,Collection<SpeakerEntity> available,Collection<SpeakerEntity> members){
        var mc=Minecraft.getInstance();
        if(!ready(mc)||group==null||!anchorValid(mc,computer)||!(mc.player.containerMenu instanceof ComputerMenu menu)||
            menu.computer()!=computer||!menu.stillValid(mc.player)||available==null||members==null||available.size()>ZoneGainMixer.MAX_KEYS||members.size()>ZoneGainMixer.MAX_KEYS)return false;
        var scope=Collections.newSetFromMap(new IdentityHashMap<SpeakerEntity,Boolean>());
        var chosen=Collections.newSetFromMap(new IdentityHashMap<SpeakerEntity,Boolean>());
        for(var s:available)if(speakerValid(mc,s))scope.add(s);
        for(var s:members)if(scope.contains(s))chosen.add(s);
        if(chosen.isEmpty())return false;
        endPreview();
        if(anchor!=computer||listener!=mc.player)reset();
        if(!MIXER.select(scope,chosen,floor(),fade(),now()))return false;
        anchor=computer;listener=mc.player;selected=group;return true;
    }
    static float gain(SpeakerEntity s){
        var mc=Minecraft.getInstance();
        return current(mc)&&MIXER.contains(s)&&speakerValid(mc,s)?MIXER.gain(s,now()):1;
    }
    static boolean hasFocus(){return current(Minecraft.getInstance())&&MIXER.active();}
    static boolean focusedGroup(ComputerEntity c,UUID group){return hasFocus()&&anchor==c&&group!=null&&group.equals(selected);}
    static boolean focusedSpeaker(SpeakerEntity s){
        var mc=Minecraft.getInstance();
        return current(mc)&&MIXER.focused(s)&&speakerValid(mc,s);
    }
    /** Game-thread snapshot: the audio worker must not access world or group state. */
    static AcousticZoneProfile.Offsets offsetsFor(SpeakerEntity s){
        return focusedSpeaker(s)?(PREVIEW.active()!=null?PREVIEW.active().offsets():LocalZoneConfig.offsets()):AcousticZoneProfile.ZERO;
    }
    /** Pure numeric merge for the existing per-output stream's settings supplier. */
    static EqualizedStream.Settings apply(EqualizedStream.Settings base,AcousticZoneProfile.Offsets offsets){
        if(offsets==null||AcousticZoneProfile.ZERO.equals(offsets))return base;
        var adjusted=AcousticZoneProfile.apply(new AcousticZoneProfile.Settings(base.bass(),base.mid(),base.treble(),base.sub(),base.cutoff()),offsets,true);
        return new EqualizedStream.Settings(adjusted.bass(),adjusted.mid(),adjusted.treble(),adjusted.sub(),adjusted.cutoff());
    }
    static boolean preview(ComputerEntity computer,UUID group,ZoneProfiles.Tone tone,java.util.function.BooleanSupplier valid){
        if(!focusedGroup(computer,group))return false;
        return PREVIEW.start(tone,valid,LocalZoneAudio::refreshFloor);
    }
    static void endPreview(){
        PREVIEW.stop(LocalZoneAudio::refreshFloor);
    }
    static void clear(){
        endPreview();
        if(current(Minecraft.getInstance())){MIXER.clear(fade(),now());selected=null;}
    }
    static void clearFor(ComputerEntity c){if(anchor==c)clear();}
    static void refreshFloor(){if(current(Minecraft.getInstance()))MIXER.retarget(floor(),fade(),now());}
    @SubscribeEvent public static void tick(ClientTickEvent.Post event){
        var mc=Minecraft.getInstance();if(!current(mc))return;
        PREVIEW.validate(LocalZoneAudio::refreshFloor);
        // Only recheck already selected, bounded objects; do not enumerate the world.
        MIXER.prune(s->speakerValid(mc,s),now());if(MIXER.empty())reset();
    }
    @SubscribeEvent public static void unload(LevelEvent.Unload event){
        if(event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel)SESSION.unload(event.getLevel(),LocalZoneAudio::reset);
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event){SESSION.logout(LocalZoneAudio::reset);}
}
