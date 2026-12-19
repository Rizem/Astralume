package com.gathin.tvhome;

import android.net.*;
import android.os.Handler;
import android.os.SystemClock;
import java.util.concurrent.Executor;
import static com.gathin.tvhome.VpnStatus.Sample;

/** Dedicated lightweight reads. Do not poll Bluetooth, storage or TV inputs to check VPN. */
@SuppressWarnings("deprecation")
final class VpnMonitor {
    private final ConnectivityManager cm;
    private final Executor worker;
    private final Handler main;
    private final HorizonState state;
    private final Runnable changed;
    private final VpnStatus status = new VpnStatus();
    private final Runnable poll = this::read;
    private final Runnable onReport = this::refresh;
    private long started;
    private int generation;
    private boolean running, busy, again;
    private final ConnectivityManager.NetworkCallback events = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { refresh(); }
        @Override public void onLost(Network n) { refresh(); }
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities c) { refresh(); }
        @Override public void onLinkPropertiesChanged(Network n, LinkProperties p) { refresh(); }
    };

    VpnMonitor(ConnectivityManager cm, Executor worker, Handler h, HorizonState s, Runnable changed) {
        this.cm = cm;
        this.worker = worker;
        main = h;
        state = s;
        this.changed = changed;
    }

    void start() {
        running = true;
        AmneziaConnectService.listen(onReport);
        try {
            cm.registerNetworkCallback(new NetworkRequest.Builder()
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)
                    .addTransportType(NetworkCapabilities.TRANSPORT_VPN).build(), events, main);
        } catch (RuntimeException ignored) { /* polling still works on vendor ROMs */ }
        wake();
    }

    void wake() {
        if (!running) return;
        generation++;
        started = SystemClock.elapsedRealtime();
        status.reset();
        state.vpnKnown = false;
        busy = again = false;
        refresh();
        changed.run();
    }

    void stop() {
        running = false;
        AmneziaConnectService.unlisten(onReport);
        generation++;
        main.removeCallbacks(poll);
        try { cm.unregisterNetworkCallback(events); } catch (RuntimeException ignored) {}
    }

    private void refresh() {
        if (!running) return;
        main.removeCallbacks(poll);
        if (busy) again = true;
        else main.post(poll);
    }

    private Sample sample() {
        try {
            boolean incomplete = false;
            for (Network n : cm.getAllNetworks()) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(n);
                if (caps == null) { incomplete = true; continue; }
                if (!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                NetworkInfo info = cm.getNetworkInfo(n);
                LinkProperties link = cm.getLinkProperties(n);
                // VALIDATED is not a VPN handshake. Private tunnels can be unvalidated.
                if (VpnStatus.tunnel(info != null && info.isConnected(),
                        link != null && link.getInterfaceName() != null) == Sample.UP) return Sample.UP;
                incomplete = true;
            }
            return incomplete ? Sample.UNKNOWN : Sample.DOWN;
        } catch (RuntimeException e) { return Sample.UNKNOWN; }
    }

    private void read() {
        if (!running || busy) return;
        busy = true;
        int ticket = generation;
        worker.execute(() -> {
            Sample sample = sample();
            main.post(() -> {
                if (!running || ticket != generation) return;
                busy = false;
                if (again) { again = false; refresh(); return; }
                long now = SystemClock.elapsedRealtime();
                Sample result = status.observe(AmneziaConnectService.reconcile(sample, now), now);
                boolean known = result != Sample.UNKNOWN;
                boolean up = result == Sample.UP;
                if (state.vpnKnown != known || (known && state.vpn != up)) {
                    android.util.Log.i("HorizonVPN", "status=" + result);
                    state.vpnKnown = known;
                    if (known) {
                        if (!state.waiting && state.vpn && !up) {
                            state.vpnError = "VPN отключился";
                            state.disconnect = false;
                        }
                        state.vpn = up;
                    }
                    changed.run();
                }
                if (running && ticket == generation) main.postDelayed(poll,
                        VpnStatus.nextDelay(now - started, state.waiting, !known));
            });
        });
    }
}
