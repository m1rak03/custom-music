package ru.custommusic.compat;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import ru.custommusic.MusicEntity;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Optional Sable 2 / Aeronautics integration; no Sable classes are linked without the mod. */
public final class MovingAudio {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final AtomicBoolean WARNED = new AtomicBoolean();
    private static boolean initialized;
    private static Api api;

    private record Api(Object companion, MethodHandle project, MethodHandle container, MethodHandle allSubLevels,
                       MethodHandle getPlot, MethodHandle loadedChunks, MethodHandle chunk) {}

    private MovingAudio() {}

    private static synchronized Api api() {
        if (initialized) return api;
        initialized = true;
        try {
            // These public signatures were checked against Sable NeoForge 2.0.5 and Companion 1.6.0.
            ClassLoader loader = MovingAudio.class.getClassLoader();
            Class<?> companion = Class.forName("dev.ryanhcode.sable.companion.SableCompanion", true, loader);
            Class<?> container = Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer", false, loader);
            Class<?> subLevel = Class.forName("dev.ryanhcode.sable.sublevel.SubLevel", false, loader);
            Class<?> plot = Class.forName("dev.ryanhcode.sable.sublevel.plot.LevelPlot", false, loader);
            Class<?> holder = Class.forName("dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder", false, loader);
            // Class.getMethod enumerates overloads and resolves ClientLevel descriptors on a dedicated
            // server. Exact MethodHandle lookups resolve only these common/server-safe signatures.
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            api = new Api(lookup.findStaticGetter(companion, "INSTANCE", companion).invoke(),
                lookup.findVirtual(companion, "projectOutOfSubLevel", MethodType.methodType(Vec3.class, Level.class, Vec3.class)),
                lookup.findStatic(container, "getContainer", MethodType.methodType(container, Level.class)),
                lookup.findVirtual(container, "getAllSubLevels", MethodType.methodType(List.class)),
                lookup.findVirtual(subLevel, "getPlot", MethodType.methodType(plot)),
                lookup.findVirtual(plot, "getLoadedChunks", MethodType.methodType(Collection.class)),
                lookup.findVirtual(holder, "getChunk", MethodType.methodType(LevelChunk.class)));
        } catch (ClassNotFoundException ignored) {
            // Ordinary installation without Sable: use vanilla positions and chunk discovery.
        } catch (Throwable ex) {
            rethrowFatal(ex);
            warn(ex);
        }
        return api;
    }

    /** Resolve a physical block center even if its chunk is in Sable's remote plot grid. */
    public static Vec3 worldPosition(Level level, BlockPos pos) {
        return worldPosition(level, pos.getCenter());
    }

    /** Also usable for player positions while an interaction temporarily projects the player into a plot. */
    public static Vec3 worldPosition(Level level, Vec3 position) {
        if (level == null) return position;
        Api binding = api();
        if (binding == null) return position;
        try {
            Object result = binding.project.invoke(binding.companion, level, position);
            if (result instanceof Vec3 transformed && Double.isFinite(transformed.x)
                && Double.isFinite(transformed.y) && Double.isFinite(transformed.z)) return transformed;
        } catch (Throwable ex) {
            rethrowFatal(ex);
            warn(ex);
        }
        return position;
    }

    /** Inspect only already loaded plot chunks; never load a chunk as a side effect of finding speakers. */
    public static Collection<MusicEntity> loadedMusic(Level level) { return loaded(level,MusicEntity.class); }
    public static Collection<ru.custommusic.SpeakerEntity> loadedSpeakers(Level level) { return loaded(level,ru.custommusic.SpeakerEntity.class); }
    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> Collection<T> loaded(Level level,Class<T> type) {
        if (level == null) return Collections.emptyList();
        Api binding = api();
        if (binding == null) return Collections.emptyList();
        ArrayList<T> result = new ArrayList<>();
        Set<T> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        try {
            Object container = binding.container.invoke(level);
            if (container == null) return result;
            Object levels = binding.allSubLevels.invoke(container);
            if (!(levels instanceof Iterable<?> iterable)) return result;
            for (Object subLevel : iterable) {
                if (subLevel == null) continue;
                Object plot = binding.getPlot.invoke(subLevel);
                if (plot == null) continue;
                Object chunks = binding.loadedChunks.invoke(plot);
                if (!(chunks instanceof Iterable<?> holders)) continue;
                for (Object holder : holders) {
                    if (holder == null) continue;
                    Object loaded = binding.chunk.invoke(holder);
                    if (!(loaded instanceof LevelChunk chunk)) continue;
                    for (var entity : chunk.getBlockEntities().values()) {
                        if (type.isInstance(entity) && !entity.isRemoved()
                            && entity.getLevel() == level && seen.add(type.cast(entity))) result.add(type.cast(entity));
                    }
                }
            }
        } catch (Throwable ex) {
            rethrowFatal(ex);
            warn(ex);
        }
        return result;
    }

    private static void rethrowFatal(Throwable error) {
        if (error instanceof VirtualMachineError fatal) throw fatal;
        if (error instanceof ThreadDeath fatal) throw fatal;
    }

    private static void warn(Throwable error) {
        if (WARNED.compareAndSet(false, true)) LOGGER.warn(
            "CustomMusic could not use the optional Sable audio adapter; falling back to vanilla positions", error);
    }
}
