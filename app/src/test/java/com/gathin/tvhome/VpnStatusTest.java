package com.gathin.tvhome;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.gathin.tvhome.VpnStatus.Sample.*;

public class VpnStatusTest {
    final VpnStatus status = new VpnStatus();

    @Test public void bootDoesNotPublishTransientOff() {
        assertEquals(UNKNOWN, status.observe(DOWN, 100));
        assertEquals(UNKNOWN, status.observe(UP, 320));
        assertEquals(UNKNOWN, status.observe(UP, 420));
        assertEquals(UP, status.observe(UP, 900));
    }

    @Test public void wakeDiscardsResultFromPreviousSession() {
        status.observe(UP, 0);
        assertEquals(UP, status.observe(UP, 600));
        status.reset();
        assertEquals(UNKNOWN, status.observe(DOWN, 50000));
        assertEquals(DOWN, status.observe(DOWN, 50600));
    }

    @Test public void disappearingInterfaceIsNotAConfirmedDisconnect() {
        status.observe(UP, 0);
        assertEquals(UP, status.observe(UP, 600));
        assertEquals(UNKNOWN, status.observe(DOWN, 900));
        assertEquals(UNKNOWN, status.observe(UNKNOWN, 1600));
        assertEquals(UNKNOWN, status.observe(UP, 1700));
        assertEquals(UP, status.observe(UP, 2300));
    }

    @Test public void transportAloneCannotConfirmConnection() {
        assertEquals(UNKNOWN, VpnStatus.tunnel(false, true));
        assertEquals(UNKNOWN, VpnStatus.tunnel(true, false));
        assertEquals(UP, VpnStatus.tunnel(true, true));
    }

    @Test public void noPrematureSuccessWhenAppAndAndroidDisagree() {
        assertEquals(UNKNOWN, VpnStatus.reconcile(UP, DOWN, 50));
        assertEquals(UNKNOWN, VpnStatus.reconcile(DOWN, UP, 2000));
        assertEquals(UNKNOWN, VpnStatus.reconcile(UP, UNKNOWN, 100));
        assertEquals(UNKNOWN, VpnStatus.reconcile(UNKNOWN, UP, 10));
        assertEquals(UP, VpnStatus.reconcile(UP, UP, 20));
        assertEquals(DOWN, VpnStatus.reconcile(DOWN, UP, 4100));
    }

    @Test public void pollingSlowsDownAfterBootAndRecoversDuringRequest() {
        assertTrue(VpnStatus.nextDelay(100, false, false) < 1000);
        assertTrue(VpnStatus.nextDelay(20000, false, false) >= 30000);
        assertTrue(VpnStatus.nextDelay(20000, true, false) < 1000);
        assertTrue(VpnStatus.nextDelay(20000, false, true) < 2000);
    }

    @Test public void freshNotificationMustMatchDirectionAndOnlyRunsOnce() {
        VpnRequest r = new VpnRequest();
        r.start(10000, true);
        assertFalse(r.acceptsAction(false, 9700, 10100));
        assertFalse(r.acceptsAction(true, 1500, 10100));
        assertTrue(r.acceptsAction(true, 9700, 10100));
        r.sent();
        assertFalse(r.acceptsAction(true, 10110, 10120));
        assertTrue(r.targetReached("Подключиться"));
        assertFalse(r.targetReached("Отключиться"));
        r.start(20000, false);
        assertTrue(r.targetReached("Disconnect"));
        assertFalse(r.targetReached("Connecting…"));
        assertEquals(100, r.remaining(44900));
        assertEquals(0, r.remaining(45100));
    }

    @Test public void allSurfacesShowCheckingInsteadOfCachedLock() {
        HorizonState s = new HorizonState();
        s.vpn=true; s.vpnKnown=false;
        s.refresh();
        assertEquals("clock", s.vpnMark());
        assertEquals("Проверка…", s.quick.get(0).detail);
        HorizonMenus menus = new HorizonMenus(s);
        menus.show("vpn");
        assertEquals("Проверка…", s.menu.get(0).name);
        s.waiting=true; s.disconnect=true;
        assertEquals("Отключение…", s.vpnLabel());
        s.waiting=false; s.vpnKnown=true; s.vpn=false; s.vpnError="VPN отключился";
        assertEquals("Отключён", s.vpnLabel());
        assertEquals("off", s.vpnMark());
    }
}
