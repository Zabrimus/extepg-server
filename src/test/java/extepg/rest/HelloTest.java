package extepg.rest;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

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
}
