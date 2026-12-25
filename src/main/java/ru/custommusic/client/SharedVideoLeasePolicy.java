package ru.custommusic.client;

/** Pure policy for client snapshot metadata, not a decoder or a network client. */
final class SharedVideoLeasePolicy {
    static final long TTL_MS = 6_000;

    static boolean fresh(long received, long now) {
        long age = now - received;
        return age >= 0 && age <= TTL_MS;
    }

    /** An admitted command error can carry a perfectly usable source. A denied state has no URL. */
    static boolean usable(String url, boolean activeMode, long received, long now) {
        return url != null && !url.isEmpty() && activeMode && fresh(received, now);
    }

    // Error codes may describe a rejected control command rather than a denied lease.
    static boolean stale(String url, String error, long received, long now) {
        return !fresh(received, now) || (url == null || url.isEmpty()) && error != null && !error.isEmpty();
    }

    static boolean accepts(boolean hasState, long previousRevision, long created,
                           long lastNonce, long nonce, long revision) {
        if (revision < 0 || hasState && revision < previousRevision) return false;
        // A nonce of zero denotes an unsolicited broadcast. A newly created watch first needs its own reply.
        if (nonce == 0) return hasState;
        return nonce >= created && (lastNonce == 0 || nonce >= lastNonce);
    }
}
