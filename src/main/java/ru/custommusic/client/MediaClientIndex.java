package ru.custommusic.client;
import ru.custommusic.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
/** Loaded-device index replaces repeated 33x33-chunk scans for every video/audio session. */
@EventBusSubscriber(modid=CustomMusic.ID,value=Dist.CLIENT)
public final class MediaClientIndex {
 private static ClientLevel world;
 private static final Map<BlockPos,SpeakerEntity> SPEAKERS=new HashMap<>();
 private static final Map<BlockPos,MusicEntity> MUSIC=new HashMap<>();
 private static final Map<BlockPos,WirelessEntity> WIRELESS=new HashMap<>();
 private static final Map<BlockPos,DisplayEntity> DISPLAYS=new HashMap<>();
 public static void loaded(BlockEntity e){if(!(e.getLevel() instanceof ClientLevel level))return;if(world!=level){clear();world=level;}if(e instanceof SpeakerEntity s)SPEAKERS.put(e.getBlockPos(),s);else if(e instanceof MusicEntity m)MUSIC.put(e.getBlockPos(),m);else if(e instanceof WirelessEntity w)WIRELESS.put(e.getBlockPos(),w);else if(e instanceof DisplayEntity d)DISPLAYS.put(e.getBlockPos(),d);}
 public static void removed(BlockEntity e){if(e instanceof SpeakerEntity)SPEAKERS.remove(e.getBlockPos(),e);else if(e instanceof MusicEntity)MUSIC.remove(e.getBlockPos(),e);else if(e instanceof WirelessEntity)WIRELESS.remove(e.getBlockPos(),e);else if(e instanceof DisplayEntity)DISPLAYS.remove(e.getBlockPos(),e);}
 public static Collection<DisplayEntity> displays(){return DISPLAYS.values();}
 public static Collection<SpeakerEntity> speakers(){return SPEAKERS.values();}public static Collection<MusicEntity> music(){return MUSIC.values();}public static Collection<WirelessEntity> wireless(){return WIRELESS.values();}
 private static void clear(){SPEAKERS.clear();MUSIC.clear();WIRELESS.clear();DISPLAYS.clear();world=null;}
 @SubscribeEvent public static void unload(net.neoforged.neoforge.event.level.ChunkEvent.Unload e){if(e.getLevel()!=world)return;var c=e.getChunk().getPos();SPEAKERS.keySet().removeIf(p->p.getX()>>4==c.x&&p.getZ()>>4==c.z);MUSIC.keySet().removeIf(p->p.getX()>>4==c.x&&p.getZ()>>4==c.z);WIRELESS.keySet().removeIf(p->p.getX()>>4==c.x&&p.getZ()>>4==c.z);DISPLAYS.keySet().removeIf(p->p.getX()>>4==c.x&&p.getZ()>>4==c.z);}
 @SubscribeEvent public static void load(net.neoforged.neoforge.event.level.ChunkEvent.Load e){if(e.getLevel() instanceof ClientLevel&&e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk c)for(var be:c.getBlockEntities().values())loaded(be);}
 @SubscribeEvent public static void unloadWorld(net.neoforged.neoforge.event.level.LevelEvent.Unload e){if(e.getLevel()==world)clear();}
 @SubscribeEvent public static void logout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e){clear();}
}
