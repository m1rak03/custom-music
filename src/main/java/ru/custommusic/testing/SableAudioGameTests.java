package ru.custommusic.testing;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import ru.custommusic.CustomMusic;
import ru.custommusic.compat.MovingAudio;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Tests real plot projection without loading any plot chunks or stepping a physics body. */
@GameTestHolder(CustomMusic.ID)
@PrefixGameTestTemplate(false)
public class SableAudioGameTests {
    @GameTest(template = "test_empty")
    public static void movingPlotChangesWorldAudioPosition(GameTestHelper helper) {
        Vec3 target = helper.absolutePos(new BlockPos(1, 1, 1)).getCenter();
        if (!ModList.get().isLoaded("sable")) {
            helper.assertTrue(MovingAudio.worldPosition(helper.getLevel(), target).equals(target),
                "Without Sable the optional adapter must preserve world positions");
            helper.succeed();
            return;
        }

        Object container = null, subLevel = null, reason = null;
        MethodHandle remove = null;
        try {
            ClassLoader loader = SableAudioGameTests.class.getClassLoader();
            Class<?> containers = Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer", false, loader);
            Class<?> levels = Class.forName("dev.ryanhcode.sable.sublevel.SubLevel", false, loader);
            Class<?> plots = Class.forName("dev.ryanhcode.sable.sublevel.plot.LevelPlot", false, loader);
            Class<?> poses = Class.forName("dev.ryanhcode.sable.companion.math.Pose3d", false, loader);
            Class<?> reasons = Class.forName("dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason", false, loader);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            container = lookup.findStatic(containers, "getContainer", MethodType.methodType(containers, Level.class)).invoke(helper.getLevel());
            helper.assertTrue(container != null, "Sable container is initialized on the test server");
            Object initialPose = lookup.findConstructor(poses, MethodType.methodType(void.class)).invoke();
            remove = lookup.findVirtual(containers, "removeSubLevel", MethodType.methodType(void.class, levels, reasons));
            reason = lookup.findStaticGetter(reasons, "REMOVED", reasons).invoke();
            subLevel = lookup.findVirtual(containers, "allocateNewSubLevel", MethodType.methodType(levels, poses)).invoke(container, initialPose);
            Object plot = lookup.findVirtual(levels, "getPlot", MethodType.methodType(plots)).invoke(subLevel);
            BlockPos center = (BlockPos)lookup.findVirtual(plots, "getCenterBlock", MethodType.methodType(BlockPos.class)).invoke(plot);
            Vec3 local = new Vec3(center.getX() + .5, 80.5, center.getZ() + .5);
            helper.assertTrue(Math.abs(local.x - target.x) > 1000, "The test point must lie in the remote plot grid");

            Object logical = lookup.findVirtual(levels, "logicalPose", MethodType.methodType(poses)).invoke(subLevel);
            Vector3d position = (Vector3d)lookup.findVirtual(poses, "position", MethodType.methodType(Vector3d.class)).invoke(logical);
            Vector3d pivot = (Vector3d)lookup.findVirtual(poses, "rotationPoint", MethodType.methodType(Vector3d.class)).invoke(logical);
            Vector3d scale = (Vector3d)lookup.findVirtual(poses, "scale", MethodType.methodType(Vector3d.class)).invoke(logical);
            Quaterniond orientation = (Quaterniond)lookup.findVirtual(poses, "orientation", MethodType.methodType(Quaterniond.class)).invoke(logical);
            pivot.set(local.x, local.y, local.z); position.set(target.x, target.y, target.z);
            scale.set(1, 1, 1); orientation.identity();

            Vec3 first = MovingAudio.worldPosition(helper.getLevel(), local);
            helper.assertTrue(first.distanceToSqr(target) < 1e-10, "Audio point must project from plot coordinates to the world");
            position.add(10, 0, 0);
            Vec3 moved = MovingAudio.worldPosition(helper.getLevel(), local);
            helper.assertTrue(moved.distanceToSqr(target.add(10, 0, 0)) < 1e-10,
                "Moving the sub-level ten blocks must move its audio source ten blocks");
        } catch (Throwable ex) {
            if (ex instanceof VirtualMachineError fatal) throw fatal;
            if (ex instanceof ThreadDeath fatal) throw fatal;
            throw new RuntimeException("Sable audio projection integration test failed", ex);
        } finally {
            if (container != null && subLevel != null && remove != null && reason != null) {
                try { remove.invoke(container, subLevel, reason); }
                catch (Throwable ex) { throw new RuntimeException("Unable to remove the test-only empty Sable plot", ex); }
            }
        }
        helper.succeed();
    }
}
