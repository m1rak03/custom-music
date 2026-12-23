package ru.custommusic.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import ru.custommusic.CustomMusic;

/**
 * Detect a disagreement between Minecraft MouseHandler and the *native* GLFW cursor.
 * CEF may keep a surface alive after its GUI has closed, so the guard remains enabled
 * for the current world after the user has used CustomMusic. It never grabs every tick.
 */
@EventBusSubscriber(modid = CustomMusic.ID, value = Dist.CLIENT)
public final class MouseCaptureGuard {
    private static final Logger LOG = LogUtils.getLogger();
    private static final CursorCapturePolicy POLICY = new CursorCapturePolicy();
    private static boolean enabled;
    private static int ticks;

    private MouseCaptureGuard() {}

    /** Enable monitoring after a CustomMusic browser/computer has been used. */
    public static void arm() {
        enabled = true;
        POLICY.pause();
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        if (!enabled || ++ticks % 2 != 0) return; // Inspect twice per ~4 game ticks; never force a grab here.
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }
        long window = mc.getWindow().getWindow();
        boolean focused = GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_FOCUSED) == GLFW.GLFW_TRUE
            && GLFW.glfwGetWindowAttrib(window, GLFW.GLFW_ICONIFIED) == GLFW.GLFW_FALSE;
        boolean inGame = mc.isWindowActive() && mc.screen == null && mc.getOverlay() == null;
        // MouseHandler can say 'grabbed' even when native GLFW_CURSOR mode has
        // accidentally been restored to NORMAL by a native focus transition.
        boolean minecraftGrabbed = mc.mouseHandler.isMouseGrabbed();
        int glfwMode = GLFW.glfwGetInputMode(window, GLFW.GLFW_CURSOR);
        var action = POLICY.sample(System.nanoTime(), inGame, focused,
            minecraftGrabbed, glfwMode == GLFW.GLFW_CURSOR_DISABLED);
        if (action == CursorCapturePolicy.Recovery.NONE) return;
        LOG.warn("CustomMusic cursor desync: MouseHandler={}, GLFW_CURSOR={}, screen={}, focused={}. "
                + "Recovery={} (attempt {}/3)",
            minecraftGrabbed, glfwMode, mc.screen, focused, action, POLICY.recoveries());
        if (action == CursorCapturePolicy.Recovery.RESYNC) {
            // Restore native capture without two cursor warps.
            GLFW.glfwSetInputMode(window, GLFW.GLFW_CURSOR, GLFW.GLFW_CURSOR_DISABLED);
            mc.mouseHandler.setIgnoreFirstMove();
            return;
        }
        mc.mouseHandler.grabMouse();
        mc.mouseHandler.setIgnoreFirstMove();
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }

    private static void clear() {
        enabled = false;
        ticks = 0;
        POLICY.pause();
    }
}
