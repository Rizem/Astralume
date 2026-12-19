package com.gathin.tvhome;

/** In-memory, one-shot request. Never replay a press after a process restart. */
final class VpnRequest {
    static final String PACKAGE = "org.amnezia.vpn";
    static final int TIMEOUT = 25_000;
    private long deadline;
    private boolean clicked;

    private boolean disconnect;
    void start(long now) { start(now, false); }
    void start(long now, boolean off) {
        disconnect = off;
        deadline = now + TIMEOUT;
        clicked = false;
    }

    boolean pending(long now) {
        return now < deadline;
    }

    boolean canClick(long now) {
        return pending(now) && !clicked;
    }

    void sent() { clicked = true; }
    boolean dispatched() { return clicked; }
    boolean targetUp() { return !disconnect; }
    long remaining(long now) { return Math.max(0, deadline - now); }
    void clear() { deadline = 0; }

    boolean accepts(String label) {
        if (!disconnect) return connectLabel(label);
        return disconnectLabel(label);
    }

    boolean targetReached(String label) {
        return disconnect ? connectLabel(label) : disconnectLabel(label);
    }

    boolean acceptsAction(boolean off, long received, long now) {
        return canClick(now) && disconnect == off && received <= now && now - received < 8000;
    }

    static boolean disconnectLabel(String label) {
        String text = label.replace('\u00a0', ' ').trim();
        return "Отключиться".equalsIgnoreCase(text) || "Отключить".equalsIgnoreCase(text)
                || "Disconnect".equalsIgnoreCase(text);
    }

    static boolean connectLabel(String label) {
        String clean = label.replace('\u00a0', ' ').trim();
        return "Подключиться".equalsIgnoreCase(clean) || "Connect".equalsIgnoreCase(clean)
                || "Подключить".equalsIgnoreCase(clean);
    }

    // The circular Qt button differs from the wide Connect button in the import wizard.
    static boolean matches(String label, int width, int height) {
        return connectLabel(label) && square(width, height);
    }

    static boolean square(int width, int height) {
        return width >= 80 && height >= 80 && Math.abs(width - height) <= height / 8;
    }
}
