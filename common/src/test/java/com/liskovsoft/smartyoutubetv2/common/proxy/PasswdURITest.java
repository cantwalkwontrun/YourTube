package com.liskovsoft.smartyoutubetv2.common.proxy;

import org.junit.Test;
import static org.junit.Assert.*;

public class PasswdURITest {
    @Test public void preservesReservedCharacters() throws Exception {
        String user = "user+test@example.test";
        String pass = "p:a@ss /?#%+word";
        PasswdURI parsed = new PasswdURI(PasswdURI.format("http", "proxy.test", 8080, user, pass));
        assertEquals("proxy.test", parsed.getHost());
        assertEquals(8080, parsed.getPort());
        assertEquals(user, parsed.getUsername());
        assertEquals(pass, parsed.getPassword());
    }

    @Test public void readsLegacyCredentials() throws Exception {
        PasswdURI parsed = new PasswdURI("http://a+b:pass:word@proxy.test:123");
        assertEquals("a+b", parsed.getUsername());
        assertEquals("pass:word", parsed.getPassword());
    }

    @Test public void anonymousIpv6() throws Exception {
        PasswdURI parsed = new PasswdURI(PasswdURI.format("socks", "::1", 1080, null, null));
        assertEquals(1080, parsed.getPort());
        assertNull(parsed.getUsername());
        assertNull(parsed.getPassword());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsRelativeEntry() throws Exception {
        new PasswdURI("garbage");
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsPathInHost() {
        PasswdURI.format("http", "proxy.test/path", 8080, null, null);
    }
}
