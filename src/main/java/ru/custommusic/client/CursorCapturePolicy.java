package ru.custommusic.client;

/**
 * Pure transition policy for recovering cursor capture after Chromium has been used.
 * No Minecraft, GLFW or native code: it can be tested without launching the game.
 *
 * Polling is allowed; issuing grab/release commands on every tick is NOT.
 */
public final class CursorCapturePolicy {
    public enum Recovery { NONE, GRAB, RESYNC }

    private static final int REQUIRED_BAD_SAMPLES = 3;
    private static final int MAX_RECOVERIES_PER_INCIDENT = 3;
    private static final long RETRY_INTERVAL_NS = 1_500_000_000L;
    private static final long HEALTHY_RESET_NS = 1_000_000_000L;

    private int badSamples;
    private int recoveries;
    private long lastRecoveryNs;
    private long healthySinceNs;
    private boolean seenActiveGame;

    /** Invoked when a custom GUI becomes active or the game loses focus. */
    public void pause() {
        badSamples = 0;
        healthySinceNs = 0;
        seenActiveGame = false;
        // New focus or GUI transitions are a new incident, not an unbounded loop.
        recoveries = 0;
        lastRecoveryNs = 0;
    }

    /** Returns an instruction only for a sustained anomaly in a focused game. */
    public Recovery sample(long nowNs, boolean inGame, boolean windowFocused,
                           boolean minecraftGrabbed, boolean glfwDisabled) {
        if (!inGame || !windowFocused) {
            pause();
            return Recovery.NONE;
        }
        if (!seenActiveGame) {
            seenActiveGame = true; // Let Minecraft perform its own capture on the first sample.
            return Recovery.NONE;
        }
        if (minecraftGrabbed && glfwDisabled) {
            badSamples = 0;
            if (healthySinceNs == 0) healthySinceNs = nowNs;
            if (nowNs - healthySinceNs >= HEALTHY_RESET_NS) {
                recoveries = 0;
                lastRecoveryNs = 0;
            }
            return Recovery.NONE;
        }
        healthySinceNs = 0;
        if (++badSamples < REQUIRED_BAD_SAMPLES || recoveries >= MAX_RECOVERIES_PER_INCIDENT)
            return Recovery.NONE;
        if (lastRecoveryNs != 0 && nowNs - lastRecoveryNs < RETRY_INTERVAL_NS)
            return Recovery.NONE;
        ++recoveries;
        lastRecoveryNs = nowNs;
        // When Minecraft's flag says 'grabbed' but GLFW is free, an ordinary grabMouse()
        // may do nothing: release + grab resynchronizes both state machines.
        return minecraftGrabbed ? Recovery.RESYNC : Recovery.GRAB;
    }

    public int recoveries() { return recoveries; }
}
