package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import com.liskovsoft.mediaserviceinterfaces.data.MediaSubtitle;
import java.util.Arrays;
import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;

public class VideoDetailsParityTest {
    @Test public void formattedStatsAndMissingData() {
        assertEquals("11K views • 1 like • 4 hours ago", TvVideoInfo.stats("11K views", "1", null, "4 hours ago"));
        assertEquals("10,938 views • 572 likes • 20 Dec", TvVideoInfo.stats("10,938", "572", "20 Dec", "4h"));
        assertEquals("", TvVideoInfo.stats(null, "", null, null));
        assertEquals("Creator • 2K subscribers", TvVideoInfo.creator("Creator", "2K"));
        assertEquals("Creator", TvVideoInfo.creator("Creator", null));
    }

    @Test public void regionalLanguageBeatsUnrelatedFirstTrack() {
        MediaSubtitle french = track("fr", "fr");
        MediaSubtitle us = track("en-US", "us");
        MediaSubtitle uk = track("en_GB", "uk");
        assertSame(us, TranscriptTracks.choose(Arrays.asList(french,us), Locale.UK));
        assertSame(uk, TranscriptTracks.choose(Arrays.asList(french,us,uk), Locale.UK));
        assertSame(french, TranscriptTracks.choose(Arrays.asList(null,track("de", ""), french,us), Locale.GERMANY));
        assertNull(TranscriptTracks.choose(null, Locale.UK));
    }

    private static MediaSubtitle track(String code, String url) {
        return new MediaSubtitle() {
            public String getBaseUrl() { return url; }
            public String getLanguageCode() { return code; }
            public boolean isTranslatable() { return false; }
            public String getVssId() { return null; }
            public String getName() { return code; }
            public String getMimeType() { return null; }
            public String getCodecs() { return null; }
            public String getType() { return null; }
        };
    }
}
