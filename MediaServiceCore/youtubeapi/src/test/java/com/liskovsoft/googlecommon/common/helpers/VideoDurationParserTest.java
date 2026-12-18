package com.liskovsoft.googlecommon.common.helpers;

import org.junit.Test;

import static com.liskovsoft.googlecommon.common.helpers.VideoDurationParser.clockMs;
import static com.liskovsoft.googlecommon.common.helpers.VideoDurationParser.durationMs;
import static org.junit.Assert.assertEquals;

public class VideoDurationParserTest {
    @Test public void preservesTimeAtFilterBoundaries() {
        assertEquals(599_000L, clockMs("9:59"));
        assertEquals(600_000L, clockMs("10:00"));
        assertEquals(601_000L, clockMs("10:01"));
        assertEquals(3_600_000L, clockMs("1:00:00"));
        assertEquals(5_430_000L, clockMs("90:30"));
        assertEquals(360_062_000L, clockMs("100:01:02"));
    }

    @Test public void acceptsLocalisedDigitsSeparatorsAndBidiMarks() {
        assertEquals(600_000L, clockMs("\u200f١٠:٠٠\u200e"));
        assertEquals(600_000L, clockMs("\u00a0１０：００\u202f"));
        assertEquals(3_600_000L, clockMs("\u2066۱∶۰۰∶۰۰\u2069"));
    }

    @Test public void countsLabelsAndMalformedClocksAreUnknown() {
        for (String value : new String[] {null, "", "LIVE", "4K", "127", "3,000", "0:00", ":12", "12:",
                "3:00:", "2::10", "-1:50", "3:60", "1:60:01", "10:2", "1:2:3:04", "bad:45", "1:10 x",
                "99999999999999999999999:00"}) {
            assertEquals(value, -1L, clockMs(value));
        }
    }

    @Test public void usesValidLengthFirstThenTriesOverlayClock() {
        assertEquals(600_000L, durationMs("10:00", "1:00"));
        assertEquals(600_000L, durationMs("unavailable", "10:00"));
        assertEquals(600_000L, durationMs(null, "10:00"));
        assertEquals(600_000L, durationMs("0:00", "10:00"));
        assertEquals(-1L, durationMs(null, "42"));
    }
}
