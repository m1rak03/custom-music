package ru.custommusic;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Opt-in, per-sender policy for hosted wall capture. Inputs describe local encode
 * work, age and demand against an allocated transport budget, not remote FPS,
 * measured throughput or delivery acknowledgements.
 *
 * Profiles stay inside the configured manual ceiling, including JPEG quality.
 * No setting is persisted or shared with another sender by this class.
 */
public final class AdaptiveQualityPolicy {
    public static final long SECOND = 1_000_000_000L;
    public static final long MIN_WINDOW_NANOS = SECOND, MAX_WINDOW_NANOS = 5 * SECOND;
    public static final long DOWN_COOLDOWN_NANOS = 2 * SECOND, UP_COOLDOWN_NANOS = 8 * SECOND;
    public static final int BAD_WINDOWS = 2, GOOD_WINDOWS = 5;
    private static final long MAX_BUDGET_BYTES_PER_SECOND = 32L * 1024 * 1024;
    private static final long MAX_SAMPLE_GAP_NANOS = SECOND / 4;
    private static final long MAX_FRAME_BYTES = 512L * 1024;

    /** Same bounds as MediaTransportConfig and the desktop JPEG codec. */
    public record Profile(int width, int height, int fps, int quality) {
        public Profile {
            if (width < 320 || width > 1920 || height < 180 || height > 1080
                    || fps < 5 || fps > 60 || quality < 40 || quality > 95)
                throw new IllegalArgumentException("Unsupported transport profile");
        }

        public long intervalNanos() {
            return SECOND / fps;
        }
    }

    /**
     * One non-overlapping local monotonic window. Capture and encode counts can
     * straddle window boundaries. Drops include replacement/skipped pending work,
     * encode failure or a rejected transport submission; a null, unchanged frame
     * is not a drop. encodedBytes is successful JPEG demand even if send fails;
     * encodeNanos includes failed attempts, and age is capture-to-encode completion.
     * budgetBytesPerSecond is the local share of the configured transport budget.
     */
    public record Sample(long atNanos, long windowNanos, int captured, int encoded,
                         int dropped, long encodedBytes, long encodeNanos,
                         long maxFrameAgeNanos, long budgetBytesPerSecond) {}

    private Profile ceiling;
    private boolean automatic;
    private List<Profile> ladder = List.of();
    private int level, bad, good;
    private boolean hasSample, hasTransition;
    private long lastSample, lastTransition;

    /**
     * Poll with a null sample when only applying settings. A changed ceiling or
     * mode starts at that exact ceiling and discards old-window evidence.
     * Initial valid input may count as the first window. Idle, ambiguous, invalid,
     * repeated or overlapping measurements cannot establish a recovery streak.
     */
    public synchronized Profile update(Profile ceiling, boolean auto, Sample sample) {
        Objects.requireNonNull(ceiling, "ceiling");
        if (!ceiling.equals(this.ceiling) || auto != automatic) {
            boolean initial = this.ceiling == null;
            configure(ceiling, auto);
            if (!initial) sample = null;
        }
        if (!automatic || sample == null || ladder.size() == 1) return effective();
        if (!valid(sample)) {
            clearEvidence();
            return effective();
        }
        long at = sample.atNanos();
        if (hasSample) {
            // Subtraction also handles the signed wrap of a monotonic nanoTime.
            long elapsed = at - lastSample;
            if (elapsed < sample.windowNanos()) {
                clearEvidence();
                return effective();
            }
            // A missed/idle measurement period cannot be part of the streak.
            if (elapsed > sample.windowNanos() + MAX_SAMPLE_GAP_NANOS) clearEvidence();
        }
        hasSample = true;
        lastSample = at;

        long interval = effective().intervalNanos();
        double seconds = sample.windowNanos() / (double) SECOND;
        double demand = (sample.encodedBytes() / seconds) / sample.budgetBytesPerSecond();
        double encodeTime = sample.encoded() == 0 ? 0
                : sample.encodeNanos() / (double) sample.encoded() / interval;
        long opportunities = (long) sample.captured() + sample.dropped();
        boolean pressure = sample.dropped() > 0 && sample.dropped() * 5L >= opportunities
                || sample.encoded() > 0 && (demand >= .85 || encodeTime >= .80
                        || sample.maxFrameAgeNanos() >= 2 * interval);
        // Sparse periodic refreshes on a static page are not evidence of spare
        // capacity for a higher profile. Require real sustained work and headroom.
        boolean headroom = sample.captured() / seconds >= 4 && sample.encoded() / seconds >= 4
                && sample.dropped() == 0 && demand <= .60 && encodeTime <= .50
                && sample.maxFrameAgeNanos() < interval;
        if (pressure) {
            bad = Math.min(BAD_WINDOWS, bad + 1);
            good = 0;
            if (bad == BAD_WINDOWS && level + 1 < ladder.size() && cooled(at, DOWN_COOLDOWN_NANOS))
                transition(level + 1, at);
        } else if (headroom) {
            good = Math.min(GOOD_WINDOWS, good + 1);
            bad = 0;
            if (good == GOOD_WINDOWS && level > 0 && cooled(at, UP_COOLDOWN_NANOS))
                transition(level - 1, at);
        } else {
            clearEvidence();
        }
        return effective();
    }

    /** Null until first configuration, or after reset. */
    public synchronized Profile effective() {
        return ceiling == null ? null : ladder.get(level);
    }

    /** Forget all evidence and the runtime profile when the source/session changes. */
    public synchronized void reset() {
        ceiling = null;
        automatic = false;
        ladder = List.of();
        level = 0;
        hasSample = hasTransition = false;
        lastSample = lastTransition = 0;
        clearEvidence();
    }

    private void configure(Profile selected, boolean auto) {
        reset();
        ceiling = selected;
        automatic = auto;
        var profiles = new ArrayList<Profile>(6);
        profiles.add(selected);
        if (auto) {
            // Existing manual presets, ordered so no downshift raises any
            // component (720p60 vs 1080p30 are not necessarily comparable).
            append(profiles, selected, new Profile(1920, 1080, 30, 85));
            append(profiles, profiles.getLast(), new Profile(1280, 720, 30, 82));
            append(profiles, profiles.getLast(), new Profile(854, 480, 20, 78));
            // Below the smallest manual preset, these conservative runtime-only
            // fallbacks still obey the existing codec/configuration bounds.
            append(profiles, profiles.getLast(), new Profile(640, 360, 15, 65));
            append(profiles, profiles.getLast(), new Profile(320, 180, 8, 50));
        }
        ladder = List.copyOf(profiles);
    }

    private static void append(List<Profile> profiles, Profile upper, Profile target) {
        var lower = new Profile(Math.min(upper.width(), target.width()), Math.min(upper.height(), target.height()),
                Math.min(upper.fps(), target.fps()), Math.min(upper.quality(), target.quality()));
        if (!lower.equals(upper)) profiles.add(lower);
    }

    private static boolean valid(Sample s) {
        return s.windowNanos() >= MIN_WINDOW_NANOS && s.windowNanos() <= MAX_WINDOW_NANOS
                && s.captured() >= 0 && s.encoded() >= 0 && s.dropped() >= 0
                && s.encodedBytes() >= 0 && s.encodedBytes() <= (long) s.encoded() * MAX_FRAME_BYTES
                && (s.encoded() == 0) == (s.encodedBytes() == 0)
                && s.encodeNanos() >= 0 && s.maxFrameAgeNanos() >= 0
                && s.budgetBytesPerSecond() > 0 && s.budgetBytesPerSecond() <= MAX_BUDGET_BYTES_PER_SECOND;
    }

    private boolean cooled(long at, long duration) {
        return !hasTransition || at - lastTransition >= duration;
    }

    private void transition(int target, long at) {
        level = target;
        hasTransition = true;
        lastTransition = at;
        clearEvidence();
    }

    private void clearEvidence() {
        bad = good = 0;
    }
}
