package com.gathin.tvhome;

/** Accept only consecutive observations made after the latest wake / resume. */
final class VpnStatus {
    enum Sample { UNKNOWN, DOWN, UP }
    static final long SETTLE_MS = 550;
    private Sample candidate = Sample.UNKNOWN;
    private long since;
    private Sample stable = Sample.UNKNOWN;

    void reset() {
        candidate = stable = Sample.UNKNOWN;
    }

    Sample observe(Sample sample, long now) {
        if (sample == Sample.UNKNOWN) {
            reset();
        } else if (candidate != sample) {
            candidate = sample;
            since = now;
            stable = Sample.UNKNOWN;
        } else if (now - since >= SETTLE_MS) {
            stable = candidate;
        }
        return stable;
    }

    static Sample tunnel(boolean connected, boolean hasInterface) {
        return connected && hasInterface ? Sample.UP : Sample.UNKNOWN;
    }

    // A fresh Amnezia action describes the inverse of the current protocol state.
    // A missing event (e.g. after boot) must never manufacture either result.
    static Sample reconcile(Sample android, Sample amnezia, long age) {
        if (age >= 0 && age < 4000 && amnezia != android) return Sample.UNKNOWN;
        return android;
    }

    static long nextDelay(long elapsed, boolean pending, boolean unsettled) {
        if (pending || elapsed < 1500) return SETTLE_MS + 25;
        if (unsettled || elapsed < 5000) return 1200;
        if (elapsed < 14000) return 3500;
        return 30000;
    }
}
