package ru.custommusic;

import java.net.URI;
import java.util.Locale;

/**
 * Bounded, per-radio preset metadata and selection math. Slots are interpreted
 * only as the four existing physical buttons. This class never resolves hosts,
 * retrieves media or authorizes a connection; the playback client's existing
 * public-address checks must still run before each connection/redirect.
 */
public final class RadioPresets {
    public static final int COUNT = 4;
    public static final int MIN_FREQUENCY = 875, MAX_FREQUENCY = 1080;
    public static final int MAX_URL = 256, MAX_NAME = 128;

    /** Existing virtual radio metadata; an empty legacy station name is valid. */
    public record Station(String url, String name, int frequency) {
        public Station {
            if (!valid(url, name, frequency)) throw new IllegalArgumentException("Invalid radio preset");
        }
    }

    private RadioPresets() {}

    /** Invalid saved/current input cannot create a slot or damage other presets. */
    public static Station validated(String url, String name, int frequency) {
        try {
            return new Station(url, name, frequency);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    /** Bit i corresponds to the occupied physical button i. Invalid array: no occupied slots. */
    public static int mask(Station[] slots) {
        if (!bounded(slots)) return 0;
        int mask = 0;
        for (int i = 0; i < COUNT; i++) if (slots[i] != null) mask |= 1 << i;
        return mask;
    }

    /** Nearest occupied slot on the virtual dial; equal distances select the lower slot index. */
    public static int nearest(Station[] slots, int frequency) {
        if (!bounded(slots)) return -1;
        int target = Math.clamp(frequency, MIN_FREQUENCY, MAX_FREQUENCY);
        int selected = -1, distance = Integer.MAX_VALUE;
        for (int i = 0; i < COUNT; i++) {
            if (slots[i] == null) continue;
            int candidate = Math.abs(slots[i].frequency() - target);
            if (candidate < distance) {
                selected = i;
                distance = candidate;
            }
        }
        return selected;
    }

    /**
     * From an occupied selected button, wrap through occupied slots in physical
     * button order, skipping blanks. From an unselected station, take the
     * nearest strictly next/previous virtual frequency, wrapping to the lowest/
     * highest frequency if necessary; stable lower-slot ties. If only the
     * selected slot is occupied, return that slot (caller need not retune).
     */
    public static int next(Station[] slots, int selected, int currentFrequency, int direction) {
        if (!bounded(slots) || direction != -1 && direction != 1) return -1;
        if (selected >= 0 && selected < COUNT && slots[selected] != null) {
            for (int step = 1; step <= COUNT; step++) {
                int i = Math.floorMod(selected + step * direction, COUNT);
                if (slots[i] != null) return i;
            }
            return -1;
        }
        int current = Math.clamp(currentFrequency, MIN_FREQUENCY, MAX_FREQUENCY);
        int best = -1, bestDistance = Integer.MAX_VALUE, wrap = -1;
        for (int i = 0; i < COUNT; i++) {
            var station = slots[i];
            if (station == null) continue;
            int f = station.frequency();
            int delta = (f - current) * direction;
            if (delta > 0 && delta < bestDistance) {
                best = i;
                bestDistance = delta;
            }
            if (wrap == -1 || (f - slots[wrap].frequency()) * direction < 0) wrap = i;
        }
        return best >= 0 ? best : wrap;
    }

    private static boolean bounded(Station[] slots) {
        return slots != null && slots.length == COUNT;
    }

    private static boolean valid(String url, String name, int frequency) {
        if (frequency < MIN_FREQUENCY || frequency > MAX_FREQUENCY
                || name == null || name.length() > MAX_NAME || name.chars().anyMatch(Character::isISOControl)
                || url == null || url.isBlank() || url.length() > MAX_URL || !url.equals(url.strip())
                || url.chars().anyMatch(Character::isISOControl)) return false;
        try {
            URI uri = URI.create(url);
            String host = uri.getHost();
            // Presets are durable/shared metadata; refuse even empty query or
            // fragment markers to avoid retaining common signed/token URLs in
            // the new bank. This does not inspect path secrets or prove publicness.
            return host != null && uri.getUserInfo() == null
                    && uri.getRawQuery() == null && uri.getRawFragment() == null
                    && ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    && (uri.getPort() == -1 || uri.getPort() > 0 && uri.getPort() <= 65535)
                    && plausibleHost(host);
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    /**
     * Reject obviously local host spellings and non-public numeric IP literals
     * without calling InetAddress or DNS. Named hosts still require actual
     * public-address validation at connection time; this is only metadata hygiene.
     */
    private static boolean plausibleHost(String host) {
        String lower = host.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".")) lower = lower.substring(0, lower.length() - 1);
        if (lower.isEmpty() || lower.equals("localhost") || lower.endsWith(".localhost")
                || lower.equals("local") || lower.endsWith(".local")) return false;
        if (lower.startsWith("[") && lower.endsWith("]")) {
            // URI already validates IPv6 syntax. Match the client's requirement
            // of 2000::/3 global-unicast and reject scoped/interface literals.
            int colon = lower.indexOf(':');
            return colon == 5 && (lower.charAt(1) == '2' || lower.charAt(1) == '3')
                    && lower.indexOf('%') < 0;
        }
        if (!lower.chars().allMatch(c -> c == '.' || c >= '0' && c <= '9')) return true;
        String[] parts = lower.split("\\.", -1);
        if (parts.length != 4) return false; // ambiguous numeric hostname notation
        int[] octets = new int[4];
        for (int i = 0; i < 4; i++) {
            String part = parts[i];
            if (part.isEmpty() || part.length() > 3 || part.length() > 1 && part.charAt(0) == '0') return false;
            octets[i] = Integer.parseInt(part);
            if (octets[i] > 255) return false;
        }
        int a = octets[0], b = octets[1];
        return a > 0 && a != 10 && a != 127 && a < 224
                && !(a == 100 && b >= 64 && b <= 127)
                && !(a == 169 && b == 254)
                && !(a == 172 && b >= 16 && b <= 31)
                && !(a == 192 && (b == 0 || b == 168))
                && !(a == 198 && (b == 18 || b == 19));
    }
}
