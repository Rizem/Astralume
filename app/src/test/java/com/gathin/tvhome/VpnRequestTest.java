package com.gathin.tvhome;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class VpnRequestTest {
    @Test public void oneClickThenWaitForAndroidOrTimeout() {
        VpnRequest r = new VpnRequest();
        assertFalse(r.canClick(100));
        r.start(100);
        assertTrue(r.canClick(101));
        r.sent();
        assertFalse(r.canClick(102));
        assertTrue(r.pending(102));
        assertFalse(r.pending(100 + VpnRequest.TIMEOUT));
        r.start(30000);
        assertTrue(r.canClick(30001));
        r.clear();
        assertFalse(r.pending(30002));
        assertFalse(r.canClick(30002));
    }

    @Test public void onlyTheLargeRoundConnectControlIsEligible() {
        assertTrue(VpnRequest.matches("Подключиться", 380, 380));
        assertTrue(VpnRequest.matches("CONNECT", 190, 188));
        assertTrue(VpnRequest.matches(" Подключить ", 190, 188));
        assertFalse(VpnRequest.matches("Reconnect", 190, 188));
        assertFalse(VpnRequest.matches("Connect", 510, 95));
        assertFalse(VpnRequest.matches("Подключено", 380, 380));
        assertFalse(VpnRequest.matches("Disconnect", 380, 380));
        assertFalse(VpnRequest.matches("Connecting...", 380, 380));
        assertFalse(VpnRequest.matches("Connect", 0, 0));
    }
}
