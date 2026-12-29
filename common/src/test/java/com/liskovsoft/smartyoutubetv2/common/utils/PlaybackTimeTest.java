package com.liskovsoft.smartyoutubetv2.common.utils;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class PlaybackTimeTest {
    @Test public void shortPositionsRetainThePlayerStyle() {
        assertEquals("0:00", PlaybackTime.compact(Long.MIN_VALUE));
        assertEquals("00:00", PlaybackTime.padded(-1));
        assertEquals("0:07", PlaybackTime.compact(7_999));
        assertEquals("09:59", PlaybackTime.padded(599_999));
        assertEquals("10:00", PlaybackTime.compact(600_000));
        assertEquals("10:00", PlaybackTime.padded(600_000));
    }

    @Test public void clocksAgreeOnHourAndDayBoundaries() {
        for (long ms : new long[]{3_599_999, 3_600_000, 3_976_000, 97_264_000, Long.MAX_VALUE}) {
            assertEquals(PlaybackTime.compact(ms), PlaybackTime.padded(ms));
        }
        assertEquals("59:59", PlaybackTime.compact(3_599_999));
        assertEquals("1:00:00", PlaybackTime.compact(3_600_000));
        assertEquals("1:06:16", PlaybackTime.compact(3_976_000));
        assertEquals("27:01:04", PlaybackTime.padded(97_264_000));
    }
}
