package com.liskovsoft.youtubeapi.block;

import org.junit.Test;
import static org.junit.Assert.*;
public class SponsorOriginTest {
    @Test public void onlyHttpsOrigins(){
        assertEquals("https://example.org",SponsorBlockService.origin("https://EXAMPLE.org:443/"));
        assertEquals("https://example.org:8443",SponsorBlockService.origin("https://example.org:8443"));
        for(String bad:new String[]{"http://example.org","https://user:pass@example.org","https://example.org/path",
                "https://example.org#id","https://example.org?token","https://","file:///tmp","https://example.org:65536"})
            assertNull(bad,SponsorBlockService.origin(bad));
    }
}
