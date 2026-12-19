package com.gathin.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.app.PendingIntent;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

/** Opt-in. No key filtering, saved text or idle work. */
public final class AmneziaConnectService extends AccessibilityService {
    private static AmneziaConnectService instance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private VpnRequest request;
    private VpnTransition transition;
    private long started, sentAt, matchedAt;
    private boolean returning;
    private int remainingNodes;
    private boolean seenApp;
    private PendingIntent action;
    private boolean actionDisconnects;
    private long actionTime;
    private VpnStatus.Sample reported = VpnStatus.Sample.UNKNOWN;
    private long reportedAt = -1;
    private static Runnable statusListener;

    static void listen(Runnable listener) { statusListener = listener; }
    static void unlisten(Runnable listener) { if (statusListener == listener) statusListener = null; }

    static VpnStatus.Sample reconcile(VpnStatus.Sample network, long now) {
        AmneziaConnectService service = instance;
        if (service == null || service.reportedAt < 0) return network;
        return VpnStatus.reconcile(network, service.reported, now - service.reportedAt);
    }

    private void report(VpnStatus.Sample sample) {
        long now = SystemClock.elapsedRealtime();
        boolean notify = reported != sample || reportedAt < 0 || now - reportedAt >= 4000;
        reported = sample;
        reportedAt = now;
        if (notify && statusListener != null) statusListener.run();
    }

    @Override protected void onServiceConnected() { instance = this; }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_NOTIFICATION_STATE_CHANGED
                || !VpnRequest.PACKAGE.contentEquals(String.valueOf(event.getPackageName()))
                || !(event.getParcelableData() instanceof Notification)) return;
        Notification n = (Notification) event.getParcelableData();
        if (!"org.amnezia.vpn.notifications".equals(n.getChannelId())) return;
        // Retain only an explicit user action from Amnezia. No notification text, server or traffic data.
        action = null;
        if (n.actions == null) {
            report(VpnStatus.Sample.UNKNOWN);
            return;
        }
        for (Notification.Action item : n.actions) {
            if (item == null || item.actionIntent == null
                    || !VpnRequest.PACKAGE.equals(item.actionIntent.getCreatorPackage())) continue;
            String label = String.valueOf(item.title);
            actionDisconnects = VpnRequest.disconnectLabel(label);
            if (!actionDisconnects && !VpnRequest.connectLabel(label)) continue;
            actionTime = SystemClock.elapsedRealtime();
            action = item.actionIntent;
            report(actionDisconnects ? VpnStatus.Sample.UP : VpnStatus.Sample.DOWN);
            return;
        }
        // The 5.1 client removes both actions while changing protocol state.
        report(VpnStatus.Sample.UNKNOWN);
    }
    @Override public void onInterrupt() { stop(); }
    @Override public void onDestroy() {
        stop();
        if (instance == this) instance = null;
        super.onDestroy();
    }

    static boolean available() { return instance != null; }

    static boolean sendAction(VpnRequest next) {
        AmneziaConnectService service = instance;
        if (service == null || service.action == null ||
                !next.acceptsAction(service.actionDisconnects, service.actionTime, SystemClock.elapsedRealtime())) return false;
        PendingIntent selected = service.action;
        service.action = null;
        service.reportedAt = -1;
        try {
            selected.send();
            next.sent();
            android.util.Log.i("HorizonVPN", "notification_action");
            return true;
        } catch (PendingIntent.CanceledException | SecurityException e) {
            return false;
        }
    }

    static boolean arm(VpnRequest next, android.view.View home) {
        AmneziaConnectService service = instance;
        if (service == null) return false;
        service.begin(next);
        try {
            service.transition = new VpnTransition(service, home);
            if (service.transition.ready()) return true;
        } catch (RuntimeException | OutOfMemoryError ignored) {
            android.util.Log.w("HorizonVPN", "transition_unavailable");
        }
        service.stop();
        return false;
    }

    private void begin(VpnRequest next) {
        stop();
        request = next;
        started = SystemClock.elapsedRealtime();
        sentAt = matchedAt = 0;
        returning = seenApp = false;
        handler.postDelayed(this::inspect, 100);
        handler.postDelayed(this::stop, 8500);
    }

    static void cancel(VpnRequest owner) {
        if (instance != null && instance.request == owner) instance.stop();
    }

    static void resumed(VpnRequest owner) {
        AmneziaConnectService service = instance;
        if (service == null || service.request != owner) return;
        if (service.returning) service.handler.postDelayed(service::stop, 120);
        else service.stop();
    }

    private void stop() {
        handler.removeCallbacksAndMessages(null);
        if (transition != null) transition.close();
        transition = null;
        if (request != null && request.canClick(SystemClock.elapsedRealtime())) request.clear();
        request = null;
    }

    private static boolean amnezia(AccessibilityNodeInfo node) {
        return node != null && VpnRequest.PACKAGE.contentEquals(
                node.getPackageName() == null ? "" : node.getPackageName());
    }

    private void inspect() {
        long now = SystemClock.elapsedRealtime();
        if (request == null || !request.pending(now)) {
            stop();
            return;
        }
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (!amnezia(root)) {
            // No automation or retained frame over a permission prompt, another app or manual HOME.
            if (root != null && (seenApp || !getPackageName().contentEquals(String.valueOf(root.getPackageName())))) {
                stop();
            } else if (now - started >= 5500) {
                fallback();
            } else {
                handler.postDelayed(this::inspect, 100);
            }
            return;
        }
        seenApp = true;
        remainingNodes = 240;
        AccessibilityNodeInfo button = find(root, 0);
        if (request.dispatched()) {
            // Wait for the opposite control before returning. Android confirms the tunnel separately.
            if (button == null) matchedAt = 0;
            else if (matchedAt == 0) matchedAt = now;
            boolean confirmed = matchedAt != 0 && now - matchedAt >= 350;
            if (confirmed || now - sentAt >= 2400) {
                if (confirmed) report(request.targetUp() ? VpnStatus.Sample.UP : VpnStatus.Sample.DOWN);
                returnHome();
                return;
            }
        } else if (button != null) {
            if (!press(button)) { fallback(); return; }
            reportedAt = -1;
            action = null;
            request.sent();
            sentAt = now;
            android.util.Log.i("HorizonVPN", "toggle_requested");
        } else if (now - started >= 5200) {
            fallback();
            return;
        }
        handler.postDelayed(this::inspect, 130);
    }

    private void returnHome() {
        if (!returning && amnezia(getRootInActiveWindow()) && performGlobalAction(GLOBAL_ACTION_HOME)) {
            returning = true;
            // Atmosphere drops the continuity frame on resume. Bound it if HOME doesn't resume.
            handler.postDelayed(this::stop, 650);
        } else {
            stop();
        }
    }

    private void fallback() {
        android.util.Log.i("HorizonVPN", seenApp ? "control_unavailable" : "window_unavailable");
        if (seenApp) Toast.makeText(this, R.string.vpn_fallback, Toast.LENGTH_SHORT).show();
        stop();
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 25 || --remainingNodes < 0) return null;
        if (labelled(node)) {
            // Some Qt builds separate the text node from its clickable parent.
            AccessibilityNodeInfo control = node;
            for (int i = 0; i < 3 && amnezia(control); ++i) {
                if (candidate(control)) return control;
                control = control.getParent();
            }
        }
        for (int i = 0; i < node.getChildCount() && remainingNodes > 0; i++) {
            AccessibilityNodeInfo match = find(node.getChild(i), depth + 1);
            if (match != null) return match;
        }
        return null;
    }

    private boolean labelled(AccessibilityNodeInfo node) {
        return amnezia(node) && node.isVisibleToUser()
                && (matches(String.valueOf(node.getText())) || matches(String.valueOf(node.getContentDescription())));
    }

    private boolean matches(String text) {
        return request.dispatched() ? request.targetReached(text) : request.accepts(text);
    }

    private boolean candidate(AccessibilityNodeInfo node) {
        if (!amnezia(node) || !node.isVisibleToUser() || !node.isEnabled()) return false;
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        return VpnRequest.square(bounds.width(), bounds.height())
                && (labelled(node) || node.isClickable());
    }

    private boolean press(AccessibilityNodeInfo control) {
        if (control.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
        // Only tap within the freshly matched control. No fixed screen positions.
        AccessibilityNodeInfo current = getRootInActiveWindow();
        if (!amnezia(current)) return false;
        remainingNodes = 240;
        AccessibilityNodeInfo match = find(current, 0);
        if (match == null || !match.equals(control)) return false;
        Rect bounds = new Rect();
        match.getBoundsInScreen(bounds);
        android.graphics.Path path = new android.graphics.Path();
        path.moveTo(bounds.centerX(), bounds.centerY());
        android.accessibilityservice.GestureDescription tap =
                new android.accessibilityservice.GestureDescription.Builder()
                .addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(path, 0, 90))
                .build();
        return dispatchGesture(tap, null, null);
    }
}
