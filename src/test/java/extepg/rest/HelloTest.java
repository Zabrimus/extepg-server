package extepg.rest;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HelloTest {

    @Test
    void pluginVersionAcceptsUsualVersions() {
        assertEquals("0.0.1", Hello.pluginVersion("0.0.1"));
        assertEquals("1.2.3-rc1+git.abc", Hello.pluginVersion("1.2.3-rc1+git.abc"));
        assertEquals("0.1~beta", Hello.pluginVersion("0.1~beta"));
    }

    @Test
    void pluginVersionDiscardsMissingOrInvalidValues() {
        assertNull(Hello.pluginVersion(null));
        assertNull(Hello.pluginVersion(""));
        assertNull(Hello.pluginVersion("  "));
        assertNull(Hello.pluginVersion("<script>"));
        assertNull(Hello.pluginVersion("1.0 beta"));
        assertNull(Hello.pluginVersion("1".repeat(33)));
    }

    @Test
    void macAddressIsNormalized() {
        assertEquals("00:1a:2b:3c:4d:5e", Hello.macAddress("00:1a:2b:3c:4d:5e"));
        assertEquals("00:1a:2b:3c:4d:5e", Hello.macAddress("00:1A:2B:3C:4D:5E"));
        assertEquals("00:1a:2b:3c:4d:5e", Hello.macAddress("00-1a-2b-3c-4d-5e"));
        assertEquals("00:1a:2b:3c:4d:5e", Hello.macAddress(" 00:1a:2b:3c:4d:5e "));
    }

    @Test
    void macAddressDiscardsMissingInvalidOrUnusableValues() {
        assertNull(Hello.macAddress(null));
        assertNull(Hello.macAddress(""));
        assertNull(Hello.macAddress("00:1a:2b:3c:4d"));
        assertNull(Hello.macAddress("00:1a:2b:3c:4d:5e:6f"));
        assertNull(Hello.macAddress("001a2b3c4d5e"));
        assertNull(Hello.macAddress("00:1a:2b:3c:4d:zz"));
        assertNull(Hello.macAddress("00:00:00:00:00:00"));
        assertNull(Hello.macAddress("01:00:5e:00:00:01"));
        assertNull(Hello.macAddress("ff:ff:ff:ff:ff:ff"));
    }

    @Test
    void wolStateAcceptsKnownValues() {
        assertEquals("on", Hello.wolState("on"));
        assertEquals("off", Hello.wolState("off"));
        assertEquals("unsupported", Hello.wolState("unsupported"));
        assertEquals("on", Hello.wolState(" ON "));
    }

    @Test
    void wolStateDiscardsMissingOrUnknownValues() {
        assertNull(Hello.wolState(null));
        assertNull(Hello.wolState(""));
        assertNull(Hello.wolState("g"));
        assertNull(Hello.wolState("enabled"));
    }

    @Test
    void switchTimersOnlyWithOne() {
        assertTrue(Hello.switchTimers("1"));
        assertTrue(Hello.switchTimers(" 1 "));
        assertFalse(Hello.switchTimers(null));
        assertFalse(Hello.switchTimers(""));
        assertFalse(Hello.switchTimers("0"));
        assertFalse(Hello.switchTimers("yes"));
    }
}
