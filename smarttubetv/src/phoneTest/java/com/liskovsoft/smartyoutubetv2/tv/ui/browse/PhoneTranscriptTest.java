package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class PhoneTranscriptTest {
    @Test public void keepsSignedCaptionParameters() {
        assertEquals("https://example.org/t?sig=a%2Bb&fmt=json3&pot=z&tlang=es",
                PhoneTranscript.timedUrl("https://example.org/t?sig=a%2Bb&fmt=vtt&pot=z&tlang=es"));
        assertEquals("https://example.org/t?lang=en&fmt=json3",
                PhoneTranscript.timedUrl("https://example.org/t?lang=en"));
    }

    @Test public void skipsWindowAndBreakEventsAndKeepsExactSeekPosition() throws Exception {
        List<PhoneTranscript.Cue> cues = PhoneTranscript.parse("{events:[{tStartMs:0},"
                + "{tStartMs:30,segs:[{utf8:'\\n'}]},"
                + "{tStartMs:3723456,segs:[{utf8:'Hello'},{utf8:' world'}]}]}");
        assertEquals(1, cues.size());
        assertEquals(3723456L, cues.get(0).millis);
        assertEquals("1:02:03    Hello world", cues.get(0).toString());
        assertTrue(PhoneTranscript.parse("").isEmpty());
    }
}