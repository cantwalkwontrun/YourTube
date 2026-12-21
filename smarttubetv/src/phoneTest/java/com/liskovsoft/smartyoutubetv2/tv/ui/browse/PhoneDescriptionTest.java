package com.liskovsoft.smartyoutubetv2.tv.ui.browse;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class PhoneDescriptionTest {
    @Test public void dragReleaseUsesDistanceOrFlingAndHonoursReversal(){
        assertEquals(false,PhoneDescription.dismissOnRelease(100,800,120,700));
        assertEquals(true,PhoneDescription.dismissOnRelease(200,800,0,700));
        assertEquals(true,PhoneDescription.dismissOnRelease(60,800,800,700));
        assertEquals(false,PhoneDescription.dismissOnRelease(250,800,-800,700));
    }
    @Test public void ageTilesKeepUnknownDatesAndCompactRelativeTime(){
        assertEquals("4h",PhoneDescription.shortAge("4 hours ago"));
        assertEquals("1mo",PhoneDescription.shortAge("1 month ago"));
        assertEquals("20 Dec 2026",PhoneDescription.shortAge("20 Dec 2026"));
    }
    @Test public void statsKeepTheReportedPrecisionAndDoNotInventCounts(){
        assertEquals("",PhoneDescription.number(null));
        assertEquals("10,938",PhoneDescription.number("10,938 views"));
        assertEquals("1.2K",PhoneDescription.number("1.2K likes"));
        assertEquals("1",PhoneDescription.number("1 like"));
        assertEquals("572",PhoneDescription.number("572"));
    }
}
